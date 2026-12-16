package com.ultron.app;

import android.content.Context;

import java.util.HashSet;
import java.util.Set;

/** Every switch of the always-on assistant. All default to OFF: only the owner turns things on. */
final class AssistantPrefs {
    private AssistantPrefs() {
    }

    /** Master switch: "on duty" 24/7. */
    static boolean on(Context c) {
        return Store.p(c).getBoolean("as_on", false);
    }

    static void setOn(Context c, boolean b) {
        Store.p(c).edit().putBoolean("as_on", b).apply();
    }

    /** Read notifications of the chosen apps and triage them. */
    static boolean watch(Context c) {
        return Store.p(c).getBoolean("as_watch", false);
    }

    static void setWatch(Context c, boolean b) {
        Store.p(c).edit().putBoolean("as_watch", b).apply();
    }

    /** Only these apps are ever read. Empty = nothing is read. */
    static Set<String> watched(Context c) {
        return new HashSet<String>(Store.p(c).getStringSet("as_watched", new HashSet<String>()));
    }

    static void setWatched(Context c, Set<String> s) {
        Store.p(c).edit().putStringSet("as_watched", s).apply();
    }

    static boolean quietOn(Context c) {
        return Store.p(c).getBoolean("as_quiet_on", true);
    }

    static void setQuietOn(Context c, boolean b) {
        Store.p(c).edit().putBoolean("as_quiet_on", b).apply();
    }

    /** Minutes after midnight. */
    static int quietStart(Context c) {
        return Store.p(c).getInt("as_quiet_start", 23 * 60);
    }

    static int quietEnd(Context c) {
        return Store.p(c).getInt("as_quiet_end", 7 * 60);
    }

    static void setQuiet(Context c, int start, int end) {
        Store.p(c).edit().putInt("as_quiet_start", start).putInt("as_quiet_end", end).apply();
    }

    static boolean inQuietHours(Context c) {
        if (!quietOn(c)) return false;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int now = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
        int s = quietStart(c), e = quietEnd(c);
        if (s == e) return false;
        return s < e ? (now >= s && now < e) : (now >= s || now < e);
    }

    static boolean speakBriefing(Context c) {
        return Store.p(c).getBoolean("as_speak_brief", false);
    }

    static void setSpeakBriefing(Context c, boolean b) {
        Store.p(c).edit().putBoolean("as_speak_brief", b).apply();
    }

    static String hhmm(int minutes) {
        return String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
