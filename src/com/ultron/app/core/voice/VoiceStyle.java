package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Voice type for Ultron's speech: Ultron (your own sliders), Male, Female or Child. Each type remembers its own
 * installed voice. Without one, the type is faked by shifting pitch on the default voice. Phones rarely ship real
 * child voices, so Child is a female voice made higher and lighter. Voice.speak calls apply() before every reply.
 * android.speech.tts.Voice is written in full because this package already has its own class named Voice.
 */
final class VoiceStyle {
    static final String[] LABELS = {"Ultron", "Male", "Female", "Child"};
    private static final float[] FAKE = {0f, 0.7f, 1.15f, 1.8f};
    private static final float[] REAL = {0f, 1.0f, 1.0f, 1.6f};
    private static final float[] RATE = {0f, 0.95f, 1.0f, 1.1f};
    /** Google voice codes (the part after "-x-" in the name). A good guess, not a promise. */
    private static final String G_FEMALE = " iob iog sfg tpc tpf gba gbc aua auc ";
    private static final String G_MALE = " iol iom tpd gbb gbd aub aud ";

    private VoiceStyle() {
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ultron_voice_style", 0);
    }

    static int preset(Context c) {
        return Math.max(0, Math.min(3, p(c).getInt("preset", 0)));
    }

    static void setPreset(Context c, int i) {
        p(c).edit().putInt("preset", i).apply();
    }

    /** The exact voice saved for the current type, or "" for automatic. */
    static String voiceName(Context c) {
        return p(c).getString("voice_" + preset(c), "");
    }

    static void setVoiceName(Context c, String n) {
        p(c).edit().putString("voice_" + preset(c), n == null ? "" : n).apply();
    }

    private static float clamp(float v) {
        return Math.max(0.3f, Math.min(2f, v));
    }

    /** Ultron = your slider as it is. Other types start from their own pitch, and your slider still fine-tunes it. */
    static float pitch(Context c, boolean realVoice) {
        int i = preset(c);
        float s = Store.pitch(c);
        return i == 0 ? clamp(s) : clamp((realVoice ? REAL[i] : FAKE[i]) * s / 0.6f);
    }

    static float rate(Context c) {
        int i = preset(c);
        float s = Store.rate(c);
        return i == 0 ? clamp(s) : clamp(RATE[i] * s / 0.9f);
    }

    private static boolean named(String n) {
        return n.contains("male") || n.contains("smtf") || n.contains("smtm");
    }

    /** 2 = female, 1 = male, 0 = unknown. Uses the name, Samsung codes, then the Google voice code table. */
    static int gender(String name) {
        String n = name.toLowerCase(Locale.US);
        if (n.contains("female") || n.contains("smtf")) return 2;
        if (n.contains("male") || n.contains("smtm")) return 1;
        int i = n.indexOf("-x-");
        if (i < 0 || n.length() < i + 6) return 0;
        String code = " " + n.substring(i + 3, i + 6) + " ";
        return G_FEMALE.contains(code) ? 2 : (G_MALE.contains(code) ? 1 : 0);
    }

    private static String lang(TextToSpeech tts) {
        Locale l = null;
        try {
            l = tts.getLanguage();
        } catch (Exception ignored) {
        }
        return (l == null ? Locale.getDefault() : l).getLanguage();
    }

    /** Installed voices for the current speech language, offline ones first. */
    static List<android.speech.tts.Voice> installed(TextToSpeech tts) {
        List<android.speech.tts.Voice> out = new ArrayList<android.speech.tts.Voice>();
        try {
            Set<android.speech.tts.Voice> all = tts.getVoices();
            String lg = lang(tts);
            if (all != null) for (android.speech.tts.Voice v : all) {
                if (lg.equals(v.getLocale().getLanguage())) out.add(v);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(out, new Comparator<android.speech.tts.Voice>() {
            @Override
            public int compare(android.speech.tts.Voice a, android.speech.tts.Voice b) {
                int n = (a.isNetworkConnectionRequired() ? 1 : 0) - (b.isNetworkConnectionRequired() ? 1 : 0);
                return n != 0 ? n : a.getName().compareTo(b.getName());
            }
        });
        return out;
    }

    static String label(android.speech.tts.Voice v) {
        int g = gender(v.getName());
        String sure = named(v.getName().toLowerCase(Locale.US)) ? "" : ", likely";
        return v.getName() + (g == 1 ? "  (male" + sure + ")" : (g == 2 ? "  (female" + sure + ")" : ""))
            + (v.isNetworkConnectionRequired() ? "  online" : "");
    }

    /** The voice this type will use, or null when nothing matches (then the default voice is pitch-shifted). */
    static android.speech.tts.Voice pick(Context c, TextToSpeech tts) {
        List<android.speech.tts.Voice> l = installed(tts);
        String saved = voiceName(c);
        if (!saved.isEmpty()) for (android.speech.tts.Voice v : l) if (v.getName().equals(saved)) return v;
        int i = preset(c);
        if (i == 0) return null;
        int want = i == 1 ? 1 : 2;
        for (android.speech.tts.Voice v : l) if (gender(v.getName()) == want) return v;
        return null;
    }

    /** Sets voice, pitch and speed on the engine. Called right before each spoken reply. */
    static void apply(Context c, TextToSpeech tts) {
        try {
            android.speech.tts.Voice v = pick(c, tts);
            if (v == null) v = tts.getDefaultVoice();
            android.speech.tts.Voice cur = tts.getVoice();
            if (v != null && (cur == null || !cur.getName().equals(v.getName()))) tts.setVoice(v);
            tts.setPitch(pitch(c, pick(c, tts) != null));
            tts.setSpeechRate(rate(c));
        } catch (Exception ignored) {
        }
    }
}
