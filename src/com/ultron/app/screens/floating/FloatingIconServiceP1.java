package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A small movable Ultron icon that floats over other apps. Tap it to open a tiny control panel with a
 * "Hide icon" button. Start/stop it with {@link #start(Context)} / {@link #stop(Context)}.
 * It does nothing else: no screen capture, no accessibility, no automation.
 */

abstract class FloatingIconServiceP1 extends Service {
    abstract void clampAndApply();
    abstract void savePosition();
    abstract void togglePanel();

    static final String ACTION_STOP = "com.ultron.app.FLOAT_STOP";

    static boolean running = false;

    static final int NOTE_ID = 7302;

    static final String CHANNEL = "ultron_float_v1";

    static final String PREFS = "ultron_float";

    WindowManager wm;

    LinearLayout root;

    WindowManager.LayoutParams lp;

    LinearLayout panel;

    boolean panelOpen = false;

    // ---------- public helpers (used by the UI) ----------

    /** True when this app may draw over other apps (always true before Android 6). */
    static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    /** Starts the icon. Call only after {@link #canDraw(Context)} is true, from a visible screen. */
    static void start(Context c) {
        Intent i = new Intent(c, FloatingIconService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (RuntimeException e) {
            // e.g. Android 12+ refuses a foreground-service start while the app is in the background
            Toast.makeText(c, "Couldn\u2019t start the floating icon", Toast.LENGTH_LONG).show();
        }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, FloatingIconService.class));
    }

    // ---------- lifecycle ----------

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        // A service started with startForegroundService() must call startForeground() quickly,
        // even if we are about to stop again, so do it first.
        startFg();
        if (i != null && ACTION_STOP.equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!canDraw(this)) {
            Toast.makeText(this, "Allow \u201cDisplay over other apps\u201d first", Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (root == null) {
            try {
                buildOverlay();
                running = true;
            } catch (RuntimeException e) {
                // e.g. BadTokenException if the permission was revoked in the meantime
                Toast.makeText(this, "Couldn\u2019t show the floating icon", Toast.LENGTH_LONG).show();
                root = null;
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    void startFg() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron floating icon",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
        int imm = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent stop = PendingIntent.getService(this, 3,
            new Intent(this, FloatingIconService.class).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT | imm);
        PendingIntent open = PendingIntent.getActivity(this, 4, new Intent(this, ManageAppsActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | imm);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron)
            .setColor(Theme.CYAN)
            .setContentTitle("Ultron floating icon is on")
            .setContentText("Tap Hide to remove it.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hide", stop);
        // No foreground-service type: the app targets API 33, where none is required. (If targetSdk is
        // ever raised to 34 or higher, declare a type in the manifest and pass it here.)
        startForeground(NOTE_ID, b.build());
    }

    @Override
    public void onDestroy() {
        running = false;
        if (wm != null && root != null) {
            try {
                wm.removeView(root);
            } catch (Exception e) {
                // already gone
            }
        }
        root = null;
        panel = null;
        stopForeground(true);
        super.onDestroy();
    }

    // ---------- overlay ----------

    int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    void buildOverlay() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // the icon
        OrbView orb = new OrbView(this);
        root.addView(orb, new LinearLayout.LayoutParams(dp(56), dp(56)));

        // the control panel (hidden until the icon is tapped)
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Theme.rect(this, Theme.SURFACE, 16, Theme.BORDER, 1));
        panel.setPadding(dp(14), dp(12), dp(14), dp(14));
        panel.addView(Ui.title(this, "Ultron", 15, Theme.TEXT));
        TextView sub = Ui.text(this, "Floating icon", 12, Theme.MUTED);
        panel.addView(sub, Ui.lp(-2, -2, 0, dp(2), 0, dp(10)));
        Button hide = Ui.button(this, "Hide icon", Ui.DANGER, 14);
        hide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopSelf();
            }
        });
        panel.addView(hide, Ui.lp(dp(160), dp(42)));
        panel.setVisibility(View.GONE);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
        pl.topMargin = dp(6);
        root.addView(panel, pl);

        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        lp.x = sp.getInt("x", dp(10));
        lp.y = sp.getInt("y", dp(240));

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        orb.setOnTouchListener(new View.OnTouchListener() {
            private int sx, sy;
            private float tx, ty;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (root == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = lp.x;
                        sy = lp.y;
                        tx = e.getRawX();
                        ty = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - tx;
                        float dy = e.getRawY() - ty;
                        if (!moved && Math.abs(dx) < slop && Math.abs(dy) < slop) return true;
                        moved = true;
                        lp.x = sx + Math.round(dx);
                        lp.y = sy + Math.round(dy);
                        clampAndApply();
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) savePosition();
                        else togglePanel();
                        return true;
                    default:
                        return true;
                }
            }
        });

        wm.addView(root, lp);
    }
}
