package com.ultron.app;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Reads events from the phone's own calendar (Google Calendar synced to the phone). READ ONLY: nothing is ever written. */
final class CalendarReader {
    static final int REQ = 4721;

    static final class Event {
        String title = "", where = "";
        long start, end;
        boolean allDay;
    }

    private CalendarReader() {
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    static void request(Activity a) {
        a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ);
    }

    static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** All-day events are stored as UTC midnight; this gives the same date at local midnight. */
    private static long localMidnight(long utc) {
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utc);
        Calendar l = Calendar.getInstance();
        l.clear();
        l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        return l.getTimeInMillis();
    }

    /** Events from the start of today for the next `days` days, soonest first. Empty if the permission is off. */
    static ArrayList<Event> upcoming(Context c, int days) {
        ArrayList<Event> out = new ArrayList<Event>();
        if (!allowed(c)) return out;
        long from = dayStart(System.currentTimeMillis());
        long to = from + days * 86400000L;
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, from);
        ContentUris.appendId(b, to);
        Cursor q = null;
        try {
            q = c.getContentResolver().query(b.build(), new String[]{CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION}, null, null, CalendarContract.Instances.BEGIN + " ASC");
            while (q != null && q.moveToNext() && out.size() < 40) {
                Event e = new Event();
                e.title = q.getString(0) == null || q.getString(0).trim().isEmpty() ? "(no title)" : q.getString(0).trim();
                e.start = q.getLong(1);
                e.end = q.getLong(2);
                e.allDay = q.getInt(3) == 1;
                e.where = q.getString(4) == null ? "" : q.getString(4).trim();
                if (e.allDay) {
                    e.start = localMidnight(e.start);
                    e.end = localMidnight(e.end);
                }
                if (e.end <= from) continue;
                out.add(e);
            }
        } catch (Exception ex) {
            // no calendar available: empty list
        } finally {
            if (q != null) q.close();
        }
        return out;
    }

    /** 0 = today, 1 = tomorrow... (an event already running counts as today). */
    static int dayIndex(Event e) {
        long today = dayStart(System.currentTimeMillis());
        return (int) Math.max(0, (dayStart(e.start) - today) / 86400000L);
    }

    static String when(Event e) {
        if (e.allDay) return "All day";
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.getDefault());
        return f.format(new Date(e.start)) + (e.end > e.start ? "-" + f.format(new Date(e.end)) : "");
    }

    /** Text added to every agent's prompt and to the morning briefing. */
    static String block(Context c) {
        if (!allowed(c)) {
            return "\n\nCALENDAR: not connected. If asked about the schedule, say the owner can allow Calendar on the Dashboard.";
        }
        ArrayList<Event> list = upcoming(c, 3);
        StringBuilder sb = new StringBuilder("\n\nCALENDAR (from the phone's calendar, read only; you cannot change it). ");
        String[] names = {"Today", "Tomorrow", "In 2 days"};
        for (int d = 0; d < 3; d++) {
            StringBuilder day = new StringBuilder();
            for (Event e : list) {
                if (dayIndex(e) != d) continue;
                if (day.length() > 0) day.append("; ");
                day.append(when(e)).append(' ').append(e.title).append(e.where.isEmpty() ? "" : " @ " + e.where);
            }
            sb.append(names[d]).append(": ").append(day.length() == 0 ? "nothing" : day.toString()).append(". ");
        }
        return sb.toString();
    }
}
