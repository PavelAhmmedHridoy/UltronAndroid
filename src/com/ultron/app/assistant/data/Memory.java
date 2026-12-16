package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Long-term memory: short facts the owner told Ultron to remember (name of a sister, usual gym time, a
 * preference). Stored on the phone, injected into every prompt, editable from the Assistant screen.
 * Never store passwords, card numbers or codes here: add() refuses anything that looks like one.
 */
final class Memory {
    private static final String KEY = "assistant_memory";
    private static final int MAX_FACTS = 60;
    private static final int MAX_LEN = 200;

    private Memory() {
    }

    static synchronized ArrayList<String> all(Context c) {
        ArrayList<String> l = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (Exception e) {
            // empty
        }
        return l;
    }

    private static void save(Context c, ArrayList<String> l) {
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        Store.p(c).edit().putString(KEY, a.toString()).apply();
    }

    /** Returns null when saved, otherwise the reason it was refused. */
    static synchronized String add(Context c, String fact) {
        String f = fact == null ? "" : fact.trim().replace('\n', ' ');
        if (f.length() == 0) return "Nothing to remember.";
        if (f.length() > MAX_LEN) f = f.substring(0, MAX_LEN);
        if (Triage.looksSecret(f)) return "That looks like a password, code or card number, so I did not store it.";
        ArrayList<String> l = all(c);
        for (String s : l) if (s.equalsIgnoreCase(f)) return null;
        l.add(f);
        while (l.size() > MAX_FACTS) l.remove(0);
        save(c, l);
        return null;
    }

    /** Removes every fact containing the given text (case-insensitive). Returns how many were removed. */
    static synchronized int forget(Context c, String match) {
        String m = match == null ? "" : match.trim().toLowerCase(Locale.ROOT);
        if (m.length() == 0) return 0;
        ArrayList<String> l = all(c);
        int n = 0;
        for (int i = l.size() - 1; i >= 0; i--) {
            if (l.get(i).toLowerCase(Locale.ROOT).contains(m)) {
                l.remove(i);
                n++;
            }
        }
        if (n > 0) save(c, l);
        return n;
    }

    static synchronized void removeAt(Context c, int index) {
        ArrayList<String> l = all(c);
        if (index >= 0 && index < l.size()) {
            l.remove(index);
            save(c, l);
        }
    }

    /** Text added to prompts. Empty when nothing is stored. */
    static String block(Context c) {
        ArrayList<String> l = all(c);
        if (l.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n\nTHINGS YOUR OWNER TOLD YOU TO REMEMBER (use them when relevant, never recite them unprompted):\n");
        for (String s : l) sb.append("- ").append(s).append('\n');
        return sb.toString();
    }
}
