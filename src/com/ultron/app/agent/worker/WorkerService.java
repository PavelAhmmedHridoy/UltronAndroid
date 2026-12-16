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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The 24/7 worker. A foreground service keeps the app alive; an alarm wakes it for each due job.
 * The CPU is held awake only while a job runs (wake lock with a timeout), never permanently.
 */
public class WorkerService extends Service {
    private static final String CHANNEL = "ultron_worker_v1";
    private static final int NOTE_ID = 7001;
    private static final String EXTRA_JOB = "job";

    static volatile boolean running;
    static volatile String working = "";
    private static volatile long pending;

    private final AtomicBoolean busy = new AtomicBoolean(false);
    private PowerManager.WakeLock wake;

    /** Starts or pokes the worker. jobId 0 runs what is due, otherwise runs that one job now. */
    static void kick(Context c, long jobId) {
        try {
            Intent i = new Intent(c, WorkerService.class);
            i.putExtra(EXTRA_JOB, jobId);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            WorkerLog.err(c, "start worker", t);
        }
    }

    static void ensure(Context c) {
        EmailAutoOn.ensure(c); // keeps Auto-reply alive whenever the app opens
        if (!BgPower.on(c)) return;
        if (WorkerStore.enabled(c) && !running) kick(c, 0);
    }

    static void turnOff(Context c) {
        WorkerStore.setEnabled(c, false);
        WorkerSchedule.cancel(c);
        try {
            c.stopService(new Intent(c, WorkerService.class));
        } catch (Throwable t) {
            WorkerLog.err(c, "stop worker", t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final Context c = getApplicationContext();
        try {
            startForeground(NOTE_ID, build(c, "Worker starting..."));
        } catch (Throwable t) {
            WorkerLog.err(c, "foreground", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!WorkerStore.enabled(c)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        final long only = intent == null ? 0 : intent.getLongExtra(EXTRA_JOB, 0);
        if (busy.compareAndSet(false, true)) {
            Thread th = new Thread(new Runnable() {
                @Override
                public void run() {
                    cycle(c, only);
                }
            }, "ultron-worker");
            th.start();
        } else if (only != 0) {
            pending = only; // run it as soon as the current round ends
        }
        return START_STICKY;
    }

    private void cycle(Context c, long first) {
        long only = first;
        acquire(c);
        try {
            do {
                WorkerRunner.runDue(c, only);
                only = pending;
                pending = 0;
            } while (only != 0 && WorkerStore.enabled(c));
        } catch (Throwable t) {
            WorkerLog.err(c, "worker round", t);
        } finally {
            working = "";
            busy.set(false);
            release();
            if (WorkerStore.enabled(c)) {
                WorkerSchedule.armNext(c);
                update(c, idleText(c));
            }
        }
    }

    private void acquire(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            if (wake == null) wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:worker");
            wake.acquire(5 * 60000L);
        } catch (Throwable t) {
            WorkerLog.err(c, "wake lock", t);
        }
    }

    private void release() {
        try {
            if (wake != null && wake.isHeld()) wake.release();
        } catch (Throwable ignored) {
            // already released by the timeout
        }
    }

    private static String idleText(Context c) {
        long now = System.currentTimeMillis();
        long next = Long.MAX_VALUE;
        int n = 0;
        for (WorkerJob j : WorkerStore.all(c)) {
            if (!j.on) continue;
            n++;
            next = Math.min(next, j.nextDue());
        }
        if (n == 0) return "On duty. No active jobs.";
        String when = next <= now ? "soon" : new SimpleDateFormat("HH:mm", Locale.US).format(new Date(next));
        return "On duty. " + n + " job" + (n == 1 ? "" : "s") + ", next check " + when;
    }

    static void update(Context c, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, build(c, text));
        } catch (Throwable ignored) {
            // the status line is cosmetic
        }
    }

    private static Notification build(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron worker (on duty)",
                NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, AgentChatActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle("Ultron worker").setContentText(text)
            .setOngoing(true).setContentIntent(open);
        return b.build();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (WorkerStore.enabled(this)) WorkerSchedule.armAt(getApplicationContext(), System.currentTimeMillis() + 4000);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        running = false;
        release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
