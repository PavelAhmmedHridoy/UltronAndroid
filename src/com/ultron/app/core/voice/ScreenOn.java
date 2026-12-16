package com.ultron.app;

import android.content.Context;
import android.os.PowerManager;

/** Lights the screen for a few seconds when Ultron is called while the phone is asleep. It cannot unlock the phone. */
final class ScreenOn {
    private ScreenOn() {
    }

    @SuppressWarnings("deprecation")
    static void on(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null || pm.isInteractive()) return;
            PowerManager.WakeLock w = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "ultron:screen");
            w.acquire(8000L);
        } catch (RuntimeException e) {
            // this phone does not allow it
        }
    }
}
