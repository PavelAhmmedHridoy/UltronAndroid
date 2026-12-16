package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Business answers that repeat: ONE fixed text with {topic} / {place} style holes. The AI only picks the template and
 * fills the holes with short words from the question; the sentences themselves are always the owner's own.
 * {name} (the sender's name) and {owner} (your name) are filled by the app, not by the AI.
 */
final class EmailTemplates {
    static final int MAX = 15;
    private static final Pattern HOLE = Pattern.compile("\\{([a-z_]{1,20})\\}");

    static final class Tpl {
        long id;
        String name = "", when = "", text = "";
    }

    private EmailTemplates() {
    }

    static synchronized ArrayList<Tpl> list(Context c) {
        ArrayList<Tpl> out = new ArrayList<Tpl>();
        try {
            JSONArray a = new JSONArray(EmailSend.p(c).getString("tpl", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Tpl t = new Tpl();
                t.id = o.optLong("id");
                t.name = o.optString("n");
                t.when = o.optString("w");
                t.text = o.optString("t");
                out.add(t);
            }
        } catch (Exception e) {
            // empty
        }
        return out;
    }

    static Tpl get(Context c, long id) {
        for (Tpl t : list(c)) if (t.id == id) return t;
        return null;
    }

    /** Returns null if saved, otherwise the reason it was refused. */
    static synchronized String add(Context c, String name, String when, String text) {
        name = EmailMime.clean(name, 40);
        when = EmailMime.clean(when, 200);
        text = text.trim();
        if (name.isEmpty() || when.length() < 5) return "Give a name and say when to use it (at least a few words).";
        if (text.length() < 5 || text.length() > 1500) return "The reply text must be 5 to 1500 characters.";
        if (holes(text).size() > 5) return "Use at most 5 holes like {topic} {place}.";
        ArrayList<Tpl> all = list(c);
        if (all.size() >= MAX) return "You already have " + MAX + " templates. Delete one first.";
        Tpl t = new Tpl();
        t.id = EmailSend.p(c).getLong("tpl_next", 1);
        t.name = name;
        t.when = when;
        t.text = text;
        all.add(t);
        EmailSend.p(c).edit().putLong("tpl_next", t.id + 1).apply();
        save(c, all);
        return null;
    }

    static synchronized boolean remove(Context c, long id) {
        ArrayList<Tpl> all = list(c);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id == id) {
                all.remove(i);
                save(c, all);
                return true;
            }
        }
        return false;
    }

    private static void save(Context c, ArrayList<Tpl> all) {
        try {
            JSONArray a = new JSONArray();
            for (Tpl t : all) a.put(new JSONObject().put("id", t.id).put("n", t.name).put("w", t.when).put("t", t.text));
            EmailSend.p(c).edit().putString("tpl", a.toString()).apply();
        } catch (Exception e) {
            // keep old copy
        }
    }

    /** Holes the AI must fill (not name / owner), in order, no repeats. */
    static ArrayList<String> holes(String text) {
        ArrayList<String> out = new ArrayList<String>();
        Matcher m = HOLE.matcher(text);
        while (m.find()) {
            String h = m.group(1);
            if (!h.equals("name") && !h.equals("owner") && !out.contains(h)) out.add(h);
        }
        return out;
    }

    static String fill(String text, JSONObject values, String senderName, String owner) {
        Matcher m = HOLE.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String h = m.group(1);
            String v;
            if (h.equals("name")) v = senderName.isEmpty() ? "there" : senderName;
            else if (h.equals("owner")) v = owner;
            else v = values == null ? "" : values.optString(h, "");
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
