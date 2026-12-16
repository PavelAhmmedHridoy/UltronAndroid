package com.ultron.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * Recurring jobs the owner created ("every weekday at 7 give me a briefing", "every Sunday 9 open the
 * weather app"). AlarmManager fires RoutineReceiver, which hands the job to the always-on AssistantService.
 * Kinds: brief = the morning briefing, ask = the AI answers a prompt, phone = Phone Control does a job.
 */
final class Routines {
    static final String ACTION = "com.ultron.app.ROUTINE";
    static final String EXTRA_ID = "routine_id";
    static final long BRIEF_ID = 1L;
    private static final String KEY = "assistant_routines";

    static final class Routine {
        long id;
        String name = "";
        String prompt = "";
        String kind = "ask";   // brief | ask | phone
        int minutes = 7 * 60;  // minutes after midnight
        int days = 0;          // 0 = every day, otherwise bit (Calendar.DAY_OF_WEEK - 1) per day
        boolean on = true;
    }

    private Routines() {
    }

    // ---------- storage ----------

    static synchronized ArrayList<Routine> load(Context c) {
        ArrayList<Routine> l = new ArrayList<Routine>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Routine r = new Routine();
                r.id = o.optLong("id");
                r.name = o.optString("name");
                r.prompt = o.optString("prompt");
                r.kind = o.optString("kind", "ask");
                r.minutes = o.optInt("min", 7 * 60);
                r.days = o.optInt("days", 0);
                r.on = o.optBoolean("on", true);
                l.add(r);
            }
        } catch (Exception e) {
            // empty
        }
        return l;
    }

    private static void save(Context c, ArrayList<Routine> l) {
        JSONArray a = new JSONArray();
        try {
            for (Routine r : l) {
                a.put(new JSONObject().put("id", r.id).put("name", r.name).put("prompt", r.prompt)
                    .put("kind", r.kind).put("min", r.minutes).put("days", r.days).put("on", r.on));
            }
        } catch (Exception e) {
            return;
        }
        Store.p(c).edit().putString(KEY, a.toString()).apply();
    }

    static synchronized Routine find(Context c, long id) {
        for (Routine r : load(c)) if (r.id == id) return r;
        return null;
    }

    static synchronized Routine findByName(Context c, String name) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (n.length() == 0) return null;
        for (Routine r : load(c)) if (r.name.toLowerCase(Locale.ROOT).contains(n)) return r;
        return null;
    }

    /** Adds or replaces (same id) and schedules it. */
    static synchronized void put(Context c, Routine r) {
        ArrayList<Routine> l = load(c);
        boolean found = false;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id == r.id) {
                l.set(i, r);
                found = true;
            }
        }
        if (!found) l.add(r);
        while (l.size() > 25) l.remove(0);
        save(c, l);
        schedule(c, r);
    }

    static synchronized void delete(Context c, long id) {
        ArrayList<Routine> l = load(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == id) l.remove(i);
        save(c, l);
        cancel(c, id);
    }

    // ---------- the morning briefing is just a routine with a fixed id ----------

    static Routine briefing(Context c) {
        return find(c, BRIEF_ID);
    }

    static void setBriefing(Context c, boolean on, int minutes) {
        Routine r = find(c, BRIEF_ID);
        if (r == null) {
            r = new Routine();
            r.id = BRIEF_ID;
            r.name = "Morning briefing";
            r.kind = "brief";
        }
        r.on = on;
        r.minutes = minutes;
        put(c, r);
    }

    // ---------- scheduling ----------

    static long nextTime(Routine r, long from) {
        Calendar cal = Calendar.getInstance();
        for (int d = 0; d <= 7; d++) {
            cal.setTimeInMillis(from);
            cal.add(Calendar.DAY_OF_YEAR, d);
            cal.set(Calendar.HOUR_OF_DAY, r.minutes / 60);
            cal.set(Calendar.MINUTE, r.minutes % 60);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= from) continue;
            int dow = cal.get(Calendar.DAY_OF_WEEK); // 1 = Sunday
            if (r.days == 0 || (r.days & (1 << (dow - 1))) != 0) return cal.getTimeInMillis();
        }
        return 0;
    }

    private static int req(long id) {
        return 5000 + (int) (id ^ (id >>> 32));
    }

    private static int imm() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private static PendingIntent pending(Context c, long id, int flag) {
        Intent i = new Intent(c, RoutineReceiver.class).setAction(ACTION).putExtra(EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, req(id), i, flag | imm());
    }

    static void cancel(Context c, long id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = pending(c, id, PendingIntent.FLAG_NO_CREATE);
        if (p != null) {
            am.cancel(p);
            p.cancel();
        }
    }

    static void schedule(Context c, Routine r) {
        if (!r.on) {
            cancel(c, r.id);
            return;
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = nextTime(r, System.currentTimeMillis() + 1000);
        if (at == 0) return;
        PendingIntent p = pending(c, r.id, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if (Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            else am.setExact(AlarmManager.RTC_WAKEUP, at, p);
        } catch (SecurityException e) {
            // exact alarms not allowed: a slightly late routine is better than none
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            else am.set(AlarmManager.RTC_WAKEUP, at, p);
        }
    }

    static void scheduleAll(Context c) {
        for (Routine r : load(c)) schedule(c, r);
    }

    // ---------- text helpers ----------

    private static final String[] DAY = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    static String describeDays(int mask) {
        if (mask == 0 || mask == 127) return "every day";
        if (mask == (2 | 4 | 8 | 16 | 32)) return "weekdays";
        if (mask == (1 | 64)) return "weekends";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(DAY[i]);
            }
        }
        return sb.toString();
    }

    /** "daily", "weekdays", "weekends", or a list such as "mon, wed, fri". Unknown text means every day. */
    static int parseDays(String s) {
        String t = s == null ? "" : s.toLowerCase(Locale.ROOT);
        if (t.contains("weekday")) return 2 | 4 | 8 | 16 | 32;
        if (t.contains("weekend")) return 1 | 64;
        int m = 0;
        String[] names = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};
        for (int i = 0; i < 7; i++) if (t.contains(names[i])) m |= 1 << i;
        return m == 127 ? 0 : m;
    }

    /** "07:30" or "7:30" or "7" to minutes after midnight, or -1. */
    static int parseTime(String s) {
        if (s == null) return -1;
        String t = s.trim();
        try {
            int colon = t.indexOf(':');
            int h = Integer.parseInt(colon < 0 ? t : t.substring(0, colon).trim());
            int m = colon < 0 ? 0 : Integer.parseInt(t.substring(colon + 1).trim());
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }
}
