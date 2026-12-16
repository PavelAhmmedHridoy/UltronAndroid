package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarm time: ring right away, then (if the task has a question) answer it and update the notification. */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        final long id = i.getLongExtra(Reminders.EXTRA_ID, 0L);
        final Context app = c.getApplicationContext();
        Task t = TaskStore.find(app, id);
        if (t == null || t.done) return;
        boolean ask = !t.question.isEmpty() && !Store.key(app).isEmpty();
        TaskAI.ring(app, t, ask ? "Ultron is preparing your answer…" : null, false);
        if (!ask) return;
        final PendingResult pr = goAsync();
        final Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                TaskAI.fulfil(app, id, true);
            }
        });
        worker.start();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    worker.join(8000);
                } catch (InterruptedException e) {
                    // ignore
                }
                pr.finish();
            }
        }).start();
    }
}
