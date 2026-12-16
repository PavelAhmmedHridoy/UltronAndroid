package com.ultron.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Child component: the alarm that wakes the worker, even in deep sleep. One alarm, always set to the next due time. */
final class WorkerSchedule {
    static final String ACTION = "com.ultron.app.WORKER_TICK";

    private WorkerSchedule() {
    }

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, WorkerBoot.class);
        i.setAction(ACTION);
        return PendingIntent.getBroadcast(c, 41, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void armAt(Context c, long at) {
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
            WorkerLog.err(c, "alarm", t);
        }
    }

    /** Earliest due job, but never later than 15 minutes from now (safety net if the app was killed). */
    static void armNext(Context c) {
        long now = System.currentTimeMillis();
        long next = now + (EmailSend.autoOn(c) ? 5 : 15) * 60000L;
        for (WorkerJob j : WorkerStore.all(c)) {
            if (j.on) next = Math.min(next, Math.max(j.nextDue(), now + 5000));
        }
        armAt(c, next);
    }

    static void cancel(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pi(c));
        } catch (Throwable t) {
            WorkerLog.err(c, "cancel alarm", t);
        }
    }
}
