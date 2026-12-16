package com.ultron.app;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

/**
 * Minimal notification listener. Android binds this service once the user grants
 * Notification Access to Ultron in system settings. It only logs the package name
 * of posted/removed notifications (no notification content is read or stored).
 */
public class UltronNotificationListener extends NotificationListenerService {
    private static final String TAG = "UltronNotifListener";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.i(TAG, "Listener connected");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.i(TAG, "Listener disconnected");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        Log.d(TAG, "Posted from " + sbn.getPackageName());
        AssistantService.onNotification(getApplicationContext(), sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        Log.d(TAG, "Removed from " + sbn.getPackageName());
    }
}
