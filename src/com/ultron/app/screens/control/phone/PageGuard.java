package com.ultron.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cheap, local checks for Phone Control. They run on the text of the screen BEFORE anything is sent to the AI,
 * so a job that cannot go on stops at once with a clear reason instead of spending tokens:
 *  - the app is not installed, or is switched OFF in Browse Apps (the user's choice is never overridden),
 *  - the screen is a sensitive page (password, one-time code, card details): Ultron never types those,
 *  - the screen cannot be read at all (many login, banking and payment pages block screen reading).
 *
 * Android does not tell an accessibility service whether a window blocks screenshots, so this only reacts
 * to what Ultron can actually observe: such fields, or a screen that exposes nothing.
 */
final class PageGuard {
    static final int OK = 0, HOME = 1, WAIT = 2, STOP = 3;

    private static final String OFF_MARK = "(switched OFF for Ultron by the user";
    private static final Pattern FIELD = Pattern.compile(
        "\\b(otp|one[- ]time|verification code|security code|cvv|cvc|card number|passcode|pin)\\b",
        Pattern.CASE_INSENSITIVE);

    static final String SENSITIVE = "This is a sensitive page (sign-in, password, code or card details). "
        + "Ultron never types those, so it stopped here and sent nothing to the AI. "
        + "Sign in yourself, then ask me to continue.";
    static final String UNREADABLE = "Ultron can\u2019t read this screen. Many login, banking and payment pages "
        + "block screen reading and screenshots, so nothing was sent to the AI. "
        + "If the page was still loading, try again in a moment.";

    /** Why the last check said STOP. */
    String message = "";

    private final Context ctx;
    private int homes = 0;
    private int blanks = 0;

    PageGuard(Context c) {
        ctx = c.getApplicationContext();
    }

    /** Looks at one screen description. OK = go on, HOME/WAIT = act without the AI, STOP = give up with message. */
    int check(String snap) {
        if (snap == null) return OK;
        if (snap.contains(OFF_MARK)) {
            if (++homes > 2) {
                message = offMessage(label(ctx, pkgOf(snap)));
                return STOP;
            }
            return HOME;
        }
        if (snap.startsWith("APP: " + ctx.getPackageName() + "\n")) return OK; // Ultron's own screens
        if (!snap.contains("\n[")) {
            if (++blanks >= 6) {
                message = UNREADABLE;
                return STOP;
            }
            return WAIT;
        }
        blanks = 0;
        if (snap.contains("(password field, hidden)")) {
            message = SENSITIVE;
            return STOP;
        }
        for (String line : snap.split("\n")) {
            if (line.contains(" editable") && FIELD.matcher(line).find()) {
                message = SENSITIVE;
                return STOP;
            }
        }
        return OK;
    }

    // ---------- apps that are switched OFF or not installed ----------

    static String offMessage(String label) {
        return label + " is switched OFF in Browse Apps, so Ultron can\u2019t open, read or use it. "
            + "Switch it ON in Settings, Manage Apps, Installed Apps to allow it.";
    }

    /** Label of an app switched OFF that the request names, or null. */
    static String excludedMention(Context c, String goal) {
        Set<String> blocked = Store.blockedApps(c);
        if (blocked.isEmpty() || goal == null) return null;
        String g = " " + norm(goal) + " ";
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                if (!blocked.contains(ri.activityInfo.packageName)) continue;
                String name = String.valueOf(ri.loadLabel(pm));
                String l = norm(name);
                if (l.length() >= 3 && g.contains(" " + l + " ")) return name;
            }
        } catch (RuntimeException e) {
            // cannot list apps: opening an OFF app is still refused when it is attempted
        }
        return null;
    }

    /** A clear sentence when open_app failed, or null if it did not fail (or failed for another reason). */
    static String openFailure(String res, String app) {
        if (res == null) return null;
        String a = app == null || app.trim().isEmpty() ? "that app" : "\u201C" + app.trim() + "\u201D";
        if (res.startsWith("blocked:") && res.contains("switched OFF")) {
            String name = res.substring("blocked:".length()).trim();
            int k = name.indexOf(" is switched OFF");
            return offMessage(k > 0 ? name.substring(0, k) : a);
        }
        if (res.startsWith("error: no installed app")) {
            return a + " isn\u2019t installed on this phone, so Ultron can\u2019t open it.";
        }
        if (res.startsWith("error: cannot launch") || res.startsWith("error: Android blocked opening")) {
            return "Android wouldn\u2019t let Ultron open " + a + ". It may be disabled, restricted, or have no launch screen.";
        }
        return null;
    }

    /** True if a job result is a failure or a stop (used to pick the icon in chat). */
    static boolean isFailure(String r) {
        return r == null || r.startsWith("Couldn\u2019t finish") || r.startsWith("Stopped") || r.startsWith("Stuck")
            || r.startsWith("AI error") || r.startsWith("Error") || r.startsWith("The AI did not")
            || r.startsWith("Accessibility was");
    }

    // ---------- helpers ----------

    private static String pkgOf(String snap) {
        int a = snap.indexOf("APP: ");
        if (a < 0) return "";
        int b = snap.indexOf('\n', a);
        return snap.substring(a + 5, b < 0 ? snap.length() : b).trim();
    }

    private static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg.isEmpty() ? "This app" : pkg;
        }
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
