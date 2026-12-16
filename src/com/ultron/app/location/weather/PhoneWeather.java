package com.ultron.app;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Weather from the PHONE'S OWN weather screen (the default weather app, or the Google weather card), not from Ultron.
 * Ultron opens it, reads the temperature through its Accessibility service, saves it and brings you back.
 * Only runs when you tap "Read phone weather".
 */
final class PhoneWeather {
    interface Done {
        /** Main thread. error is null on success. */
        void done(String error);
    }

    static final String[] PKGS = {
        "com.google.android.apps.weather", "com.sec.android.daemonapp", "com.miui.weather2", "net.oneplus.weather",
        "com.oneplus.weather", "com.coloros.weather2", "com.oplus.weather", "com.huawei.android.totemweather",
        "com.motorola.weather", "com.htc.Weather"};
    static final String[] CONDS = {
        "Thunderstorm", "Partly cloudy", "Mostly cloudy", "Mostly sunny", "Mostly clear", "Overcast", "Cloudy", "Drizzle",
        "Showers", "Rain", "Snow", "Sleet", "Fog", "Haze", "Mist", "Smoke", "Windy", "Sunny", "Clear"};
    private static final Pattern TEMP = Pattern.compile("(-?\\d{1,2})\\s?\u00B0\\s?(?:([CF])(?![A-Za-z]))?");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]{1,80})\"");
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static boolean reading = false;

    private PhoneWeather() {
    }

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_phoneweather", Context.MODE_PRIVATE);
    }

    static boolean isReading() {
        return reading;
    }

    static boolean has(Context c) {
        return p(c).contains("t");
    }

    static long age(Context c) {
        long t = p(c).getLong("t", 0);
        return t == 0 ? Long.MAX_VALUE : System.currentTimeMillis() - t;
    }

    static String temp(Context c) {
        return p(c).getString("temp", "");
    }

    static String cond(Context c) {
        return p(c).getString("cond", "");
    }

    static String source(Context c) {
        return p(c).getString("src", "");
    }

    /** Text added to every agent's prompt. */
    static String block(Context c) {
        if (!has(c) || age(c) > 6L * 3600 * 1000) {
            return "\n\nWEATHER: there is no recent reading from the phone's own weather. If asked about the weather, "
                + "tell the owner to tap \"Read phone weather\" on the Dashboard.";
        }
        return "\n\nWEATHER read from the phone's own weather screen (" + source(c) + ", " + (age(c) / 60000)
            + " min ago): " + temp(c) + (cond(c).isEmpty() ? "" : ", " + cond(c)) + ". Screen text: " + p(c).getString("raw", "")
            + " Use this for weather questions; if it is old, say so.";
    }

    private static Intent findIntent(Context c) {
        PackageManager pm = c.getPackageManager();
        for (String k : PKGS) {
            Intent i = pm.getLaunchIntentForPackage(k);
            if (i != null) return i;
        }
        Intent s = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "weather");
        if (s.resolveActivity(pm) != null) return s;
        Intent v = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather"));
        return v.resolveActivity(pm) != null ? v : null;
    }

    /** Opens the phone's weather, waits for the temperature to show, saves it, returns to Ultron. */
    static void read(final Activity a, final Done cb) {
        if (reading) {
            cb.done("Already reading the weather");
            return;
        }
        if (UltronAccessibilityService.instance == null) {
            cb.done("Turn on Ultron in Android Accessibility first (Settings > Manage Apps)");
            return;
        }
        Intent i = findIntent(a);
        if (i == null) {
            cb.done("No weather app or Google search found on this phone");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            a.startActivity(i);
        } catch (Exception e) {
            cb.done("Couldn't open the phone's weather");
            return;
        }
        reading = true;
        final Context app = a.getApplicationContext();
        final int[] tries = {0};
        final String[] last = {""};
        final Runnable[] step = new Runnable[1];
        step[0] = new Runnable() {
            @Override
            public void run() {
                UltronAccessibilityService s = UltronAccessibilityService.instance;
                if (s == null) {
                    end(cb, "Accessibility was turned off");
                    return;
                }
                String snap = s.snapshot();
                if (snap.contains("switched OFF for Ultron")) {
                    end(cb, "That weather app is switched OFF for Ultron in Browse Apps");
                    return;
                }
                int nl = snap.indexOf('\n');
                String pkg = snap.startsWith("APP: ") && nl > 5 ? snap.substring(5, nl).trim() : "";
                if (!pkg.equals(app.getPackageName())) {
                    String text = quoted(snap);
                    String t = temp(text);
                    if (t != null) {
                        if (t.equals(last[0])) { // same reading twice in a row: the screen has finished loading
                            save(app, pkg, t, cond(text), text);
                            back(app);
                            end(cb, null);
                            return;
                        }
                        last[0] = t;
                    }
                }
                if (++tries[0] >= 16) {
                    end(cb, "Couldn't read a temperature. Is the weather screen showing?");
                    return;
                }
                UI.postDelayed(this, 1000);
            }
        };
        UI.postDelayed(step[0], 2500);
    }

    private static void end(Done cb, String err) {
        reading = false;
        cb.done(err);
    }

    private static String quoted(String snap) {
        StringBuilder sb = new StringBuilder();
        Matcher m = QUOTED.matcher(snap);
        String prev = "";
        while (m.find() && sb.length() < 900) {
            String t = m.group(1).trim();
            if (t.isEmpty() || t.equals(prev)) continue;
            if (sb.length() > 0) sb.append(" | ");
            sb.append(t);
            prev = t;
        }
        return sb.toString();
    }

    static String temp(String text) {
        Matcher m = TEMP.matcher(text);
        if (!m.find()) return null;
        return m.group(1) + "\u00B0" + (m.group(2) == null ? "" : m.group(2));
    }

    static String cond(String text) {
        String low = text.toLowerCase();
        int best = Integer.MAX_VALUE;
        String hit = "";
        for (String k : CONDS) {
            int x = low.indexOf(k.toLowerCase());
            if (x >= 0 && x < best) {
                best = x;
                hit = k;
            }
        }
        return hit;
    }

    private static void save(Context app, String pkg, String temp, String cond, String raw) {
        String label = pkg;
        try {
            PackageManager pm = app.getPackageManager();
            label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            // keep the package name
        }
        p(app).edit().putString("temp", temp).putString("cond", cond).putString("src", label)
            .putString("raw", raw).putLong("t", System.currentTimeMillis()).apply();
    }

    private static void back(Context app) {
        Intent b = new Intent(app, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            UltronAccessibilityService s = UltronAccessibilityService.instance;
            Context from = s != null ? (Context) s : app;
            from.startActivity(b);
        } catch (Exception e) {
            // the Dashboard shows the reading the next time it is opened
        }
    }
}
