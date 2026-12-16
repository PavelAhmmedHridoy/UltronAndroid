package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** What the assistant did while you were away. A small ring buffer, kept on the phone only. */
final class ActivityLog {
    private static final String KEY = "assistant_log";
    private static final int MAX = 80;

    private ActivityLog() {
    }

    static synchronized void add(Context c, String kind, String text) {
        if (text == null || text.trim().length() == 0) return;
        SharedPreferences sp = Store.p(c);
        try {
            JSONArray old = new JSONArray(sp.getString(KEY, "[]"));
            JSONArray out = new JSONArray();
            int start = Math.max(0, old.length() - (MAX - 1));
            for (int i = start; i < old.length(); i++) out.put(old.get(i));
            String t = text.trim();
            if (t.length() > 400) t = t.substring(0, 400) + "...";
            out.put(new JSONObject().put("t", System.currentTimeMillis()).put("k", kind).put("m", t));
            sp.edit().putString(KEY, out.toString()).apply();
        } catch (Exception e) {
            // logging must never break the assistant
        }
    }

    /** Newest first. Each item is {time, kind, message}. */
    static synchronized ArrayList<Object[]> recent(Context c, int limit) {
        ArrayList<Object[]> r = new ArrayList<Object[]>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(KEY, "[]"));
            for (int i = a.length() - 1; i >= 0 && r.size() < limit; i--) {
                JSONObject o = a.getJSONObject(i);
                r.add(new Object[]{o.optLong("t"), o.optString("k"), o.optString("m")});
            }
        } catch (Exception e) {
            // empty list
        }
        return r;
    }

    static synchronized void clear(Context c) {
        Store.p(c).edit().remove(KEY).apply();
    }
}
