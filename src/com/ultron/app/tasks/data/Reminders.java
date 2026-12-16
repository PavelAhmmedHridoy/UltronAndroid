package com.ultron.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

/** Alarm-style reminders: AlarmManager fires ReminderReceiver, which posts a loud notification. */
final class Reminders {
    static final String CHANNEL = "ultron_reminders_v1";
    static final String EXTRA_ID = "task_id";
    static final String ACTION = "com.ultron.app.REMINDER";
    private static final long[] BUZZ = {0, 400, 200, 400, 200, 600};

    private static int req(long id) {
        return (int) (id ^ (id >>> 32));
    }

    private static int immutable() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private static Uri sound() {
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        return u;
    }

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Ultron reminders",
            NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Task reminders and alarms");
        ch.enableVibration(true);
        ch.setVibrationPattern(BUZZ);
        AudioAttributes aa = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        ch.setSound(sound(), aa);
        nm.createNotificationChannel(ch);
    }

    private static Intent alarmIntent(Context c, long id) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction(ACTION);
        i.putExtra(EXTRA_ID, id);
        return i;
    }

    static void cancel(Context c, long id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = PendingIntent.getBroadcast(c, req(id), alarmIntent(c, id),
            PendingIntent.FLAG_NO_CREATE | immutable());
        if (p != null) {
            am.cancel(p);
            p.cancel();
        }
    }

    static void schedule(Context c, Task t) {
        if (!t.remind || t.done || t.due <= System.currentTimeMillis()) {
            cancel(c, t.id);
            return;
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        ensureChannel(c);
        PendingIntent p = PendingIntent.getBroadcast(c, req(t.id), alarmIntent(c, t.id),
            PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        try {
            // A real alarm-clock alarm: exact, works in Doze, needs no special permission.
            Intent show = new Intent(c, TasksActivity.class);
            PendingIntent sp = PendingIntent.getActivity(c, 0, show, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(t.due, sp), p);
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, t.due, p);
        }
    }

    static void rescheduleAll(Context c) {
        for (Task t : TaskStore.load(c)) schedule(c, t);
    }

    static void notify(Context c, Task t) {
        ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent open = new Intent(c, TasksActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, req(t.id), open,
            PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(t.title)
            .setContentText(t.notes.isEmpty() ? "Reminder from Ultron" : t.notes)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_HIGH);
            b.setSound(sound());
            b.setVibrate(BUZZ);
        }
        try {
            nm.notify(req(t.id), b.build());
        } catch (Exception e) {
            // notifications blocked
        }
    }
}
