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

/** Foreground service that runs MarketCycle every few minutes while Market watch is ON. */
public class MarketService extends Service {
    private static final String CHANNEL = "ultron_market_v1";
    private static final int NOTE_ID = 7501;
    private static volatile boolean threadUp;
    private static volatile boolean stop;

    static void ensure(Context c) {
        if (MarketConfig.watchOn(c) && !threadUp) kick(c);
    }

    static void start(Context c) {
        MarketConfig.setWatch(c, true);
        stop = false;
        kick(c);
    }

    static void halt(Context c) {
        MarketConfig.setWatch(c, false);
        stop = true;
        try {
            c.stopService(new Intent(c, MarketService.class));
        } catch (Throwable ignored) {
            // already stopped
        }
    }

    private static void kick(Context c) {
        try {
            Intent i = new Intent(c, MarketService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            WorkerLog.err(c, "start market watch", t);
        }
    }

    private static Notification build(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron market watch",
                NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(c, 3, new Intent(c, MarketActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN).setContentTitle("Ultron market watch")
            .setContentText(text).setOngoing(true).setContentIntent(open);
        return b.build();
    }

    private static void note(Context c, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, build(c, text));
        } catch (Throwable ignored) {
            // the status line is cosmetic
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final Context c = getApplicationContext();
        try {
            startForeground(NOTE_ID, build(c, "Watching the market..."));
        } catch (Throwable t) {
            WorkerLog.err(c, "market foreground", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!MarketConfig.watchOn(c)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!threadUp) {
            threadUp = true;
            stop = false;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    loop(c);
                }
            }).start();
        }
        return START_STICKY;
    }

    private void loop(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm == null ? null : pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:market");
        try {
            while (!stop && MarketConfig.watchOn(c)) {
                try {
                    if (wl != null) wl.acquire(3 * 60000L);
                    note(c, MarketCycle.run(c, true));
                } catch (Throwable t) {
                    WorkerLog.err(c, "market cycle", t);
                } finally {
                    if (wl != null && wl.isHeld()) wl.release();
                }
                long until = System.currentTimeMillis() + MarketConfig.everyMin(c) * 60000L;
                while (!stop && MarketConfig.watchOn(c) && System.currentTimeMillis() < until) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        } finally {
            threadUp = false;
            stopForeground(true);
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        stop = true;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
