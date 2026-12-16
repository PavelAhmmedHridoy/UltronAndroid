package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reads incoming notifications from the apps the owner chose and decides what deserves attention.
 * Privacy rules, enforced here and not by the AI: nothing that looks like a code, password or card number
 * ever leaves the phone; only the owner's chosen apps are read; only a short title and text are sent.
 * The assistant never sends, calls or pays by itself: a suggested action becomes an approval card.
 */
final class Triage {
    static final String CHANNEL_ALERT = "ultron_assistant_alert_v1";
    static final String CHANNEL_INFO = "ultron_assistant_info_v1";

    /** One notification waiting to be judged. */
    static final class Item {
        String app = "";
        String title = "";
        String text = "";
        long time = System.currentTimeMillis();
    }

    private static final Pattern DIGITS = Pattern.compile("\\b\\d{4,8}\\b");
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]?){13,19}\\b");
    private static final String[] SECRET_WORDS = {
        "otp", "one-time", "one time", "verification code", "security code", "passcode", "password",
        "cvv", "your pin", "login code", "sign-in code", "authentication code", "2fa", "do not share"
    };

    private Triage() {
    }

    /** True for text that must never be sent to an AI, stored or logged. */
    static boolean looksSecret(String s) {
        if (s == null) return false;
        String l = s.toLowerCase(Locale.ROOT);
        for (String w : SECRET_WORDS) if (l.contains(w)) return true;
        if (CARD.matcher(s).find()) return true;
        // a bare 4-8 digit number next to the word code/pin is a one-time code
        return DIGITS.matcher(s).find() && (l.contains("code") || l.contains(" pin"));
    }

    private static final String SYSTEM =
        "You are the notification filter of a personal assistant on its owner's phone. You get a numbered list of "
        + "notifications. For EACH one decide a priority: 0 = ignore (ads, promos, spam, social noise, system chatter), "
        + "1 = digest (worth knowing, can wait), 2 = notify now (a real person is waiting for the owner, a deadline, "
        + "a delivery or booking change, a payment problem), 3 = critical (an emergency, safety, or something that "
        + "cannot wait an hour). Be strict: most items are 0 or 1. Reply with ONLY a JSON array, no markdown, one "
        + "object per notification: {\"i\":1,\"p\":2,\"s\":\"one short plain sentence for the owner\","
        + "\"reply\":\"optional short suggested reply the owner could send, only for messages from a person\","
        + "\"do\":\"optional, ONLY when PHONE CONTROL is on and p is 2 or 3: ONE plain sentence telling a phone "
        + "operator what to tap, for example Open WhatsApp and reply to Sam: on my way. Never involve money, "
        + "deleting, calls, passwords or codes\"}. "
        + "Write s in the language of the notification. Never invent facts that are not in the text.";

    /** Judges a batch (run on the assistant thread). */
    static void process(Context c, ArrayList<Item> batch) {
        if (batch.isEmpty() || Store.key(c).isEmpty()) return;
        StringBuilder sb = new StringBuilder("Current time: ").append(TaskAI.now()).append("\n");
        sb.append("PHONE CONTROL: ").append(AgentService.running ? "on" : "off").append('\n');
        sb.append(Memory.block(c)).append("\nNOTIFICATIONS:\n");
        for (int i = 0; i < batch.size(); i++) {
            Item it = batch.get(i);
            sb.append(i + 1).append(". [").append(it.app).append("] ").append(it.title).append(": ")
                .append(it.text).append('\n');
        }
        String reply;
        try {
            reply = Api.generate(Store.key(c), Store.model(c), Api.single(sb.toString()), SYSTEM, 0.1f);
        } catch (Exception e) {
            ActivityLog.add(c, "error", "Could not triage " + batch.size() + " notification(s): " + e.getMessage());
            return;
        }
        int a = reply.indexOf('[');
        int b = reply.lastIndexOf(']');
        if (a < 0 || b <= a) return;
        try {
            JSONArray arr = new JSONArray(reply.substring(a, b + 1));
            boolean quiet = AssistantPrefs.inQuietHours(c);
            for (int k = 0; k < arr.length(); k++) {
                JSONObject o = arr.optJSONObject(k);
                if (o == null) continue;
                int idx = o.optInt("i", 0) - 1;
                if (idx < 0 || idx >= batch.size()) continue;
                Item it = batch.get(idx);
                int p = Math.max(0, Math.min(3, o.optInt("p", 1)));
                String s = o.optString("s", "").trim();
                String rep = o.optString("reply", "").trim();
                if (s.isEmpty() || p == 0) continue;
                if (looksSecret(s) || looksSecret(rep)) continue;
                String act = o.optString("do", "").trim();
                if (act.length() > 0 && p >= 2 && AgentService.running) {
                    Approvals.propose(c, act, it.app + ": " + s); // never runs by itself: the owner must tap Approve
                }
                if (p == 2 && quiet) p = 1; // quiet hours: only critical things interrupt
                if (p == 1) {
                    Digest.add(c, it.app + ": " + s);
                    ActivityLog.add(c, "digest", it.app + ": " + s);
                } else {
                    ActivityLog.add(c, p == 3 ? "critical" : "alert", it.app + ": " + s);
                    alert(c, it, s, rep, p == 3);
                }
            }
        } catch (Exception e) {
            ActivityLog.add(c, "error", "Could not read the triage answer.");
        }
    }

    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ALERT) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL_ALERT, "Ultron alerts",
                NotificationManager.IMPORTANCE_HIGH));
        }
        if (nm.getNotificationChannel(CHANNEL_INFO) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL_INFO, "Ultron briefings",
                NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    private static int imm() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private static void alert(Context c, Item it, String summary, String reply, boolean critical) {
        ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String body = summary + (reply.isEmpty() ? "" : "\n\nSuggested reply: " + reply);
        Intent open = new Intent(c, ChatActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(c, 11, open, PendingIntent.FLAG_UPDATE_CURRENT | imm());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL_ALERT) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle((critical ? "Urgent \u00B7 " : "Ultron \u00B7 ") + it.app)
            .setContentText(summary)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(tap).setAutoCancel(true);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
        try {
            nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), b.build());
        } catch (Exception e) {
            // notifications blocked
        }
    }
}
