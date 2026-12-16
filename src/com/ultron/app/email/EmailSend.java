package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sending settings and small helpers. Own prefs file "ultron_email_send", so "Save and test"
 * (which clears "ultron_email") never resets the switches or the drafts.
 */
final class EmailSend {
    static final int DAILY_MAX = Integer.MAX_VALUE; // no daily limit
    private static final Pattern ADDR = Pattern.compile("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(?:\\.[A-Za-z0-9\\-]+)+");

    private EmailSend() {
    }

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_email_send", Context.MODE_PRIVATE);
    }

    /** Owner switch: may Ultron send a draft at all? Default OFF. Even ON, each send needs the typed command. */
    static boolean sendOn(Context c) {
        return p(c).getBoolean("send_on", false);
    }

    static void setSendOn(Context c, boolean on) {
        p(c).edit().putBoolean("send_on", on).apply();
    }

    /** Owner switch: may the AI read the message text when writing a reply? Default OFF. */
    static boolean aiReadsText(Context c) {
        return p(c).getBoolean("ai_text", false);
    }

    static void setAiReadsText(Context c, boolean on) {
        p(c).edit().putBoolean("ai_text", on).apply();
    }

    /** Business mode (default OFF = Personal: every mail is reviewed by the owner). */
    static boolean business(Context c) {
        return p(c).getBoolean("biz", false);
    }

    static void setBusiness(Context c, boolean on) {
        p(c).edit().putBoolean("biz", on).apply();
    }

    /** Business only: send template answers without review. Default OFF = review first. */
    static boolean auto(Context c) {
        return p(c).getBoolean("biz_auto", false);
    }

    static void setAuto(Context c, boolean on) {
        p(c).edit().putBoolean("biz_auto", on).apply();
    }

    static final int AUTO_MAX = Integer.MAX_VALUE; // no daily limit
    static final int PER_SENDER = Integer.MAX_VALUE; // no limit per sender (unused)
    static boolean autoOn(Context c) { return autoAi(c) && BgPower.on(c); } // active only while Background power is ON

    /** AUTO-REPLY: the AI reads each new mail, answers the ones that need it and SENDS at once. Default OFF. */
    static boolean autoAi(Context c) {
        return p(c).getBoolean("auto_ai", false);
    }

    /** Turning it on also allows sending + reading text (the owner's own decision) and remembers the start time, so old mail is never answered. */
    static void setAutoAi(Context c, boolean on) {
        android.content.SharedPreferences.Editor e = p(c).edit().putBoolean("auto_ai", on);
        if (on) e.putBoolean("send_on", true).putBoolean("ai_text", true).putLong("auto_since", System.currentTimeMillis() - 60000L);
        e.apply();
    }

    /** Owner's writing style for auto-replies, e.g. "friendly, a bit funny, short". Empty = default. */
    static String style(Context c) {
        return p(c).getString("style", "");
    }

    static void setStyle(Context c, String s) {
        p(c).edit().putString("style", EmailMime.clean(s, 300)).apply();
    }

    static String styleRule(Context c) {
        String s = style(c);
        return s.isEmpty() ? "" : " The owner wants this writing style: " + s + ".";
    }

    static long autoSince(Context c) {
        return p(c).getLong("auto_since", System.currentTimeMillis());
    }

    static int autoToday(Context c) {
        SharedPreferences p = p(c);
        return today().equals(p.getString("aday", "")) ? p.getInt("an", 0) : 0;
    }

    static void countAuto(Context c) {
        p(c).edit().putString("aday", today()).putInt("an", autoToday(c) + 1).apply();
    }

    static String smtpHost(Context c) {
        switch (EmailConfig.provider(c)) {
            case 0:
                return "smtp.gmail.com";
            case 1:
                return "smtp.mail.yahoo.com";
            case 2:
                return "smtp.mail.me.com";
            default:
                String h = EmailConfig.host(c);
                return h.startsWith("imap.") ? "smtp." + h.substring(5) : h;
        }
    }

    /** 465 = TLS from the start, 587 = STARTTLS (iCloud). */
    static int smtpPort(Context c) {
        return EmailConfig.provider(c) == 2 ? 587 : 465;
    }

    static boolean valid(String a) {
        return a != null && a.length() <= 254 && ADDR.matcher(a).matches();
    }

    static String firstAddress(String text) {
        Matcher m = ADDR.matcher(text);
        return m.find() ? m.group() : "";
    }

    /** How many different addresses are written in this text. */
    static int countAddresses(String text) {
        Matcher m = ADDR.matcher(text);
        java.util.HashSet<String> set = new java.util.HashSet<String>();
        while (m.find()) set.add(m.group().toLowerCase(Locale.ROOT));
        return set.size();
    }

    /** The address inside a From or Reply-To header value ("" if none). */
    static String addrOf(String header) {
        String h = EmailMime.decode(header);
        Matcher lt = Pattern.compile("<([^<>\\s]+)>").matcher(h);
        if (lt.find() && valid(lt.group(1))) return lt.group(1);
        return firstAddress(h);
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    static int sentToday(Context c) {
        SharedPreferences p = p(c);
        return today().equals(p.getString("day", "")) ? p.getInt("n", 0) : 0;
    }

    static void countSend(Context c) {
        p(c).edit().putString("day", today()).putInt("n", sentToday(c) + 1).apply();
    }
}
