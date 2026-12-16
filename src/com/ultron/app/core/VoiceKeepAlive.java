package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.PowerManager;

/**
 * Keeps "Hey Ultron" alive while the phone sleeps. Three things die when the screen goes off:
 * the CPU (fixed by a partial wake lock), the Wi-Fi radio the speech recognizer needs (fixed by a
 * Wi-Fi lock), and the Voice Hub hold flag if an Ultron screen was open when the screen turned off
 * (fixed by the screen-off receiver, which hands the mic back to the hub).
 */
final class VoiceKeepAlive {
    private static final long LOCK_MS = 10 * 60 * 60 * 1000L;

    private final Context app;
    private final Runnable onScreenOff;
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;
    private BroadcastReceiver screenRx;

    VoiceKeepAlive(Context c, Runnable onScreenOff) {
        this.app = c.getApplicationContext();
        this.onScreenOff = onScreenOff;
    }

    /** Call on start and on every listen loop: takes the locks while the wake word is on, drops them when off. */
    void update(boolean wakeWordOn) {
        if (wakeWordOn) {
            takeCpu();
            takeWifi();
            watchScreen();
        } else {
            release();
        }
    }

    void release() {
        try {
            if (cpu != null && cpu.isHeld()) cpu.release();
        } catch (RuntimeException e) {
            // already released
        }
        try {
            if (wifi != null && wifi.isHeld()) wifi.release();
        } catch (RuntimeException e) {
            // already released
        }
        if (screenRx != null) {
            try {
                app.unregisterReceiver(screenRx);
            } catch (RuntimeException e) {
                // not registered
            }
            screenRx = null;
        }
    }

    private void takeCpu() {
        try {
            if (cpu == null) {
                PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
                if (pm == null) return;
                cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:wake");
                cpu.setReferenceCounted(false);
            }
            cpu.acquire(LOCK_MS); // re-acquiring refreshes the timeout
        } catch (RuntimeException e) {
            // not allowed on this phone
        }
    }

    @SuppressWarnings("deprecation")
    private void takeWifi() {
        try {
            if (wifi == null) {
                WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
                if (wm == null) return;
                wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ultron:wake");
                wifi.setReferenceCounted(false);
            }
            if (!wifi.isHeld()) wifi.acquire();
        } catch (RuntimeException e) {
            // no wifi on this phone
        }
    }

    private void watchScreen() {
        if (screenRx != null) return;
        screenRx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (onScreenOff != null) onScreenOff.run();
            }
        };
        try {
            app.registerReceiver(screenRx, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        } catch (RuntimeException e) {
            screenRx = null;
        }
    }
}
