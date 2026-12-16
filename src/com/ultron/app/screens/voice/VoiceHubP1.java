package com.ultron.app;

import android.app.Notification;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;

/** Voice Hub state and the ask-the-AI step. The service life (start, stop, screens stepping aside) is in VoiceHub. */
abstract class VoiceHubP1 extends Service {
    static volatile boolean running = false;
    static volatile boolean held = false; // an Ultron screen is in front: it owns the mic
    static VoiceHubP1 inst;
    static final int NOTE_ID = 7311;

    final Handler main = new Handler(Looper.getMainLooper());
    final ArrayList<String[]> history = new ArrayList<String[]>();
    Voice voice;
    boolean busy = false;
    boolean dead = false;
    boolean stopAfter = false;
    int quiet = 0;
    int req = 0;
    AgentService.ResultListener hub;
    final HubLocks locks = new HubLocks();
    long busyAt = 0;
    String statusText = "Listening. Tap to turn off, or say: stop listening";

    final Runnable again = new Runnable() {
        @Override
        public void run() {
            if (dead || held || busy || voice == null) return;
            if (AgentService.resultListener == null) AgentService.resultListener = hub;
            if (voice.state() != Voice.IDLE) return;
            if (!voice.hasPermission()) {
                Toast.makeText(VoiceHubP1.this, "Open Ultron once and allow the microphone", Toast.LENGTH_LONG).show();
                stopSelf();
                return;
            }
            voice.listen();
        }
    };

    void ask(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.length() == 0) {
            main.post(again);
            return;
        }
        String gated = WakeWord.gate(this, text);
        if (gated == null) { // not said to Ultron: keep listening
            main.post(again);
            return;
        }
        ScreenOn.on(this);
        if (gated.length() == 0) { // only its name was said
            voice.speak("Yes?");
            return;
        }
        text = gated;
        status("Heard: " + (text.length() > 60 ? text.substring(0, 60) : text) + " ... thinking");
        String low = text.toLowerCase();
        if (low.contains("stop listening") || low.contains("voice off") || low.contains("turn off voice")) {
            stopAfter = true;
            voice.speak("Okay, voice is off.");
            return;
        }
        if (Store.key(this).length() == 0) {
            voice.speak("Connect your key in Ultron settings first.");
            return;
        }
        voice.cancelListening(); // thinking: the mic rests until the reply is spoken
        busy = true;
        busyAt = System.currentTimeMillis();
        history.add(new String[]{"user", text});
        while (history.size() > 12) history.remove(0);
        final JSONArray contents = new JSONArray();
        try {
            for (String[] h : history) contents.put(Api.msg(h[0], h[1]));
        } catch (Exception e) {
            // keep what we have
        }
        final String key = Store.key(this);
        final String model = Store.model(this);
        final float temp = Store.temp(this);
        final String system = Persona.voiceSystem(this) + AgentService.chatRules() + Lang.aiRule(this);
        final int id = ++req;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String r = VoiceAsk.run(getApplicationContext(), key, model, contents, system, temp);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (dead || id != req) return;
                        busy = false;
                        if (r.startsWith("!")) {
                            status("Reply failed: " + r.substring(1));
                            if (history.size() > 0) history.remove(history.size() - 1);
                            if (held) {
                                status("An Ultron screen is open, so I stay quiet here. Close it to hear replies.");
                                return;
                            }
                            voice.speak(r.substring(1));
                            return;
                        }
                        history.add(new String[]{"model", r});
                        status("Reply: " + r + ("ready".equals(voice.ttsStatus()) ? "" : "   [voice engine: " + voice.ttsStatus() + "]"));
                        if (held) {
                            status("An Ultron screen is open, so I stay quiet here. Close it to hear replies.");
                            return;
                        }
                        voice.speak(Voice.clean(r));
                    }
                });
            }
        }).start();
    }

    /** While the wake word is on, keep the CPU and Wi-Fi awake so listening continues with the screen off. */
    void holdAwake() {
        locks.hold(this, WakeWord.enabled(this));
    }

    /** Shows in the notification what Ultron last heard or what went wrong. It is visible on the lock screen too. */
    void status(String s) {
        if (s.equals(statusText)) return;
        statusText = s;
        try {
            goForeground();
        } catch (RuntimeException e) {
            // the service is stopping
        }
    }

    void goForeground() {
        Notification n = HubNote.build(this, statusText, VoiceHub.ACTION_STOP);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(NOTE_ID, n);
    }
}
