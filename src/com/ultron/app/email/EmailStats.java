package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Email MEMORY. One small record for every mail Ultron read: when, who, subject, topic, and what happened to it
 * (replied / skipped / auto / draft / failed / blocked). Everything else (counts, topics, people, graph) is worked out from these
 * records, so clearing a topic or a person is just removing records. Stored on the phone only (prefs "ultron_email_send").
 * Clearing the data never clears the list of already-handled mails, so Ultron never answers an old mail twice.
 * Also keeps the BLOCK list (address or @domain): Auto-reply only reads mail from blocked senders.
 */
final class EmailStats {
    static final int MAX = 3000;

    static final class Rec {
        long t;
        String who = "", name = "", subj = "", topic = "other", st = "";
    }

    private EmailStats() {
    }

    // ---------- records ----------

    static synchronized ArrayList<Rec> all(Context c) {
        ArrayList<Rec> out = new ArrayList<Rec>();
        try {
            JSONArray a = new JSONArray(EmailSend.p(c).getString("stats", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Rec r = new Rec();
                r.t = o.optLong("t");
                r.who = o.optString("w");
                r.name = o.optString("n");
                r.subj = o.optString("s");
                r.topic = o.optString("o", "other");
                r.st = o.optString("st");
                out.add(r);
            }
        } catch (Exception e) {
            // empty
        }
        return out;
    }

    private static void save(Context c, ArrayList<Rec> l) {
        try {
            JSONArray a = new JSONArray();
            int from = Math.max(0, l.size() - MAX);
            for (int i = from; i < l.size(); i++) {
                Rec r = l.get(i);
                a.put(new JSONObject().put("t", r.t).put("w", r.who).put("n", r.name).put("s", r.subj).put("o", r.topic).put("st", r.st));
            }
            EmailSend.p(c).edit().putString("stats", a.toString()).apply();
        } catch (Exception e) {
            // keep old copy
        }
    }

    static String normTopic(String s) {
        String t = EmailMime.clean(s == null ? "" : s, 24).trim().toLowerCase(Locale.ROOT);
        return t.isEmpty() ? "other" : t;
    }

    static synchronized void add(Context c, String who, String name, String subj, String topic, String st) {
        ArrayList<Rec> l = all(c);
        Rec r = new Rec();
        r.t = System.currentTimeMillis();
        r.who = who == null ? "" : who.toLowerCase(Locale.ROOT);
        r.name = name == null ? "" : name;
        r.subj = subj == null ? "" : subj;
        r.topic = normTopic(topic);
        r.st = st;
        l.add(r);
        save(c, l);
    }

    static synchronized int clearAll(Context c) {
        int n = all(c).size();
        EmailSend.p(c).edit().remove("stats").apply();
        return n;
    }

    static synchronized int clearTopic(Context c, String topic) {
        String q = topic.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return 0;
        ArrayList<Rec> l = all(c);
        ArrayList<Rec> keep = new ArrayList<Rec>();
        for (Rec r : l) if (!r.topic.toLowerCase(Locale.ROOT).contains(q)) keep.add(r);
        save(c, keep);
        return l.size() - keep.size();
    }

    static synchronized int clearPerson(Context c, String who) {
        String q = who.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return 0;
        ArrayList<Rec> l = all(c);
        ArrayList<Rec> keep = new ArrayList<Rec>();
        for (Rec r : l) {
            if (!(r.who.contains(q) || r.name.toLowerCase(Locale.ROOT).contains(q))) keep.add(r);
        }
        save(c, keep);
        return l.size() - keep.size();
    }

    // ---------- numbers ----------

    static int count(ArrayList<Rec> l, String st) {
        int n = 0;
        for (Rec r : l) if (st.equals(r.st)) n++;
        return n;
    }

    /** Waiting for the owner: drafts that were not sent + new mails Auto-reply has not handled yet. */
    static int pending(Context c) {
        int n = EmailDrafts.list(c).size();
        if (EmailSend.autoOn(c)) {
            long since = EmailSend.autoSince(c);
            for (EmailClient.Msg m : EmailReader.cached(c)) {
                if (m.when > 0 && m.when < since) continue;
                String key = "A|" + EmailMime.clean(m.from + "|" + m.subject + "|" + m.when, 200);
                if (!EmailBiz.seen(c, key)) n++;
            }
        }
        return n;
    }

    /** Most common topics: each entry {topic, count}. */
    static ArrayList<String[]> topics(Context c, int limit) {
        LinkedHashMap<String, Integer> map = new LinkedHashMap<String, Integer>();
        for (Rec r : all(c)) {
            Integer v = map.get(r.topic);
            map.put(r.topic, v == null ? 1 : v + 1);
        }
        ArrayList<String[]> out = new ArrayList<String[]>();
        for (Map.Entry<String, Integer> e : map.entrySet()) out.add(new String[]{e.getKey(), String.valueOf(e.getValue())});
        sortDesc(out, 1);
        return new ArrayList<String[]>(out.subList(0, Math.min(limit, out.size())));
    }

    /** Most frequent senders: each entry {address, name, count}. */
    static ArrayList<String[]> people(Context c, int limit) {
        LinkedHashMap<String, Integer> map = new LinkedHashMap<String, Integer>();
        LinkedHashMap<String, String> names = new LinkedHashMap<String, String>();
        for (Rec r : all(c)) {
            if (r.who.isEmpty()) continue;
            Integer v = map.get(r.who);
            map.put(r.who, v == null ? 1 : v + 1);
            names.put(r.who, r.name);
        }
        ArrayList<String[]> out = new ArrayList<String[]>();
        for (Map.Entry<String, Integer> e : map.entrySet()) out.add(new String[]{e.getKey(), names.get(e.getKey()), String.valueOf(e.getValue())});
        sortDesc(out, 2);
        return new ArrayList<String[]>(out.subList(0, Math.min(limit, out.size())));
    }

    private static void sortDesc(ArrayList<String[]> l, final int col) {
        Collections.sort(l, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return Integer.parseInt(b[col]) - Integer.parseInt(a[col]);
            }
        });
    }

    /** Result [0] = received per day, [1] = replied per day, oldest first, last entry = today. labels gets the day of the month. */
    static int[][] perDay(Context c, int days, String[] labels) {
        int[][] out = new int[2][days];
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
        String[] keys = new String[days];
        Calendar cal = Calendar.getInstance();
        for (int i = days - 1; i >= 0; i--) {
            keys[i] = f.format(cal.getTime());
            labels[i] = String.valueOf(cal.get(Calendar.DAY_OF_MONTH));
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        for (Rec r : all(c)) {
            String k = f.format(new Date(r.t));
            for (int i = 0; i < days; i++) {
                if (keys[i].equals(k)) {
                    out[0][i]++;
                    if ("replied".equals(r.st)) out[1][i]++;
                    break;
                }
            }
        }
        return out;
    }

    static String summary(Context c) {
        ArrayList<Rec> l = all(c);
        if (l.isEmpty()) return "\uD83D\uDCCA Email memory is empty. It fills as Ultron reads new mail with Auto-reply on.";
        String[] lab = new String[7];
        int[][] d = perDay(c, 7, lab);
        int week = 0, weekRep = 0;
        for (int i = 0; i < 7; i++) {
            week += d[0][i];
            weekRep += d[1][i];
        }
        StringBuilder sb = new StringBuilder("\uD83D\uDCCA Email memory\n");
        sb.append("Received: ").append(l.size()).append("  \u00B7  Replied: ").append(count(l, "replied"))
            .append("  \u00B7  Read only: ").append(count(l, "skipped") + count(l, "auto"))
            .append("  \u00B7  Pending: ").append(pending(c))
            .append("  \u00B7  Blocked: ").append(count(l, "blocked")).append('\n');
        sb.append("Today: ").append(d[0][6]).append(" received, ").append(d[1][6]).append(" replied  \u00B7  Last 7 days: ")
            .append(week).append(" received, ").append(weekRep).append(" replied\n");
        ArrayList<String[]> t = topics(c, 6);
        sb.append("\nTop topics: ");
        for (int i = 0; i < t.size(); i++) sb.append(i == 0 ? "" : ", ").append(t.get(i)[0]).append(" (").append(t.get(i)[1]).append(')');
        ArrayList<String[]> p = people(c, 5);
        sb.append("\nTop people: ");
        for (int i = 0; i < p.size(); i++) {
            sb.append(i == 0 ? "" : ", ").append(p.get(i)[1].isEmpty() ? p.get(i)[0] : p.get(i)[1]).append(" (").append(p.get(i)[2]).append(')');
        }
        sb.append("\n\nemail graph  \u00B7  email history  \u00B7  email clear data  \u00B7  email clear topic X  \u00B7  email clear person X");
        return sb.toString();
    }

    static String history(Context c) {
        ArrayList<Rec> l = all(c);
        if (l.isEmpty()) return "Nothing in the email memory yet.";
        StringBuilder sb = new StringBuilder("\uD83D\uDCD6 Last mails (newest last):\n");
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.US);
        for (int i = Math.max(0, l.size() - 12); i < l.size(); i++) {
            Rec r = l.get(i);
            sb.append(f.format(new Date(r.t))).append("  ").append(r.st.toUpperCase(Locale.ROOT)).append("  ")
                .append(r.name.isEmpty() ? r.who : r.name).append(" - ").append(EmailMime.clean(r.subj, 40))
                .append("  [").append(r.topic).append("]\n");
        }
        return sb.toString().trim();
    }

    // ---------- block list ----------

    static synchronized ArrayList<String> blocked(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(EmailSend.p(c).getString("blocked", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception e) {
            // empty
        }
        return out;
    }

    private static void saveBlocked(Context c, ArrayList<String> l) {
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        EmailSend.p(c).edit().putString("blocked", a.toString()).apply();
    }

    static boolean isBlocked(Context c, String addr) {
        if (addr == null || addr.isEmpty()) return false;
        String a = addr.toLowerCase(Locale.ROOT);
        for (String e : blocked(c)) {
            if (e.startsWith("@") ? a.endsWith(e) : a.equals(e)) return true;
        }
        return false;
    }

    /** Accepts name@site.com or a whole domain (@site.com or site.com). Returns the saved entry, or "" if it is not an address. */
    static synchronized String block(Context c, String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        String entry = EmailSend.firstAddress(t);
        if (entry.isEmpty()) {
            if (t.startsWith("@")) t = t.substring(1);
            if (!t.matches("[a-z0-9\\-]+(\\.[a-z0-9\\-]+)+")) return "";
            entry = "@" + t;
        }
        ArrayList<String> l = blocked(c);
        if (!l.contains(entry)) l.add(entry);
        saveBlocked(c, l);
        return entry;
    }

    static synchronized boolean unblock(Context c, String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        String entry = t.startsWith("@") || t.indexOf('@') > 0 ? t : "@" + t;
        ArrayList<String> l = blocked(c);
        boolean ok = l.remove(t) | l.remove(entry);
        saveBlocked(c, l);
        return ok;
    }
}
