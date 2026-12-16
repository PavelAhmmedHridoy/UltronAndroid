package com.ultron.app;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.widget.Toast;

/** Always-on voice. Listens, thinks, speaks, then listens again, over every app (YouTube too). */
public class VoiceHub extends VoiceHubP1 {
    static final String ACTION_STOP = "com.ultron.app.VOICE_STOP";

    static void start(Context c) {
        running = true;
        try {
            Intent i = new Intent(c, VoiceHub.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (RuntimeException e) {
            running = false;
        }
    }

    static void stop(Context c) {
        running = false;
        c.stopService(new Intent(c, VoiceHub.class));
    }

    /** Called by Ultron screens: true while one is in front (the hub steps aside), false when you leave. */
    static void hold(boolean h) {
        held = h;
        final VoiceHubP1 v = inst;
        if (v == null) return;
        v.main.removeCallbacks(v.again);
        if (h) {
            v.main.post(new Runnable() {
                @Override
                public void run() {
                    if (v.voice != null) {
                        v.voice.cancelListening();
                        v.voice.stopSpeaking();
                    }
                }
            });
        } else {
            v.main.postDelayed(v.again, 900);
        }
    }

    /** Every 15 s: renew the locks, free a stuck request, and start listening again if it silently stopped. */
    private final Runnable watch = new Runnable() {
        @Override
        public void run() {
            if (dead) return;
            holdAwake();
            if (busy && System.currentTimeMillis() - busyAt > 90000L) busy = false;
            main.post(again);
            main.postDelayed(this, 15000);
        }
    };

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        running = true;
        goForeground();
        holdAwake();
        main.postDelayed(watch, 15000);
        hub = new AgentService.ResultListener() {
            @Override
            public void onResult(String text) {
                final String t = text != null && text.length() > 2 && text.charAt(1) == ' ' ? text.substring(2) : text;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (dead || held || voice == null || t == null) return;
                        voice.speak(Voice.clean(t));
                    }
                });
            }
        };
        voice = new Voice(this, new Voice.Listener() {
            @Override
            void onFinal(String text) {
                quiet = 0;
                status("Listening. Last heard: " + (text == null ? "" : text.length() > 60 ? text.substring(0, 60) : text));
                ask(text);
            }

            @Override
            void onError(String message) {
                if (dead) return;
                if (message != null && message.startsWith("Microphone permission")) {
                    Toast.makeText(VoiceHub.this, "Allow the microphone for Ultron", Toast.LENGTH_LONG).show();
                    stopSelf();
                    return;
                }
                boolean wake = WakeWord.enabled(VoiceHub.this);
                boolean benign = message != null && message.startsWith("I didn't catch");
                status(benign ? "Listening. Say: Hey Ultron" : "Listening. Last problem: " + message);
                if (!(wake && benign)) quiet++;
                main.postDelayed(again, wake && benign ? 250 : Math.min(600 + quiet * 700, wake ? 3000 : 6000));
            }

            @Override
            void onSpeakDone() {
                if (dead) return;
                if (stopAfter) {
                    stopSelf();
                    return;
                }
                WakeWord.settle();
                main.postDelayed(again, WakeWord.enabled(VoiceHub.this) ? 250 : 500);
            }
        });
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && ACTION_STOP.equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        holdAwake();
        main.postDelayed(again, 500);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        dead = true;
        locks.release();
        running = false;
        inst = null;
        main.removeCallbacksAndMessages(null);
        if (AgentService.resultListener == hub) AgentService.resultListener = null;
        if (voice != null) voice.destroy();
        try {
            stopForeground(true);
        } catch (RuntimeException e) {
            // ignore
        }
        super.onDestroy();
    }
}
