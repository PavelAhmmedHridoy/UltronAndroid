package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Saved translations of the app's fixed texts. One map per language, English text -> translated text. */
final class LangStrings {
    private static final HashMap<String, String> cache = new HashMap<String, String>();
    private static String loaded = "";

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_lang", Context.MODE_PRIVATE);
    }

    /** The English text, or its translation when the app language has one saved. */
    static synchronized String t(Context c, String en) {
        if (en == null || en.isEmpty()) return en;
        String code = Lang.resolvedUi(c);
        if (code.equals("en")) return en;
        if (!code.equals(loaded)) load(c, code);
        String v = cache.get(en);
        return v == null || v.isEmpty() ? en : v;
    }

    private static void load(Context c, String code) {
        cache.clear();
        loaded = code;
        try {
            JSONObject o = new JSONObject(sp(c).getString("m_" + code, "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                cache.put(k, o.optString(k, ""));
            }
        } catch (Exception e) {
            cache.clear();
        }
    }

    /** True when every fixed text was translated for this language. */
    static boolean complete(Context c, String code) {
        return code.equals("en") || sp(c).getBoolean("ok_" + code, false);
    }

    static boolean any(Context c, String code) {
        return code.equals("en") || sp(c).contains("m_" + code);
    }

    static synchronized void save(Context c, String code, Map<String, String> map, boolean ok) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : map.entrySet()) o.put(e.getKey(), e.getValue());
        } catch (Exception e) {
            return;
        }
        sp(c).edit().putString("m_" + code, o.toString()).putBoolean("ok_" + code, ok).apply();
        loaded = "";
    }

    static synchronized void clear(Context c, String code) {
        sp(c).edit().remove("m_" + code).remove("ok_" + code).apply();
        loaded = "";
    }
}
