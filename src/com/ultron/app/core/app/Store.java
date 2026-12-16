package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

final class Store {
    static final String DEFAULT_MODEL = "gemini-flash-latest";

    static SharedPreferences p(Context c) {
        Providers.attach(c);
        return c.getSharedPreferences("ultron", Context.MODE_PRIVATE);
    }

    static String keyId(String k) {
        return Integer.toHexString(k.hashCode());
    }

    /** The Gemini key, whichever provider is active. */
    static String geminiKey(Context c) {
        return p(c).getString("key", "");
    }

    /** The Gemini model, whichever provider is active. */
    static String geminiModel(Context c) {
        return p(c).getString("model", DEFAULT_MODEL);
    }

    static String key(Context c) {
        if (Providers.custom(c)) return Providers.gatingKey(c);
        return geminiKey(c);
    }

    static void setKey(Context c, String k) {
        p(c).edit().putString("key", k).remove("verified_for").apply();
    }

    static boolean verified(Context c) {
        if (Providers.custom(c)) return Providers.verified(c);
        String k = geminiKey(c);
        return !k.isEmpty() && keyId(k).equals(p(c).getString("verified_for", ""));
    }

    static void setVerified(Context c) {
        p(c).edit().putString("verified_for", keyId(geminiKey(c))).apply();
    }

    static String model(Context c) {
        if (Providers.custom(c)) return Providers.model(c, Providers.activeId(c));
        return geminiModel(c);
    }

    static void setModel(Context c, String m) {
        p(c).edit().putString("model", m).apply();
    }

    static String system(Context c) {
        return p(c).getString("system", "");
    }

    static void setSystem(Context c, String s) {
        p(c).edit().putString("system", s).apply();
    }

    static float temp(Context c) {
        return p(c).getFloat("temp", 1.0f);
    }

    static void setTemp(Context c, float t) {
        p(c).edit().putFloat("temp", t).apply();
    }

    static boolean typewriter(Context c) {
        return p(c).getBoolean("typewriter", true);
    }

    static void setTypewriter(Context c, boolean b) {
        p(c).edit().putBoolean("typewriter", b).apply();
    }

    static boolean haptics(Context c) {
        return p(c).getBoolean("haptics", true);
    }

    static void setHaptics(Context c, boolean b) {
        p(c).edit().putBoolean("haptics", b).apply();
    }

    static boolean voiceReply(Context c) {
        return p(c).getBoolean("voice_reply", true);
    }

    static void setVoiceReply(Context c, boolean b) {
        p(c).edit().putBoolean("voice_reply", b).apply();
    }

    static boolean handsFree(Context c) {
        return p(c).getBoolean("hands_free", true);
    }

    static void setHandsFree(Context c, boolean b) {
        p(c).edit().putBoolean("hands_free", b).apply();
    }

    /** Apps the user switched OFF in Browse Apps. Everything not listed is allowed, so new apps work as before. */
    static java.util.Set<String> blockedApps(Context c) {
        return new java.util.HashSet<String>(
            p(c).getStringSet("blocked_apps", new java.util.HashSet<String>()));
    }

    /** False only for apps the user switched OFF. Ultron itself is always allowed. */
    static boolean appAllowed(Context c, String pkg) {
        if (pkg == null || pkg.equals(c.getPackageName())) return true;
        return !p(c).getStringSet("blocked_apps", new java.util.HashSet<String>()).contains(pkg);
    }

    static void setAppAllowed(Context c, String pkg, boolean allowed) {
        java.util.Set<String> s = blockedApps(c);
        if (allowed) s.remove(pkg);
        else s.add(pkg);
        p(c).edit().putStringSet("blocked_apps", s).apply();
    }

    /** The user's own choice for Phone Control. Only the user (toggle, Stop pill, notification) changes it. */
    static boolean phoneControl(Context c) {
        return p(c).getBoolean("phone_control", false);
    }

    static void setPhoneControl(Context c, boolean b) {
        p(c).edit().putBoolean("phone_control", b).apply();
    }

    static float pitch(Context c) {
        return p(c).getFloat("voice_pitch", 0.6f);
    }

    static void setPitch(Context c, float v) {
        p(c).edit().putFloat("voice_pitch", v).apply();
    }

    static float rate(Context c) {
        return p(c).getFloat("voice_rate", 0.9f);
    }

    static void setRate(Context c, float v) {
        p(c).edit().putFloat("voice_rate", v).apply();
    }

    static String history(Context c) {
        return p(c).getString("history", "[]");
    }

    static void setHistory(Context c, String json) {
        p(c).edit().putString("history", json).apply();
    }

    static String models(Context c) {
        if (!keyId(geminiKey(c)).equals(p(c).getString("models_key", ""))) return "[]";
        return p(c).getString("models", "[]");
    }

    static void setModels(Context c, String json) {
        p(c).edit().putString("models", json).putString("models_key", keyId(geminiKey(c))).apply();
    }
}
