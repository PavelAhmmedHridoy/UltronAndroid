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

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** Runs CodeAgent in the background (foreground notification + wake lock) so it keeps working with the screen off. */
public class CodeAgentService extends Service {
    private static final String CHANNEL = "ultron_codeagent_v1";
    private static final int NOTE_ID = 7311;
    private static final String ACT_STOP = "com.ultron.app.CODEAGENT_STOP";
    private static final int MAX_LOG = 400;

    static volatile boolean running = false;
    static volatile boolean stopFlag = false;
    static volatile String status = "Idle";
    private static final ArrayList<String> LOG = new ArrayList<String>();

    private Thread worker;
    private PowerManager.WakeLock wl;

    /** goal null or empty = resume the saved job. */
    static void start(Context c, String goal) {
        stopFlag = false;
        running = true;
        status = "Starting...";
        Intent i = new Intent(c, CodeAgentService.class);
        if (goal != null && !goal.trim().isEmpty()) i.putExtra("goal", goal.trim());
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void stop() {
        stopFlag = true;
        status = "Stopping...";
    }

    static synchronized String logText(int lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, LOG.size() - lines); i < LOG.size(); i++) sb.append(LOG.get(i)).append('\n');
        return sb.toString();
    }

    private static synchronized void add(Context c, String line) {
        LOG.add(line);
        while (LOG.size() > MAX_LOG) LOG.remove(0);
        try {
            File f = new File(CodeAgent.base(c), "agent.log");
            if (f.length() > 2000000) f.delete();
            String stamp = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
            FileOutputStream o = new FileOutputStream(f, true);
            try {
                o.write((stamp + "  " + line + "\n").getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (Exception e) {
            // the log file is a bonus, never fatal
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACT_STOP.equals(intent.getAction())) {
            stop();
            if (worker == null || !worker.isAlive()) {
                running = false;
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        try {
            startForeground(NOTE_ID, note("Starting...", true));
        } catch (Exception e) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null && worker.isAlive()) return START_STICKY;

        final String goal = intent == null ? null : intent.getStringExtra("goal");
        if (goal == null) {
            JSONObject st = CodeAgent.readState(this);
            boolean ok = st != null && st.optString("goal", "").length() > 0
                && (intent != null || "running".equals(st.optString("state", "")));
            if (!ok) {
                running = false;
                status = "Nothing to resume";
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        stopFlag = false;
        running = true;
        final Context app = getApplicationContext();
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:codeagent");
            wl.acquire();
        }
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                String result;
                try {
                    result = new CodeAgent(app, new CodeAgent.Host() {
                        @Override
                        public boolean halted() {
                            return stopFlag;
                        }

                        @Override
                        public void log(String line) {
                            add(app, line);
                        }

                        @Override
                        public void status(String text) {
                            status = text;
                            notifyNow(text, true);
                        }
                    }).run(goal);
                } catch (Throwable t) {
                    result = "Error: " + t;
                }
                add(app, "== " + result);
                status = result;
                running = false;
                finishUp(result);
            }
        });
        worker.start();
        return START_STICKY;
    }

    private void finishUp(String result) {
        try {
            if (wl != null && wl.isHeld()) wl.release();
        } catch (Exception e) {
            // already released
        }
        try {
            stopForeground(false);
        } catch (Exception e) {
            // ignore
        }
        notifyNow(result, false);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (worker != null && worker.isAlive()) stopFlag = true;
        try {
            if (wl != null && wl.isHeld()) wl.release();
        } catch (Exception e) {
            // ignore
        }
        super.onDestroy();
    }

    private void notifyNow(String text, boolean ongoing) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, note(text, ongoing));
        } catch (Exception e) {
            // ignore
        }
    }

    private Notification note(String text, boolean ongoing) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron Agent",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
        int imm = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, CodeAgentActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | imm);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron);
        b.setContentTitle("Ultron Agent");
        b.setContentText(text);
        b.setContentIntent(open);
        b.setOngoing(ongoing);
        b.setOnlyAlertOnce(true);
        if (ongoing) {
            PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, CodeAgentService.class).setAction(ACT_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | imm);
            b.addAction(0, "Stop", stop);
        }
        return b.build();
    }
}
