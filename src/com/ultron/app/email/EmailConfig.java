package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Email login and switches. Saved in app-private prefs "ultron_email" (the cached inbox lives there too). */
final class EmailConfig {
    static final String[] NAMES = {"Gmail", "Yahoo", "iCloud", "Other"};
    static final String[] HOSTS = {"imap.gmail.com", "imap.mail.yahoo.com", "imap.mail.me.com", ""};
    static final int PORT = 993;

    private EmailConfig() {
    }

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_email", Context.MODE_PRIVATE);
    }

    static int provider(Context c) {
        int i = p(c).getInt("prov", 0);
        return i < 0 || i >= NAMES.length ? 0 : i;
    }

    static String address(Context c) {
        return p(c).getString("addr", "");
    }

    static String password(Context c) {
        return p(c).getString("pass", "");
    }

    static String customHost(Context c) {
        return p(c).getString("host", "");
    }

    static String host(Context c) {
        int i = provider(c);
        return i < HOSTS.length - 1 ? HOSTS[i] : customHost(c).trim();
    }

    static boolean configured(Context c) {
        return !address(c).isEmpty() && !password(c).isEmpty() && !host(c).isEmpty();
    }

    /** Owner switch: may the AI see sender + subject of unread mail? Default ON. */
    static boolean share(Context c) {
        return p(c).getBoolean("share", true);
    }

    static void setShare(Context c, boolean on) {
        p(c).edit().putBoolean("share", on).apply();
    }

    static void save(Context c, int prov, String addr, String pass, String host) {
        String pw = pass.trim();
        if (prov == 0) pw = pw.replace(" ", ""); // Google shows app passwords in groups of 4
        boolean keepShare = share(c);
        p(c).edit().clear().putInt("prov", prov).putString("addr", addr.trim()).putString("pass", pw)
            .putString("host", host.trim()).putBoolean("share", keepShare).apply();
    }

    /** Forgets the login AND the cached headers. */
    static void clear(Context c) {
        p(c).edit().clear().apply();
    }
}
