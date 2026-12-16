package com.ultron.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.IBinder;

/** Runs live tasks (every > 0): fetch real data, optionally ask the AI, update ONE notification per task. */

public class LiveService extends LiveServiceP1 {
    void post(Task t, String text) {
        Intent open = new Intent(this, TasksActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(this, nid(t.id), open, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        Intent stop = new Intent(this, LiveService.class).setAction(ACTION_STOP).putExtra(EXTRA_ID, t.id);
        PendingIntent stopPi = PendingIntent.getService(this, nid(t.id), stop, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        Notification.Builder b = builder().setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle(t.title).setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setSubText("every " + LiveTasks.every(t.every))
            .setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true)
            .setShowWhen(true).setWhen(System.currentTimeMillis())
            .addAction(0, "Stop", stopPi);
        notifyId(nid(t.id), b.build());
        shown.add(t.id);
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (wake != null && wake.isHeld()) wake.release();
        } catch (Throwable t) {
            // ignore
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
