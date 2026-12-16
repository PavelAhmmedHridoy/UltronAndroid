package com.ultron.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * The safety valve. When the assistant itself (not the owner) thinks the phone should do something, such as
 * reply to a message, it cannot just do it: it posts a card with Approve and Dismiss. Only a tap on Approve
 * hands the job to Phone Control. Money, deletions, passwords and codes are refused outright.
 */
final class Approvals {
    static final String ACTION_APPROVE = "com.ultron.app.APPROVE";
    static final String ACTION_DISMISS = "com.ultron.app.DISMISS";
    static final String EXTRA_ID = "approval_id";
    private static final String KEY = "assistant_approvals";
    private static final long EXPIRE_MS = 6L * 3600 * 1000;
    private static final int MAX = 10;

    private static final String[] FORBIDDEN = {
        "pay ", "payment", "purchase", "buy ", "transfer", "send money", "wire ", "bank", "delete", "uninstall",
        "factory reset", "password", "passcode", "otp", "pin ", "card", "subscribe to", "unsubscribe", "call "
    };

    private Approvals() {
    }

    /** True when the assistant is allowed to even suggest this job. */
    static boolean allowed(String goal) {
        if (goal == null) return false;
        String g = " " + goal.toLowerCase(Locale.ROOT) + " ";
        for (String f : FORBIDDEN) if (g.contains(f)) return false;
        return !Triage.looksSecret(goal);
    }

    static synchronized void propose(Context c, String goal, String why) {
        if (!allowed(goal) || !AgentService.running) return;
        long id = System.currentTimeMillis();
        try {
            JSONArray old = new JSONArray(Store.p(c).getString(KEY, "[]"));
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, old.length() - (MAX - 1)); i < old.length(); i++) {
                JSONObject o = old.getJSONObject(i);
                if (id - o.optLong("id") > EXPIRE_MS) continue;
                if (o.optString("goal").equalsIgnoreCase(goal)) return; // already waiting
                out.put(o);
            }
            out.put(new JSONObject().put("id", id).put("goal", goal).put("why", why));
            Store.p(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception e) {
            return;
        }
        card(c, id, goal, why);
        ActivityLog.add(c, "proposal", "Waiting for your OK: " + goal);
    }

    private static int imm() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private static void card(Context c, long id, String goal, String why) {
        Triage.ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        int rc = (int) (id & 0x7fffffff);
        Intent yes = new Intent(c, ApprovalReceiver.class).setAction(ACTION_APPROVE).putExtra(EXTRA_ID, id);
        Intent no = new Intent(c, ApprovalReceiver.class).setAction(ACTION_DISMISS).putExtra(EXTRA_ID, id);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, Triage.CHANNEL_ALERT) : new Notification.Builder(c);
        String body = (why == null || why.isEmpty() ? "" : why + "\n\n") + "Do on your phone: " + goal;
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle("Ultron wants your OK")
            .setContentText(goal)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .addAction(android.R.drawable.ic_menu_send, "Approve",
                PendingIntent.getBroadcast(c, rc, yes, PendingIntent.FLAG_UPDATE_CURRENT | imm()))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss",
                PendingIntent.getBroadcast(c, rc + 1, no, PendingIntent.FLAG_UPDATE_CURRENT | imm()))
            .setAutoCancel(false);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
        try {
            nm.notify(rc, b.build());
        } catch (Exception e) {
            // notifications blocked
        }
    }

    /** Removes the item and returns its goal, or null when it expired or is gone. */
    private static synchronized String take(Context c, long id) {
        String goal = null;
        try {
            JSONArray old = new JSONArray(Store.p(c).getString(KEY, "[]"));
            JSONArray out = new JSONArray();
            for (int i = 0; i < old.length(); i++) {
                JSONObject o = old.getJSONObject(i);
                if (o.optLong("id") == id) {
                    if (System.currentTimeMillis() - id <= EXPIRE_MS) goal = o.optString("goal");
                } else {
                    out.put(o);
                }
            }
            Store.p(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception e) {
            // nothing
        }
        return goal;
    }

    static void approve(Context c, long id) {
        cancelCard(c, id);
        String goal = take(c, id);
        if (goal == null) {
            ActivityLog.add(c, "proposal", "An approval had expired, nothing was done.");
            return;
        }
        if (!AgentService.submitAssistant(goal)) {
            ActivityLog.add(c, "error", "Approved, but Phone Control is off: " + goal);
            return;
        }
        ActivityLog.add(c, "action", "Approved by you, working on it: " + goal);
    }

    static void dismiss(Context c, long id) {
        cancelCard(c, id);
        take(c, id);
    }

    private static void cancelCard(Context c, long id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel((int) (id & 0x7fffffff));
    }
}
