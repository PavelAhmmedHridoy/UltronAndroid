package com.ultron.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;

abstract class FloatingControlsP1 {
    static final boolean RESHOW_AFTER_CLOSE = true;
    static final String PREFS = "ultron_float";

    static WindowManager wm;
    static FrameLayout bar;           // the whole floating view: just the orb, or the orb's ring when open
    static WindowManager.LayoutParams lp;
    static Context ctx;
    static boolean dismissed = false; // the user hid the orb
    static boolean working = false;   // a Phone Control task is running
    static boolean open = false;      // the ring of icons is showing
    static int cx, cy;                // centre of the orb on screen, in pixels
    static String lastPkg = "";

    static int dp(Context c, float v) {
        return Ui.dp(c, v);
    }

    static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    static String imePackage(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            ComponentName cn = flat == null ? null : ComponentName.unflattenFromString(flat);
            return cn == null ? "" : cn.getPackageName();
        } catch (RuntimeException ex) {
            return "";
        }
    }

    static void remove() {
        if (wm != null && bar != null) {
            try {
                wm.removeView(bar);
            } catch (Exception e) {
                // already gone
            }
        }
        bar = null;
        lp = null;
        open = false;
    }

    /** Keeps the whole floating view on screen and applies lp. */
    static void clampAndApply() {
        if (bar == null || wm == null || lp == null) return;
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        lp.x = Math.max(0, Math.min(lp.x, Math.max(0, dm.widthPixels - lp.width)));
        lp.y = Math.max(0, Math.min(lp.y, Math.max(0, dm.heightPixels - lp.height)));
        try {
            wm.updateViewLayout(bar, lp);
        } catch (Exception e) {
            // view removed
        }
    }

    static void savePosition() {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("orb_cx", cx).putInt("orb_cy", cy).apply();
    }

    /**
     * Touch handler for the orb, the ring and the centre button: dragging moves everything,
     * a short tap runs {@code tap}, a long press runs {@code hold} (either can be null).
     */
    static final class DragTap implements View.OnTouchListener {
        private final Runnable tap, hold;
        private final int slop;
        private final Handler h = new Handler(Looper.getMainLooper());
        private int sx, sy;
        private float tx, ty;
        private boolean moved, held;
        private final Runnable holdRun = new Runnable() {
            @Override
            public void run() {
                if (moved) return;
                held = true;
                if (hold != null) hold.run();
            }
        };

        DragTap(Context c, Runnable tap, Runnable hold) {
            this.tap = tap;
            this.hold = hold;
            this.slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (bar == null || lp == null) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = lp.x;
                    sy = lp.y;
                    tx = e.getRawX();
                    ty = e.getRawY();
                    moved = false;
                    held = false;
                    if (hold != null) h.postDelayed(holdRun, ViewConfiguration.getLongPressTimeout());
                    v.setAlpha(0.65f);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - tx;
                    float dy = e.getRawY() - ty;
                    if (!moved && Math.abs(dx) < slop && Math.abs(dy) < slop) return true;
                    if (!moved) h.removeCallbacks(holdRun);
                    moved = true;
                    lp.x = sx + Math.round(dx);
                    lp.y = sy + Math.round(dy);
                    clampAndApply();
                    if (lp != null) {
                        cx = lp.x + lp.width / 2;
                        cy = lp.y + lp.height / 2;
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    h.removeCallbacks(holdRun);
                    v.setAlpha(1f);
                    if (moved) savePosition();
                    else if (!held && tap != null) tap.run();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(holdRun);
                    v.setAlpha(1f);
                    return true;
                default:
                    return true;
            }
        }
    }
}
