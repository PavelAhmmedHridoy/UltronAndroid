package com.ultron.app;

import android.graphics.Bitmap;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Screen share with Ultron. Captures the screen and floats an orb. Tap the orb for a chat panel: type, tap a
 * quick button, or use the mic. Ultron looks at the newest screenshot, replies in the panel and aloud.
 */

public class ScreenShareService extends ScreenShareServiceP4 {
    /** Send a typed, spoken or quick-button message. shown = what to display in the bubble (or null). */
    void submit(String raw, String shown) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty() || state == 2) return;
        if (state == 1) {
            killSr();
        }
        if (state == 3 && tts != null) tts.stop();
        input.setText("");
        hideKeyboard();
        addMsg(true, shown == null ? text : shown);
        typing = addMsg(false, "\u2026");
        setState(2);
        hideCard();
        // hide our own windows so they are not in the screenshot
        panel.setVisibility(View.INVISIBLE);
        bubble.setVisibility(View.INVISIBLE);
        final String ask = text;
        final long hiddenAt = android.os.SystemClock.uptimeMillis();
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (closing) return;
                // wait for a frame captured after our windows were hidden, so the shot is the live screen
                long waited = android.os.SystemClock.uptimeMillis() - hiddenAt;
                if (frameAt < hiddenAt + 120 && waited < 1100) {
                    main.postDelayed(this, 60);
                    return;
                }
                Bitmap shot = snapshot();
                panel.setVisibility(panelOpen ? View.VISIBLE : View.GONE);
                bubble.setVisibility(panelOpen ? View.GONE : View.VISIBLE);
                showCard("Thinking\u2026");
                send(ask, shot);
            }
        }, 250);
    }

    void send(final String text, final Bitmap shot) {
        final String key = Store.key(this);
        final String model = Store.model(this);
        final String system = Persona.system(this) + RULES;
        final ArrayList<String[]> past = new ArrayList<String[]>(history);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = null;
                String err = null;
                try {
                    JSONArray contents = new JSONArray();
                    for (String[] h : past) contents.put(Api.msg(h[0], h[1]));
                    JSONArray parts = new JSONArray();
                    if (shot != null) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        shot.compress(Bitmap.CompressFormat.JPEG, 72, bo);
                        parts.put(new JSONObject().put("inline_data", new JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP))));
                    }
                    parts.put(new JSONObject().put("text",
                        shot == null ? text + "\n(No screenshot is available yet.)" : text));
                    contents.put(new JSONObject().put("role", "user").put("parts", parts));
                    reply = Api.generate(key, model, contents, system, 0.6f);
                } catch (Api.ApiException e) {
                    err = "\u26A0 " + e.getMessage();
                } catch (Exception e) {
                    err = "\u26A0 Network error: " + e.getMessage();
                }
                final String r = reply == null ? null : reply.replace("**", "").replace("##", "").trim();
                final String er = err;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (closing) return;
                        if (er != null) {
                            setState(0);
                            if (typing != null) typing.setText(er);
                            showCard(er);
                            return;
                        }
                        history.add(new String[]{"user", text});
                        history.add(new String[]{"model", r});
                        while (history.size() > 8) history.remove(0);
                        if (typing != null) typing.setText(r);
                        scrollDown();
                        showCard(r);
                        speak(r);
                    }
                });
            }
        }).start();
    }

    // ---------- speech out ----------

    void initTts() {
        tts = new TextToSpeech(getApplicationContext(), new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS || tts == null) return;
                if (tts.setLanguage(Locale.getDefault()) < 0) tts.setLanguage(Locale.US);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {
                    }

                    @Override
                    public void onDone(String id) {
                        idle();
                    }

                    @Override
                    public void onError(String id) {
                        idle();
                    }
                });
                ttsReady = true;
            }
        });
    }

    void idle() {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (state == 3) setState(0);
            }
        });
    }

    void speak(String text) {
        String s = Voice.clean(text);
        if (muted || !ttsReady || tts == null || s.isEmpty()) {
            setState(0);
            return;
        }
        tts.setPitch(Store.pitch(this));
        tts.setSpeechRate(Store.rate(this));
        setState(3);
        if (tts.speak(s.length() > 1500 ? s.substring(0, 1500) : s, TextToSpeech.QUEUE_FLUSH, null, "ultron_screen")
            == TextToSpeech.ERROR) {
            setState(0);
        }
    }

    // ---------- shutdown ----------

    @Override
    public void onDestroy() {
        closing = true;
        running = false;
        main.removeCallbacksAndMessages(null);
        try {
            if (sr != null) sr.destroy();
        } catch (Exception e) {
            // ignore
        }
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception e) {
                // ignore
            }
        }
        hideCard();
        if (wm != null) {
            try {
                if (panel != null) wm.removeView(panel);
            } catch (Exception e) {
                // ignore
            }
            try {
                if (bubble != null) wm.removeView(bubble);
            } catch (Exception e) {
                // ignore
            }
        }
        try {
            if (vdisplay != null) vdisplay.release();
            if (projection != null) projection.stop();
        } catch (Exception e) {
            // ignore
        }
        synchronized (lock) {
            if (held != null) held.close();
            held = null;
        }
        if (reader != null) reader.close();
        if (shotThread != null) shotThread.quit();
        super.onDestroy();
    }
}
