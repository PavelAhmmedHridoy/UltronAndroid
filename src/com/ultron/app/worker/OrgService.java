package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps the company working with the screen off (foreground notification + wake lock). */
public class OrgService extends Service {
    private static final String CHANNEL = "ultron_company_v1";
    private static final int NOTE_ID = 7401;
    private static PowerManager.WakeLock wake;
    private static volatile boolean threadUp;

    static void start(Context c) {
        OrgStore.setPaused(c, false);
        OrgEngine.stop = false;
        kick(c);
    }

    static void pause(Context c) {
        OrgStore.setPaused(c, true);
        OrgEngine.stop = true;
    }

    /** Called when the app opens or the phone boots: carry on with an unfinished project. */
    static void ensure(Context c) {
        if (OrgStore.exists(c) && !OrgStore.finished(c) && !OrgStore.paused(c) && !OrgEngine.running) {
            OrgEngine.stop = false;
            kick(c);
        }
    }

    private static void kick(Context c) {
        try {
            Intent i = new Intent(c, OrgService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            WorkerLog.err(c, "start company", t);
        }
    }

    static synchronized void hold(Context c) {
        try {
            if (wake == null) {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                if (pm == null) return;
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:company");
                wake.setReferenceCounted(false);
            }
            wake.acquire(10 * 60000L);
        } catch (Throwable t) {
            WorkerLog.err(c, "company wake lock", t);
        }
    }

    private static synchronized void unhold() {
        try {
            if (wake != null && wake.isHeld()) wake.release();
        } catch (Throwable ignored) {
            // already released by the timeout
        }
    }

    static void note(Context c, String text) {
        if (!threadUp) return;
        try {
            OrgNode r = OrgStore.root(c);
            String p = r == null ? "" : r.leavesFinished() + "/" + r.estLeaves() + " sections  \u00B7  ";
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, build(c, p + text));
        } catch (Throwable ignored) {
            // the status line is cosmetic
        }
    }

    private static Notification build(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron company at work",
                NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(c, 2, new Intent(c, AgentChatActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle("Ultron Agent").setContentText(text)
            .setOngoing(true).setContentIntent(open);
        return b.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final Context c = getApplicationContext();
        try {
            startForeground(NOTE_ID, build(c, "Company starting..."));
        } catch (Throwable t) {
            WorkerLog.err(c, "company foreground", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!OrgStore.exists(c) || OrgStore.finished(c) || OrgStore.paused(c)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!threadUp) {
            threadUp = true;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        do {
                            OrgEngine.runProject(c);
                        } while (OrgStore.exists(c) && !OrgStore.finished(c) && !OrgStore.paused(c));
                    } finally {
                        threadUp = false;
                        unhold();
                        stopForeground(true);
                        stopSelf();
                    }
                }
            }, "ultron-company").start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        unhold();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
