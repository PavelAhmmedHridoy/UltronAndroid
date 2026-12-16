package com.ultron.app;

import android.util.DisplayMetrics;
import android.view.View;

/**
 * A small movable Ultron icon that floats over other apps. Tap it to open a tiny control panel with a
 * "Hide icon" button. Start/stop it with {@link #start(Context)} / {@link #stop(Context)}.
 * It does nothing else: no screen capture, no accessibility, no automation.
 */

public class FloatingIconService extends FloatingIconServiceP1 {
    void togglePanel() {
        if (panel == null) return;
        panelOpen = !panelOpen;
        panel.setVisibility(panelOpen ? View.VISIBLE : View.GONE);
        // re-clamp after the window has been re-measured, so the panel never hangs off-screen
        root.post(new Runnable() {
            @Override
            public void run() {
                clampAndApply();
            }
        });
    }

    /** Keeps the whole floating view (icon + panel) inside the screen and applies the position. */
    void clampAndApply() {
        if (root == null || wm == null) return;
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        int w = root.getWidth();
        int h = root.getHeight();
        lp.x = Math.max(0, Math.min(lp.x, Math.max(0, dm.widthPixels - w)));
        lp.y = Math.max(0, Math.min(lp.y, Math.max(0, dm.heightPixels - h)));
        try {
            wm.updateViewLayout(root, lp);
        } catch (Exception e) {
            // view already removed
        }
    }

    void savePosition() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt("x", lp.x).putInt("y", lp.y).apply();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (root != null) root.post(new Runnable() {
            @Override
            public void run() {
                clampAndApply();
            }
        });
    }
}
