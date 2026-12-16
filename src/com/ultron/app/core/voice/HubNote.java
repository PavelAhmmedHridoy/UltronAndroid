package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;

/** The notification of Voice Hub (it also shows on the lock screen: last thing heard, or the last problem). */
final class HubNote {
    private static final String CHANNEL = "ultron_voice_v1";

    private HubNote() {
    }

    static Notification build(Service s, String text, String stopAction) {
        NotificationManager nm = (NotificationManager) s.getSystemService(Service.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron voice", NotificationManager.IMPORTANCE_LOW));
        }
        Intent i = new Intent(s, VoiceHub.class).setAction(stopAction);
        PendingIntent pi = PendingIntent.getService(s, 1, i,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(s, CHANNEL) : new Notification.Builder(s);
        b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Ultron voice is on")
            .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(pi).setOngoing(true);
        return b.build();
    }
}
