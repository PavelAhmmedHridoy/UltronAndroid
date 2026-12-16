package com.ultron.app;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

/**
 * The always-on part of Ultron. While the owner has "On duty" switched on, this foreground service keeps the
 * process alive (Android restarts it after a kill, BootReceiver after a reboot) and works through a queue of
 * jobs: routines whose alarm fired, notifications to triage, and results coming back from Phone Control.
 *
 * Battery: the service itself only waits. A short wake lock is held while a job is processed, never longer.
 * Honesty: if the screen is locked a Phone Control routine waits (it cannot work on a locked phone).
 */

public class AssistantService extends AssistantServiceP1 {
    // ---------- the worker ----------

    void loop() {
        ArrayList<Triage.Item> pending = new ArrayList<Triage.Item>();
        long firstAt = 0;
        while (!stop) {
            Job j;
            try {
                j = QUEUE.poll(pending.isEmpty() ? 30000 : 1000, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                continue;
            }
            long now = System.currentTimeMillis();
            if (j != null && j.type == Job.NOTIFICATION) {
                if (pending.isEmpty()) firstAt = now;
                pending.add(j.item);
            } else if (j != null) {
                acquireWake();
                try {
                    runRoutine(j);
                } catch (Throwable t) {
                    ActivityLog.add(this, "error", "A routine failed: " + t.getMessage());
                } finally {
                    releaseWake();
                }
            }
            // judge notifications in one batch: one AI call instead of one per notification
            if (!pending.isEmpty() && (pending.size() >= BATCH_MAX || now - firstAt >= BATCH_WAIT_MS)) {
                ArrayList<Triage.Item> batch = new ArrayList<Triage.Item>(pending);
                pending.clear();
                acquireWake();
                try {
                    if (allowCall()) Triage.process(this, batch);
                    else ActivityLog.add(this, "info", "Hourly AI limit reached, " + batch.size() + " notification(s) skipped.");
                } catch (Throwable t) {
                    ActivityLog.add(this, "error", "Triage failed: " + t.getMessage());
                } finally {
                    releaseWake();
                }
            }
        }
    }

    boolean allowCall() {
        long now = System.currentTimeMillis();
        if (now - hourStart > 3600000L) {
            hourStart = now;
            callsThisHour = 0;
        }
        return ++callsThisHour <= MAX_CALLS_PER_HOUR;
    }

    void runRoutine(final Job j) throws Exception {
        final Routines.Routine r = Routines.find(this, j.id);
        if (r == null || !r.on) return;
        if (Store.key(this).isEmpty() && !"phone".equals(r.kind)) {
            ActivityLog.add(this, "error", r.name + ": no API key set.");
            return;
        }
        if ("brief".equals(r.kind)) {
            String text = Briefing.build(this);
            ActivityLog.add(this, "brief", text);
            notifyInfo(this, "Your briefing", text, 20);
            if (AssistantPrefs.speakBriefing(this)) TaskAI.speak(this, text);
        } else if ("ask".equals(r.kind)) {
            String sys = Persona.system(this) + Memory.block(this)
                + "\n\nThis answer is delivered as a phone notification at a time the owner chose. Plain text, no "
                + "markdown, at most 120 words. Current time: " + TaskAI.now();
            String text = Api.generate(Store.key(this), Store.model(this), Api.single(r.prompt), sys, 0.6f)
                .replace("**", "").replace("##", "").trim();
            ActivityLog.add(this, "routine", r.name + ": " + text);
            notifyInfo(this, r.name, text, 22);
        } else if ("phone".equals(r.kind)) {
            if (!AgentService.running) {
                ActivityLog.add(this, "error", r.name + ": Phone Control is off, skipped.");
                notifyInfo(this, r.name, "Skipped: Phone Control is off.", 23);
                return;
            }
            if (!phoneReady()) {
                if (j.attempts >= MAX_RETRIES) {
                    ActivityLog.add(this, "error", r.name + ": the phone stayed locked, skipped.");
                    notifyInfo(this, r.name, "Skipped: the phone stayed locked.", 23);
                    return;
                }
                j.attempts++;
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        QUEUE.offer(j);
                    }
                }, RETRY_MS);
                ActivityLog.add(this, "info", r.name + ": phone locked, will try again in 10 minutes.");
                return;
            }
            ActivityLog.add(this, "action", "Routine \u201C" + r.name + "\u201D started.");
            AgentService.submitAssistant(r.prompt);
        }
    }

    /** Phone Control can only work on an awake, unlocked phone. */
    boolean phoneReady() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean awake = pm != null && (Build.VERSION.SDK_INT < 20 || pm.isInteractive());
        boolean locked = km != null && (Build.VERSION.SDK_INT >= 22 ? km.isKeyguardLocked()
            : km.inKeyguardRestrictedInputMode());
        return awake && !locked;
    }

    synchronized void acquireWake() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            if (wake == null) wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:assistant");
            if (!wake.isHeld()) wake.acquire(120000); // always times out by itself
        } catch (Exception e) {
            // best effort
        }
    }

    synchronized void releaseWake() {
        try {
            if (wake != null && wake.isHeld()) wake.release();
        } catch (Exception e) {
            // already released
        }
    }

    Notification buildNote(String text) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron on duty",
                    NotificationManager.IMPORTANCE_MIN));
            }
        }
        PendingIntent open = PendingIntent.getActivity(this, 12, new Intent(this, AssistantActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | imm());
        PendingIntent pause = PendingIntent.getService(this, 13,
            new Intent(this, AssistantService.class).setAction(ACTION_PAUSE), PendingIntent.FLAG_UPDATE_CURRENT | imm());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
            .setContentTitle("Ultron is on duty")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Go off duty", pause);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MIN);
        return b.build();
    }
}
