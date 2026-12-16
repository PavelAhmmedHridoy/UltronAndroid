package com.ultron.app;

import org.json.JSONObject;

import java.util.Locale;

/** Child component: turns the AI's text reply into ONE valid action object (or null if it is unusable). */
final class ActionParser {
    private static final String[] KNOWN = {
        "open_app", "open_url", "click", "type", "scroll", "back", "home", "wait", "next", "done", "fail"};

    private ActionParser() {
    }

    static JSONObject parse(String reply) {
        String json = firstObject(reply);
        if (json == null) return null;
        try {
            JSONObject o = new JSONObject(json);
            String act = o.optString("action", "").trim().toLowerCase(Locale.ROOT);
            for (String k : KNOWN) {
                if (k.equals(act)) {
                    o.put("action", act);
                    return o;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    static String action(JSONObject a) {
        return a.optString("action", "");
    }

    /** First balanced {...} in the text, so a reply with fences, chatter or two objects still works. */
    private static String firstObject(String s) {
        if (s == null) return null;
        int start = s.indexOf('{');
        if (start < 0) return null;
        int depth = 0;
        boolean inStr = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (c == '\\') i++;
                else if (c == '"') inStr = false;
                continue;
            }
            if (c == '"') inStr = true;
            else if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return s.substring(start, i + 1);
        }
        return null;
    }
}
