package com.ultron.app;

import android.app.AlarmManager;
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

/**
 * Its OWN foreground service for Auto-reply, so it no longer depends on the Worker or on opening the app.
 * A loop checks the inbox every minute while the phone is awake; an exact alarm every 5 minutes wakes it in deep sleep
 * and restarts it if the system killed it. A boot / app-update receiver (WorkerBoot) restarts it too.
 */
public class EmailAutoService extends Service {
    static final String ACTION = "com.ultron.app.EMAIL_AUTO_TICK";
    private static final String CHANNEL = "ultron_email_auto_v1";
    private static final int NOTE_ID = 7810;
    private static final long LOOP_MS = 60000L;
    private static final long ALARM_MS = 5 * 60000L;
    private static final Object LOCK = new Object();
    private static Thread loop;

    static volatile boolean running;
    static volatile long beat;

    private PowerManager.WakeLock wake;

    static void start(Context c) {
        try {
            Intent i = new Intent(c, EmailAutoService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            WorkerLog.err(c, "start email auto", t);
        }
    }

    static void stop(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pi(c));
        } catch (Throwable t) {
            // ignore
        }
        try {
            c.stopService(new Intent(c, EmailAutoService.class));
        } catch (Throwable t) {
            // already stopped
        }
    }

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, WorkerBoot.class);
        i.setAction(ACTION);
        return PendingIntent.getBroadcast(c, 42, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void arm(Context c, long at) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long when = Math.max(at, System.currentTimeMillis() + 3000);
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi(c));
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi(c));
            } else {
                am.set(AlarmManager.RTC_WAKEUP, when, pi(c));
            }
        } catch (Throwable t) {
            WorkerLog.err(c, "email alarm", t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final Context c = getApplicationContext();
        try {
            startForeground(NOTE_ID, build(c, "Auto-reply is on. Starting..."));
        } catch (Throwable t) {
            WorkerLog.err(c, "email foreground", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!EmailSend.autoOn(c)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        arm(c, System.currentTimeMillis() + ALARM_MS);
        synchronized (EmailAutoService.class) {
            if (loop == null || !loop.isAlive()) {
                loop = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        work(c);
                    }
                }, "ultron-email-auto");
                loop.start();
            }
        }
        synchronized (LOCK) {
            LOCK.notifyAll(); // check right now (alarm or app start)
        }
        return START_STICKY;
    }

    private void work(Context c) {
        while (running && EmailSend.autoOn(c)) {
            acquire(c);
            try {
                beat = System.currentTimeMillis();
                EmailAuto.tick(c);
                update(c, "Auto-reply is on. Last check " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
            } catch (Throwable t) {
                WorkerLog.err(c, "email auto", t);
            } finally {
                release();
            }
            synchronized (LOCK) {
                try {
                    LOCK.wait(LOOP_MS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
        if (!EmailSend.autoOn(c)) stopSelf();
    }

    private void acquire(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            if (wake == null) wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:emailauto");
            wake.acquire(3 * 60000L);
        } catch (Throwable t) {
            // ignore
        }
    }

    private void release() {
        try {
            if (wake != null && wake.isHeld()) wake.release();
        } catch (Throwable ignored) {
            // timed out already
        }
    }

    private static void update(Context c, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, build(c, text));
        } catch (Throwable ignored) {
            // cosmetic
        }
    }

    private static Notification build(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron email auto-reply",
                NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(c, 2, new Intent(c, AgentChatActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle("Ultron email").setContentText(text)
            .setOngoing(true).setContentIntent(open);
        return b.build();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (EmailSend.autoOn(this)) arm(getApplicationContext(), System.currentTimeMillis() + 4000);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        running = false;
        release();
        synchronized (LOCK) {
            LOCK.notifyAll();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
