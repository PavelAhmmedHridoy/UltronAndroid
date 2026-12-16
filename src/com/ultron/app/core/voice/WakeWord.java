package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.regex.Pattern;

/**
 * "Hey Ultron". While Voice Hub is listening, Ultron answers only what is said with its name in it, or said
 * within a few seconds of its last reply (a conversation). Everything else it hears is ignored. Off by default.
 * There is no separate recognizer: it uses the one Voice Hub already runs, so it needs the same network and mic.
 */
final class WakeWord {
    private static final long COMMAND_MS = 60000L; // from hearing the name until the reply is done
    private static final long FOLLOW_UP_MS = 10000L; // after a reply: time to say the next thing
    private static final Pattern NAME = Pattern.compile(
        "(?i)\\b(ultron|ultran|ultrin|ultrawn|altron|oltron|ultra on|all tron|alt ron)\\b");
    private static final Pattern GREETING = Pattern.compile("(?i)^\\s*(hey|hi|ok|okay|hello)\\b[\\s,]*");

    private static volatile long awakeUntil;

    private WakeWord() {
    }

    static boolean enabled(Context c) {
        return Store.p(c).getBoolean("wake_word", false);
    }

    static void set(Context c, boolean on) {
        Store.p(c).edit().putBoolean("wake_word", on).apply();
        awakeUntil = 0;
    }

    /** Null: not said to Ultron, ignore it. Empty: only its name was said. Otherwise: the request. */
    static String gate(Context c, String said) {
        if (!enabled(c)) return said;
        boolean named = NAME.matcher(said).find();
        long now = System.currentTimeMillis();
        if (!named && now > awakeUntil) return null;
        awakeUntil = now + COMMAND_MS;
        String s = named ? GREETING.matcher(NAME.matcher(said).replaceAll(" ")).replaceFirst("") : said;
        return s.replaceAll("^[\\s,.!?]+|[\\s,.!?]+$", "");
    }

    /** Asks Android to leave Ultron out of battery saving, which cuts the mic and network when the phone sleeps. */
    static void allowBackground(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (Build.VERSION.SDK_INT >= 23 && pm != null && !pm.isIgnoringBatteryOptimizations(c.getPackageName())) {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + c.getPackageName()));
                if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            }
        } catch (RuntimeException e) {
            // not available on this phone
        }
    }

    /** After Ultron finished speaking: keep listening for a follow-up a little longer, only if it was awake. */
    static void settle() {
        long now = System.currentTimeMillis();
        if (now < awakeUntil) awakeUntil = now + FOLLOW_UP_MS;
    }
}
