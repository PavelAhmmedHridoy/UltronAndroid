package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Things that can wait: collected during the day, folded into the next briefing, then cleared. */
final class Digest {
    private static final String KEY = "assistant_digest";
    private static final int MAX = 40;
    private static final long KEEP_MS = 36L * 3600 * 1000;

    private Digest() {
    }

    static synchronized void add(Context c, String line) {
        try {
            JSONArray old = new JSONArray(Store.p(c).getString(KEY, "[]"));
            JSONArray out = new JSONArray();
            long now = System.currentTimeMillis();
            int start = Math.max(0, old.length() - (MAX - 1));
            for (int i = start; i < old.length(); i++) {
                JSONObject o = old.getJSONObject(i);
                if (now - o.optLong("t") < KEEP_MS) out.put(o);
            }
            out.put(new JSONObject().put("t", now).put("m", line));
            Store.p(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception e) {
            // ignore
        }
    }

    static synchronized ArrayList<String> items(Context c) {
        ArrayList<String> r = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) r.add(a.getJSONObject(i).optString("m"));
        } catch (Exception e) {
            // empty
        }
        return r;
    }

    static synchronized void clear(Context c) {
        Store.p(c).edit().remove(KEY).apply();
    }
}
