package com.ultron.app;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.PowerManager;

/** Keeps the CPU and Wi-Fi awake while the wake word listens with the screen off. Safe to call again and again. */
final class HubLocks {
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;

    void hold(Context c, boolean on) {
        if (!on) {
            release();
            return;
        }
        try {
            if (cpu == null) {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:wake");
                    cpu.setReferenceCounted(false);
                }
            }
            if (cpu != null && !cpu.isHeld()) cpu.acquire(10 * 60 * 60 * 1000L);
            if (wifi == null) {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ultron:wifi");
                    wifi.setReferenceCounted(false);
                }
            }
            if (wifi != null && !wifi.isHeld()) wifi.acquire();
        } catch (RuntimeException e) {
            // this phone refuses: listening still works while the screen is on
        }
    }

    void release() {
        try {
            if (cpu != null && cpu.isHeld()) cpu.release();
            if (wifi != null && wifi.isHeld()) wifi.release();
        } catch (RuntimeException e) {
            // already released
        }
    }
}
