package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Phone Control: a switch-on-and-wait session that lets Ultron's chat and voice AI operate the phone.
 *
 * While the session is ON this service sits idle (nothing is touched). When the chat or voice AI calls its
 * control_phone tool, the goal is queued here; the worker then repeats: read the screen (through
 * UltronAccessibilityService) -> ask the AI for ONE next action -> perform it, until the job is done, the
 * step limit is hit, the screen is stuck, or the user stops it. It then goes back to waiting for the next
 * command, until the user turns Phone Control off.
 *
 * Always-on safety: a Stop pill stays on screen (the session refuses to start without it). While a task
 * runs, tapping it stops the task; while idle, tapping it turns Phone Control off. The notification has
 * "Stop task" and "Turn off". Accessibility actions are only allowed while a task is actually running,
 * there is a step cap, and Ultron never types into password fields. Only the text description of the
 * screen is sent to the AI (no screenshots).
 */

public class AgentService extends AgentServiceP2 {
    String execute(UltronAccessibilityService svc, String act, JSONObject a) throws InterruptedException {
        if (halted()) return "stopped";
        if ("open_app".equals(act)) return svc.openApp(a.optString("app", ""));
        if ("click".equals(act)) return svc.click(a.optInt("id", -1));
        if ("type".equals(act)) return svc.type(a.optInt("id", -1), a.optString("text", ""));
        if ("scroll".equals(act)) return svc.scroll(!"up".equals(a.optString("dir", "down")));
        if ("back".equals(act)) return svc.back();
        if ("home".equals(act)) return svc.home();
        if ("wait".equals(act)) {
            Thread.sleep(1500);
            return "ok: waited";
        }
        return "error: unknown action \"" + act + "\"";
    }

    static void add(ArrayList<String> hist, String s) {
        hist.add(s);
        while (hist.size() > HISTORY) hist.remove(0);
    }

    static String join(ArrayList<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append("- ").append(s).append('\n');
        return sb.toString();
    }

    /** Pulls the first {...} object out of the AI's reply (it may add fences or stray text). */
    static JSONObject parse(String s) {
        if (s == null) return null;
        int a = s.indexOf('{');
        int b = s.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            return new JSONObject(s.substring(a, b + 1));
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- notification ----------

    Notification buildNote(String text) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron phone control",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
        int imm = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent off = PendingIntent.getService(this, 7,
            new Intent(this, AgentService.class).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT | imm);
        PendingIntent cancel = PendingIntent.getService(this, 8,
            new Intent(this, AgentService.class).setAction(ACTION_CANCEL), PendingIntent.FLAG_UPDATE_CURRENT | imm);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron)
            .setColor(Theme.CYAN)
            .setContentTitle("Ultron phone control is ON")
            .setContentText(text)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop task", cancel)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn off", off);
        return b.build();
    }

    void note(String text) {
        liveNote = text;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTE_ID, buildNote(text));
    }

    // ---------- always-visible Stop pill ----------

    int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    /** Idle: calm "tap to turn off" pill. Working: red "Stop task" pill with the step number. */
    void applyPill(final boolean working, final int n) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (pill == null || pillLp == null) return;
                FloatingControls.setWorking(working);
                if (working) {
                    pill.setText("\u25A0  Stop task  \u00B7  step " + n);
                    pill.setTextColor(0xFFFFFFFF);
                    pill.setBackground(Theme.rect(AgentService.this, 0xF0DC2626, 24, 0xFFFFFFFF, 1));
                    pillLp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; // only while working
                } else {
                    pill.setText("\u25CF  Ultron ready  \u00B7  tap to turn off");
                    pill.setTextColor(Theme.CYAN);
                    pill.setBackground(Theme.rect(AgentService.this, Theme.SURFACE, 24, Theme.CYAN, 1));
                    pillLp.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                }
                try {
                    wm.updateViewLayout(pill, pillLp);
                } catch (Exception e) {
                    // view removed
                }
            }
        });
    }

    void buildPill() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        pill = new TextView(this);
        pill.setText("\u25CF  Ultron ready  \u00B7  tap to turn off");
        pill.setTextColor(Theme.CYAN);
        pill.setTextSize(13);
        pill.setTypeface(Theme.medium());
        pill.setPadding(dp(16), dp(10), dp(16), dp(10));
        pill.setBackground(Theme.rect(this, Theme.SURFACE, 24, Theme.CYAN, 1));

        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        pillLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        pillLp.gravity = Gravity.TOP | Gravity.START;
        pillLp.x = Math.max(0, dm.widthPixels - dp(260));
        pillLp.y = dp(90);

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        pill.setOnTouchListener(new View.OnTouchListener() {
            private int sx, sy;
            private float tx, ty;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (pill == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = pillLp.x;
                        sy = pillLp.y;
                        tx = e.getRawX();
                        ty = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - tx;
                        float dy = e.getRawY() - ty;
                        if (!moved && Math.abs(dx) < slop && Math.abs(dy) < slop) return true;
                        moved = true;
                        DisplayMetrics m = new DisplayMetrics();
                        wm.getDefaultDisplay().getMetrics(m);
                        pillLp.x = Math.max(0, Math.min(sx + Math.round(dx), m.widthPixels - pill.getWidth()));
                        pillLp.y = Math.max(0, Math.min(sy + Math.round(dy), m.heightPixels - pill.getHeight()));
                        try {
                            wm.updateViewLayout(pill, pillLp);
                        } catch (Exception ex) {
                            // view removed
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            // working: first tap stops the task, a second tap (or a tap when idle) turns it off
                            if (busy && !taskStop) cancelTask();
                            else turnOff();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        wm.addView(pill, pillLp);
    }
}
