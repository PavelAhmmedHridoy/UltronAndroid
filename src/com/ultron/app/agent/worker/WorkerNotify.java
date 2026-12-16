package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Child component: the alerts the worker sends you. Tapping one opens the Agent screen. */
final class WorkerNotify {
    static final String CHANNEL = "ultron_worker_alerts_v1";

    private WorkerNotify() {
    }

    static void post(Context c, int id, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron worker alerts",
                    NotificationManager.IMPORTANCE_DEFAULT));
            }
            PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, AgentChatActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat_ultron).setColor(Theme.CYAN)
                .setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true);
            nm.notify(id, b.build());
        } catch (Throwable t) {
            WorkerLog.err(c, "alert", t);
        }
    }
}
