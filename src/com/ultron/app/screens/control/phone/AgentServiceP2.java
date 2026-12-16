package com.ultron.app;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.widget.Toast;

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

abstract class AgentServiceP2 extends AgentServiceP1 {
    abstract Notification buildNote(String text);
    abstract void applyPill( boolean working, int n);
    abstract void buildPill();
    abstract void note(String text);

    /**
     * Brings the session back whenever the user's choice is ON but the service is not running (the process was
     * killed, the phone rebooted, or a permission was granted after the toggle was tapped). Never turns anything
     * on by itself: it only restores what the user switched on. Safe to call often, from any screen or service.
     */
    static void ensure(Context c) {
        if (!Store.phoneControl(c)) return;
        boolean overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
        if (running) {
            // the Stop pill cannot be shown without this permission, so pause the session (the choice stays ON)
            if (!overlay) c.stopService(new Intent(c, AgentService.class));
            return;
        }
        if (!UltronAccessibilityService.isReady() || !overlay) return; // resumes when the permission returns
        Intent svc = new Intent(c, AgentService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
            else c.startService(svc);
        } catch (RuntimeException e) {
            // the system refused a background start; the next ensure() from a visible screen will retry
        }
    }

    /** The user turned Phone Control off: forget the choice and stop. */
    void turnOff() {
        Store.setPhoneControl(this, false);
        stopSelf();
    }

    // ---------- lifecycle ----------

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        // always first: a service started with startForegroundService() must call startForeground() promptly
        startForeground(NOTE_ID, buildNote(noteText));
        String act = i == null ? null : i.getAction();
        if (ACTION_STOP.equals(act)) {
            turnOff();
            return START_NOT_STICKY;
        }
        if (ACTION_CANCEL.equals(act)) {
            if (running) {
                cancelTask();
                return START_STICKY;
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Store.phoneControl(this)) { // restarted by the system after the user had turned it off
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_STICKY;
        if (!UltronAccessibilityService.isReady()) {
            if (i != null) toast("Turn on Ultron in Accessibility first"); // i == null: system restart, it is still rebinding
            stopSelf(); // the choice stays ON; ensure() restarts it once Accessibility is back
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            toast("Allow \u201cDisplay over other apps\u201d first (needed for the Stop button)");
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            buildPill();
        } catch (RuntimeException e) {
            // never run without a visible Stop button
            toast("Couldn\u2019t show the Stop button, so Phone Control was not started");
            stopSelf();
            return START_NOT_STICKY;
        }
        sessionStop = false;
        taskStop = false;
        busy = false;
        step = 0;
        QUEUE.clear();
        UltronAccessibilityService.actionsAllowed = false; // nothing is allowed until a task is running
        running = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                session();
            }
        }, "ultron-phone-control");
        worker.start();
        FloatingControls.show(this);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        sessionStop = true;
        AdSkipper.disarm();
        taskStop = true;
        running = false;
        busy = false;
        UltronAccessibilityService.actionsAllowed = false;
        QUEUE.clear();
        if (worker != null) worker.interrupt();
        if (wm != null && pill != null) {
            try {
                wm.removeView(pill);
            } catch (Exception e) {
                // already gone
            }
        }
        pill = null;
        FloatingControls.hide();
        main.removeCallbacksAndMessages(null);
        stopForeground(true);
        super.onDestroy();
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    /** Stops the current task and drops anything still queued. Phone Control stays on. */
    void cancelTask() {
        AdSkipper.disarm();
        taskStop = true;
        QUEUE.clear();
        UltronAccessibilityService.actionsAllowed = false;
        if (worker != null) worker.interrupt();
    }

    // ---------- the session: wait for a command, do it, wait again ----------

    void session() {
        while (!sessionStop) {
            String goal;
            try {
                goal = QUEUE.take();
            } catch (InterruptedException e) {
                continue; // woken by a cancel while idle; loop re-checks sessionStop
            }
            if (sessionStop) break;
            jobFromAssistant = goal.startsWith(ASSIST_TAG);
            if (jobFromAssistant) {
                jobToChat = false;
                goal = goal.substring(ASSIST_TAG.length());
            } else {
                jobToChat = !goal.startsWith(QUIET_TAG);
                if (!jobToChat) goal = goal.substring(QUIET_TAG.length());
            }
            runTask(goal);
        }
    }

    boolean halted() {
        return taskStop || sessionStop;
    }

    void runTask(String goal) {
        taskStop = false;
        busy = true;
        step = 0;
        applyPill(true, 0);
        String result;
        UltronAccessibilityService.actionsAllowed = true;
        try {
            result = work(goal);
            lastResult = result;
            tasksDone++;
        } finally {
            UltronAccessibilityService.actionsAllowed = false;
            busy = false;
        }
        lastSummary = goal + " -> " + result;
        noteText = "Ready. Last: " + (result.length() > 90 ? result.substring(0, 90) + "..." : result);
        note(noteText);
        applyPill(false, 0);
        final String msg = result;
        if (jobFromAssistant) AssistantService.onJobResult(getApplicationContext(), goal, result);
        if (jobToChat && !sessionStop) postToChat(msg);
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!sessionStop) toast(msg);
            }
        });
    }

    /** The agent loop for ONE job now lives in AgentLoop (plan, retry, stuck recovery). */
    String work(String goal) {
        return new AgentLoop(this, new AgentLoop.Host() {
            @Override
            public boolean halted() {
                return AgentServiceP2.this.halted();
            }

            @Override
            public void note(String text) {
                AgentServiceP2.this.note(text);
            }

            @Override
            public void pill(int step) {
                applyPill(true, step);
            }

            @Override
            public String lastSummary() {
                return lastSummary;
            }
        }).run(goal);
    }
}
