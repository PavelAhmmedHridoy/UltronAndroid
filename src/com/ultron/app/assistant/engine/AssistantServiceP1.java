package com.ultron.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.service.notification.StatusBarNotification;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * The always-on part of Ultron. While the owner has "On duty" switched on, this foreground service keeps the
 * process alive (Android restarts it after a kill, BootReceiver after a reboot) and works through a queue of
 * jobs: routines whose alarm fired, notifications to triage, and results coming back from Phone Control.
 *
 * Battery: the service itself only waits. A short wake lock is held while a job is processed, never longer.
 * Honesty: if the screen is locked a Phone Control routine waits (it cannot work on a locked phone).
 */

abstract class AssistantServiceP1 extends Service {
    abstract Notification buildNote(String text);
    abstract void loop();
    abstract void releaseWake();

    static final String ACTION_PAUSE = "com.ultron.app.ASSISTANT_PAUSE";

    static volatile boolean running = false;

    static final int NOTE_ID = 7305;

    static final String CHANNEL = "ultron_assistant_v1";

    static final long BATCH_WAIT_MS = 15000;

    static final int BATCH_MAX = 12;

    static final int MAX_CALLS_PER_HOUR = 40;

    static final long RETRY_MS = 10L * 60 * 1000;

    static final int MAX_RETRIES = 6;

    /** One unit of work. */
    static final class Job {
        static final int ROUTINE = 1, NOTIFICATION = 2;
        int type;
        long id;
        int attempts;
        Triage.Item item;

        static Job routine(long id) {
            Job j = new Job();
            j.type = ROUTINE;
            j.id = id;
            return j;
        }

        static Job notification(Triage.Item it) {
            Job j = new Job();
            j.type = NOTIFICATION;
            j.item = it;
            return j;
        }
    }

    static final LinkedBlockingQueue<Job> QUEUE = new LinkedBlockingQueue<Job>();

    static final Set<Integer> SEEN = new LinkedHashSet<Integer>();

    Handler main = new Handler(Looper.getMainLooper());

    volatile boolean stop = false;

    Thread worker;

    PowerManager.WakeLock wake;

    long hourStart = 0;

    int callsThisHour = 0;

    // ---------- called from receivers and listeners ----------

    /** Restores the service when the owner has it switched on. Safe to call from anywhere, often. */
    static void ensure(Context c) {
        if (!BgPower.on(c)) return;
        if (!AssistantPrefs.on(c) || running) return;
        Intent i = new Intent(c, AssistantService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (RuntimeException e) {
            // the system refused a background start; the next visible screen or alarm retries
        }
    }

    static void post(Context c, Job j) {
        QUEUE.offer(j);
        ensure(c);
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (Exception e) {
            return pkg;
        }
    }

    /** Called by the notification listener for every posted notification. Cheap filters only. */
    static void onNotification(Context c, StatusBarNotification sbn) {
        if (sbn == null || !AssistantPrefs.on(c) || !AssistantPrefs.watch(c)) return;
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(c.getPackageName())) return;
        if (!AssistantPrefs.watched(c).contains(pkg) || !Store.appAllowed(c, pkg)) return;
        Notification n = sbn.getNotification();
        if (n == null || sbn.isOngoing()) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        String cat = n.category;
        if (Notification.CATEGORY_TRANSPORT.equals(cat) || Notification.CATEGORY_PROGRESS.equals(cat)
            || Notification.CATEGORY_SERVICE.equals(cat) || Notification.CATEGORY_SYSTEM.equals(cat)
            || Notification.CATEGORY_CALL.equals(cat)) return;
        CharSequence t = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence x = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TEXT);
        String title = t == null ? "" : t.toString().trim();
        String text = x == null ? "" : x.toString().trim();
        if (title.length() == 0 && text.length() == 0) return;
        if (title.length() > 80) title = title.substring(0, 80);
        if (text.length() > 300) text = text.substring(0, 300);
        if (Triage.looksSecret(title + " " + text)) return; // codes and passwords never leave the phone
        int h = (pkg + title + text).hashCode();
        synchronized (SEEN) {
            if (!SEEN.add(h)) return; // an update of something already judged
            while (SEEN.size() > 60) {
                SEEN.remove(SEEN.iterator().next());
            }
        }
        Triage.Item it = new Triage.Item();
        it.app = label(c, pkg);
        it.title = title;
        it.text = text;
        post(c, Job.notification(it));
    }

    // ---------- notifications ----------

    static int imm() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    static void notifyInfo(Context c, String title, String text, int id) {
        Triage.ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        PendingIntent open = PendingIntent.getActivity(c, 14, new Intent(c, AssistantActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | imm());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, Triage.CHANNEL_INFO) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true);
        try {
            nm.notify(id, b.build());
        } catch (Exception e) {
            // notifications blocked
        }
    }

    /** A job that Phone Control ran for the assistant has finished. */
    static void onJobResult(Context c, String goal, String result) {
        boolean bad = PageGuard.isFailure(result);
        ActivityLog.add(c, bad ? "error" : "done", goal + " \u2192 " + result);
        notifyInfo(c, bad ? "Ultron could not finish a job" : "Ultron finished a job", result, 21);
    }

    // ---------- lifecycle ----------

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        startForeground(NOTE_ID, buildNote("On duty. Waiting for work."));
        if (i != null && ACTION_PAUSE.equals(i.getAction())) {
            AssistantPrefs.setOn(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!AssistantPrefs.on(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (worker == null || !worker.isAlive()) {
            stop = false;
            running = true;
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    loop();
                }
            }, "ultron-assistant");
            worker.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stop = true;
        running = false;
        if (worker != null) worker.interrupt();
        releaseWake();
        main.removeCallbacksAndMessages(null);
        stopForeground(true);
        super.onDestroy();
    }
}
