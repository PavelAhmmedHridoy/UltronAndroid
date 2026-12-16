package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Worker log kept on the phone. Every failure lands here with the file and line, so errors are easy to find. */
final class WorkerLog {
    private static final int MAX_CHARS = 14000;

    private WorkerLog() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_worker_log", Context.MODE_PRIVATE);
    }

    static synchronized void add(Context c, String level, String msg) {
        try {
            String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                + " " + level + " " + String.valueOf(msg).replace('\n', ' ');
            String all = sp(c).getString("log", "");
            all = all.isEmpty() ? line : all + "\n" + line;
            if (all.length() > MAX_CHARS) {
                int cut = all.indexOf('\n', all.length() - MAX_CHARS);
                all = cut < 0 ? all.substring(all.length() - MAX_CHARS) : all.substring(cut + 1);
            }
            sp(c).edit().putString("log", all).apply();
        } catch (Throwable ignored) {
            // the log must never crash the worker
        }
    }

    static void info(Context c, String m) {
        add(c, "info", m);
    }

    static void warn(Context c, String m) {
        add(c, "WARN", m);
    }

    static void err(Context c, String where, Throwable t) {
        add(c, "ERR", where + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage() + where(t));
    }

    private static String where(Throwable t) {
        for (StackTraceElement e : t.getStackTrace()) {
            if (e.getClassName().startsWith("com.ultron")) return " @" + e.getFileName() + ":" + e.getLineNumber();
        }
        return "";
    }

    static String text(Context c, int lines) {
        String all = sp(c).getString("log", "");
        if (all.isEmpty()) return "";
        String[] p = all.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, p.length - lines); i < p.length; i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(p[i]);
        }
        return sb.toString();
    }

    static void clear(Context c) {
        sp(c).edit().remove("log").apply();
    }
}
