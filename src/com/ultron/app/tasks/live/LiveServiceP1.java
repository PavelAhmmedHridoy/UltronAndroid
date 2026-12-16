package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/** Runs live tasks (every > 0): fetch real data, optionally ask the AI, update ONE notification per task. */

abstract class LiveServiceP1 extends Service {
    abstract void post(Task t, String text);

    static final String CHANNEL = "ultron_live_v1";

    static final String ACTION_STOP = "com.ultron.app.LIVE_STOP";

    static final String EXTRA_ID = "task_id";

    static final int FG_ID = 7731;

    static volatile boolean running = false;

    HashMap<Long, Long> lastRun = new HashMap<Long, Long>();

    HashSet<Long> shown = new HashSet<Long>();

    Thread loop;

    PowerManager.WakeLock wake;

    static boolean active(Task t) {
        return t.every > 0 && !t.done && (t.untilAt == 0 || System.currentTimeMillis() < t.untilAt);
    }

    static boolean anyActive(Context c) {
        for (Task t : TaskStore.load(c)) {
            if (active(t)) return true;
        }
        return false;
    }

    static void start(Context c) {
        try {
            Intent i = new Intent(c, LiveService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            // the system refused; the next visible screen retries
        }
    }

    /** Restarts the service if a live task is still active (after the app was killed). */
    static void ensure(Context c) {
        if (!running && anyActive(c)) start(c);
    }

    static int nid(long id) {
        return ((int) (id ^ (id >>> 32))) + 1;
    }

    static int immutable() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Ultron live tasks", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Repeating tasks such as price watchers");
        nm.createNotificationChannel(ch);
    }

    Notification.Builder builder() {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        ensureChannel();
        Notification.Builder fg = builder().setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("Ultron live tasks").setContentText("Running").setOngoing(true);
        startForeground(FG_ID, fg.build());
        if (i != null && ACTION_STOP.equals(i.getAction())) stopTask(i.getLongExtra(EXTRA_ID, 0L));
        if (!anyActive(this)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            running = true;
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:live");
                    wake.acquire();
                }
            } catch (Throwable t) {
                // run without it
            }
            loop = new Thread(new Runnable() {
                @Override
                public void run() {
                    work();
                }
            });
            loop.start();
        }
        return START_STICKY;
    }

    void stopTask(long id) {
        Task t = TaskStore.find(this, id);
        if (t != null) {
            t.done = true;
            TaskStore.update(this, t);
        }
        cancel(id);
    }

    void cancel(long id) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(nid(id));
        shown.remove(id);
    }

    static String get(String u) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
        try {
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Ultron");
            con.setRequestProperty("Accept", "application/json,text/plain,*/*");
            int code = con.getResponseCode();
            if (code >= 400) throw new Exception("HTTP " + code);
            InputStream in = con.getInputStream();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0 && sb.length() < 200000) sb.append(buf, 0, n);
            return sb.toString();
        } finally {
            con.disconnect();
        }
    }

    void work() {
        try {
            while (running) {
                long now = System.currentTimeMillis();
                HashSet<Long> activeIds = new HashSet<Long>();
                for (Task t : TaskStore.load(this)) {
                    if (t.every <= 0 || t.done) continue;
                    if (t.untilAt > 0 && now >= t.untilAt) {
                        finish(t);
                        continue;
                    }
                    activeIds.add(t.id);
                    if (t.due > now) continue;
                    Long last = lastRun.get(t.id);
                    if (last == null || now - last >= t.every * 1000L) {
                        lastRun.put(t.id, now);
                        runOnce(t);
                    }
                }
                ArrayList<Long> gone = new ArrayList<Long>(shown);
                for (Long id : gone) {
                    if (!activeIds.contains(id)) cancel(id);
                }
                if (activeIds.isEmpty()) break;
                Thread.sleep(300);
            }
        } catch (InterruptedException e) {
            // stopping
        }
        running = false;
        stopForeground(true);
        stopSelf();
    }

    void finish(Task t) {
        t.done = true;
        TaskStore.update(this, t);
        cancel(t.id);
        Notification.Builder b = builder().setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("Finished: " + t.title).setContentText("Live task ended after its time limit.")
            .setAutoCancel(true);
        notifyId(nid(t.id), b.build());
    }

    void notifyId(int id, Notification n) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, n);
        } catch (Throwable e) {
            // notifications blocked
        }
    }

    void runOnce(Task t) {
        String text;
        try {
            String data = "";
            if (!t.url.isEmpty()) {
                String body = get(t.url);
                String v = t.path.isEmpty() ? null : LiveTasks.extract(body, t.path);
                if (v != null) {
                    data = LiveTasks.pretty(v);
                } else {
                    data = WorkerWeb.strip(body);
                    if (data.length() > 2500) data = data.substring(0, 2500);
                }
            }
            if (t.ai) {
                String job = t.question.isEmpty() ? t.title : t.question;
                String prompt = job + (data.isEmpty() ? "" : "\n\nLive data:\n" + data);
                String sys = Persona.system(this) + "\n\nYou are running as a repeating live task. Reply in at most 3 short lines.";
                text = Api.generate(Store.key(this), Store.model(this), Api.single(prompt), sys, 0.4f);
            } else if (!t.format.isEmpty()) {
                text = t.format.replace("{v}", data);
            } else if (!data.isEmpty()) {
                text = data;
            } else {
                text = t.notes.isEmpty() ? t.title : t.notes;
            }
        } catch (Exception e) {
            text = "Couldn't update: " + e.getMessage();
        }
        post(t, text);
    }
}
