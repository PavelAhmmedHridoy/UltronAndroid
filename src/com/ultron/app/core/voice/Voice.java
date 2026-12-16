package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;
import java.util.List;

final class Voice extends VoiceP3 {
    void killRecognizerLater() {
        final SpeechRecognizer old = sr;
        sr = null;
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (old != null) {
                    try {
                        old.destroy();
                    } catch (Exception e) {
                        // ignore
                    }
                }
            }
        });
    }

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static List<String> split(String text, int max) {
        List<String> out = new ArrayList<String>();
        String rest = text.trim();
        while (rest.length() > max) {
            int cut = Math.max(rest.lastIndexOf(". ", max), rest.lastIndexOf("? ", max));
            cut = Math.max(cut, rest.lastIndexOf("! ", max));
            if (cut < max / 2) cut = rest.lastIndexOf(' ', max);
            if (cut <= 0) cut = max;
            out.add(rest.substring(0, cut + 1).trim());
            rest = rest.substring(cut + 1).trim();
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }

    void speak(String text) {
        if (destroyed) return;
        if (text == null || text.trim().isEmpty() || ttsFailed) {
            ui.post(doneRunnable);
            return;
        }
        if (!ttsReady || tts == null) {
            pending = text;
            ui.removeCallbacks(initWatch);
            ui.postDelayed(initWatch, 7000);
            return;
        }
        if (sr != null) cancelListening();
        gen++;
        focus(true);
        try {
            VoiceStyle.apply(act, tts);
        } catch (Exception e) {
            // ignore
        }
        List<String> chunks = split(text, 3000);
        boolean ok = true;
        for (int i = 0; i < chunks.size(); i++) {
            String id = gen + ":" + i + (i == chunks.size() - 1 ? ":L" : "");
            int r = tts.speak(chunks.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, id);
            if (r == TextToSpeech.ERROR) {
                ok = false;
                break;
            }
        }
        if (!ok) {
            gen++;
            focus(false);
            ui.post(doneRunnable);
            return;
        }
        setState(SPEAKING);
        float rate = clamp(Store.rate(act), 0.4f, 2f);
        long est = 3500L + (long) (text.length() * 80L / rate);
        ui.removeCallbacks(speakWatch);
        ui.postDelayed(speakWatch, Math.min(est, 240000L));
    }

    void stopSpeaking() {
        gen++;
        pending = null;
        ui.removeCallbacks(speakWatch);
        ui.removeCallbacks(initWatch);
        if (tts != null && ttsReady) {
            try {
                tts.stop();
            } catch (Exception e) {
                // ignore
            }
        }
        focus(false);
        if (state == SPEAKING) setState(IDLE);
    }

    void finished(String id) {
        if (id == null || destroyed) return;
        String[] p = id.split(":");
        int g;
        try {
            g = Integer.parseInt(p[0]);
        } catch (NumberFormatException e) {
            return;
        }
        if (g != gen) return;
        if (p.length > 2 && "L".equals(p[2])) speakDone();
    }

    void speakDone() {
        if (destroyed) return;
        ui.removeCallbacks(speakWatch);
        focus(false);
        if (state == SPEAKING) setState(IDLE);
        cb.onSpeakDone();
    }

    void setState(int s) {
        if (state == s) return;
        state = s;
        cb.onState(s);
    }

    void destroy() {
        destroyed = true;
        ui.removeCallbacksAndMessages(null);
        killRecognizer();
        focus(false);
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception e) {
                // ignore
            }
            tts = null;
        }
    }

    static String clean(String s) {
        if (s == null) return "";
        String t = s.replaceAll("(?s)```.*?```", " (code omitted) ");
        t = t.replaceAll("`([^`]*)`", "$1");
        t = t.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        t = t.replaceAll("(?m)^\\s*[-*\\u2022]\\s+", "");
        t = t.replaceAll("(?m)^\\s*#+\\s*", "");
        t = t.replaceAll("[*_~>#|]+", " ");
        t = t.replaceAll("[\\uD800-\\uDFFF]", "");
        t = t.replaceAll("\\s+", " ").trim();
        return t;
    }

    Voice(Context a, Listener l) {
        act = a;
        cb = l;
        audio = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        try {
            tts = new TextToSpeech(a.getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    onTtsInit(status);
                }
            });
        } catch (Exception e) {
            ttsFailed = true;
        }
    }
}
