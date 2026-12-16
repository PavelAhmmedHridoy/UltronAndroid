package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Saves tasks as JSON in the app's SharedPreferences and keeps reminders in sync. */
final class TaskStore {
    private static final String KEY = "tasks";

    static ArrayList<Task> load(Context c) {
        ArrayList<Task> out = new ArrayList<Task>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Task t = new Task();
                t.id = o.optLong("id");
                t.title = o.optString("title");
                t.notes = o.optString("notes");
                t.due = o.optLong("due", 0);
                t.remind = o.optBoolean("remind", false);
                t.done = o.optBoolean("done", false);
                t.created = o.optLong("created", 0);
                t.question = o.optString("question", "");
                t.answer = o.optString("answer", "");
                t.every = o.optLong("every", 0); t.untilAt = o.optLong("untilAt", 0); t.url = o.optString("url", ""); t.path = o.optString("path", ""); t.format = o.optString("format", ""); t.ai = o.optBoolean("ai", false);
                out.add(t);
            }
        } catch (JSONException e) {
            // start empty
        }
        return out;
    }

    static void save(Context c, List<Task> list) {
        JSONArray a = new JSONArray();
        for (Task t : list) {
            try {
                a.put(new JSONObject().put("id", t.id).put("title", t.title).put("notes", t.notes)
                    .put("due", t.due).put("remind", t.remind).put("done", t.done).put("created", t.created)
                    .put("question", t.question).put("answer", t.answer)
                    .put("every", t.every).put("untilAt", t.untilAt).put("url", t.url).put("path", t.path)
                    .put("format", t.format).put("ai", t.ai));
            } catch (JSONException e) {
                // skip bad row
            }
        }
        Store.p(c).edit().putString(KEY, a.toString()).apply();
    }

    static Task find(Context c, long id) {
        for (Task t : load(c)) {
            if (t.id == id) return t;
        }
        return null;
    }

    static Task add(Context c, Task t) {
        ArrayList<Task> list = load(c);
        t.id = System.currentTimeMillis();
        boolean clash;
        do {
            clash = false;
            for (Task x : list) {
                if (x.id == t.id) {
                    t.id++;
                    clash = true;
                }
            }
        } while (clash);
        t.created = System.currentTimeMillis();
        list.add(t);
        save(c, list);
        Reminders.schedule(c, t);
        if (t.every > 0) LiveService.start(c);
        return t;
    }

    static void update(Context c, Task t) {
        ArrayList<Task> list = load(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == t.id) list.set(i, t);
        }
        save(c, list);
        Reminders.schedule(c, t);
    }

    static void delete(Context c, long id) {
        ArrayList<Task> list = load(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) list.remove(i);
        }
        save(c, list);
        Reminders.cancel(c, id);
    }

    /** Open tasks first (soonest due first, undated last), finished ones after. */
    static void sort(List<Task> l) {
        Collections.sort(l, new Comparator<Task>() {
            @Override
            public int compare(Task a, Task b) {
                if (a.done != b.done) return a.done ? 1 : -1;
                if (a.done) return Long.compare(b.created, a.created);
                long da = a.due > 0 ? a.due : Long.MAX_VALUE;
                long db = b.due > 0 ? b.due : Long.MAX_VALUE;
                if (da != db) return da < db ? -1 : 1;
                return Long.compare(a.created, b.created);
            }
        });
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

    /** 0 = today, 1 = tomorrow, -1 = yesterday ... */
    static int dayDiff(long due) {
        long d0 = dayStart(System.currentTimeMillis());
        return (int) Math.round((dayStart(due) - d0) / 86400000.0);
    }

    static String describe(long due) {
        if (due <= 0) return "No date";
        int diff = dayDiff(due);
        String time = new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(due));
        if (diff == 0) return "Today · " + time;
        if (diff == 1) return "Tomorrow · " + time;
        if (diff == -1) return "Yesterday · " + time;
        String date = new SimpleDateFormat(diff > 0 && diff < 7 ? "EEEE" : "d MMM", Locale.getDefault())
            .format(new Date(due));
        return date + " · " + time;
    }
}
