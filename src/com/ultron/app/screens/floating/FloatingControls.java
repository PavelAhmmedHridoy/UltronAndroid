package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Floating Phone Control launcher. Normally it is ONE small draggable orb over other apps.
 * Tap the orb: a circle opens around it with the icons (Home, Interact, Analyze, Voice) on the ring and a
 * cross in the middle. Tap an icon to use it (the ring closes), or tap the middle cross to close the ring.
 * Long-press the orb to hide it (it comes back when you switch to another app, see RESHOW_AFTER_CLOSE).
 * Drag the orb, the ring or the cross to move it.
 *
 * It lives inside AgentService's foreground session: AgentService shows it on start and removes it when
 * Phone Control stops. Home is a placeholder; App Interaction is in AppInteraction.java, Screen Analysis in
 * ScreenAnalysis.java.
 */
final class FloatingControls extends FloatingControlsP1 {
    static final int HOME = 0, INTERACT = 1, ANALYZE = 2, VOICE = 3;

    private static final float ORB = 52, CENTER = 44, BTN = 52, RADIUS = 64; // dp

    /** Screen Analysis: hides the orb while one screenshot is taken, shows it again afterwards. */
    static void setVisible(boolean v) {
        if (bar != null) bar.setVisibility(v ? View.VISIBLE : View.INVISIBLE);
    }

    /** Screen Analysis: the last app (not Ultron, system UI or the keyboard) that came to the front. */
    static String lastApp() {
        return lastPkg;
    }

    private FloatingControls() {
    }

    /** Phone Control just started: show the orb. */
    static void show(Context c) {
        dismissed = false;
        display(c);
    }

    /** Phone Control stopped: remove everything for good. */
    static void hide() {
        ScreenAnalysis.dismiss();
        AppInteraction.dismiss();
        remove();
        dismissed = false;
        working = false;
        lastPkg = "";
        ctx = null;
    }

    /** A task starts or ends. */
    static void setWorking(boolean w) {
        working = w;
        if (bar == null || lp == null) return;
        bar.setAlpha(1f);
        try {
            wm.updateViewLayout(bar, lp);
        } catch (Exception e) {
            // view removed
        }
    }

    /** From the accessibility service: when another app comes to the front, bring the orb back if it was hidden. */
    static void onWindowEvent(Context c, AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence cs = e.getPackageName();
        if (cs == null) return;
        String pkg = cs.toString();
        // not an app switch: Ultron itself, the notification shade, the keyboard
        if (pkg.equals(c.getPackageName()) || pkg.startsWith("com.android.systemui") || pkg.equals(imePackage(c))) return;
        if (pkg.equals(lastPkg)) return;
        lastPkg = pkg;
        if (!AgentService.running || bar != null) return;
        if (dismissed && !RESHOW_AFTER_CLOSE) return;
        display(c);
    }

    private static void display(Context c) {
        if (bar != null || !canDraw(c)) return; // "Display over other apps" is asked for when Phone Control is switched on
        ctx = c.getApplicationContext();
        try {
            build();
        } catch (RuntimeException ex) {
            bar = null;
            lp = null;
        }
    }

    private static void build() {
        final Context c = ctx;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        open = false;

        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        cx = sp.getInt("orb_cx", dm.widthPixels - dp(c, 36));
        cy = sp.getInt("orb_cy", dm.heightPixels / 3);

        FrameLayout b = new FrameLayout(c);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(dp(c, ORB), dp(c, ORB),
            Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = cx - p.width / 2;
        p.y = cy - p.height / 2;

        bar = b;
        lp = p;
        fill();
        wm.addView(b, p);
        b.post(new Runnable() {
            @Override
            public void run() {
                clampAndApply(); // keep it fully on screen
            }
        });
    }

    // ---------- the two looks: closed (orb) and open (ring) ----------

    private static void fill() {
        final Context c = ctx;
        bar.removeAllViews();
        if (!open) {
            OrbView orb = new OrbView(c);
            orb.setContentDescription("Ultron controls");
            orb.setOnTouchListener(new DragTap(c, new Runnable() {
                @Override
                public void run() {
                    expand();
                }
            }, new Runnable() {
                @Override
                public void run() {
                    close();
                }
            }));
            bar.addView(orb, new FrameLayout.LayoutParams(dp(c, ORB), dp(c, ORB), Gravity.CENTER));
            return;
        }

        // the circle around the orb
        View ring = new View(c);
        GradientDrawable g = Theme.oval(0xEE1D1F24);
        g.setStroke(dp(c, 1), (Theme.CYAN & 0x00FFFFFF) | 0x99000000);
        ring.setBackground(g);
        ring.setOnTouchListener(new DragTap(c, null, null)); // drag the whole thing by its ring
        bar.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        ring.setAlpha(0f);
        ring.setScaleX(0.5f);
        ring.setScaleY(0.5f);
        ring.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();

        // the icons on the circle: top, right, bottom, left
        addAction(c, IconView.HOME, Theme.CYAN, "Home", HOME, 0);
        addAction(c, IconView.BOLT, Theme.VIOLET, "Interact", INTERACT, 1);
        addAction(c, IconView.EYE, Theme.GREEN, "Analyze", ANALYZE, 2);
        addAction(c, IconView.MIC, VoiceHub.running ? Theme.GREEN : Theme.MUTED,
            VoiceHub.running ? "Voice on" : "Voice", VOICE, 3);

        // the cross in the middle closes the ring
        FrameLayout mid = new FrameLayout(c);
        GradientDrawable mg = Theme.oval(Theme.SURFACE2);
        mg.setStroke(dp(c, 1), Theme.RED);
        mid.setBackground(mg);
        IconView x = new IconView(c);
        x.setType(IconView.CLOSE);
        x.setColor(Theme.RED);
        mid.addView(x, new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20), Gravity.CENTER));
        mid.setContentDescription("Close");
        mid.setOnTouchListener(new DragTap(c, new Runnable() {
            @Override
            public void run() {
                collapse();
            }
        }, null));
        bar.addView(mid, new FrameLayout.LayoutParams(dp(c, CENTER), dp(c, CENTER), Gravity.CENTER));
    }

    private static void addAction(Context c, int icon, int tint, String label, final int id, int slot) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        GradientDrawable bg = Theme.oval(Theme.SURFACE2);
        bg.setStroke(dp(c, 1), (tint & 0x00FFFFFF) | 0x88000000);
        col.setBackground(bg);
        IconView ic = new IconView(c);
        ic.setType(icon);
        ic.setColor(tint);
        col.addView(ic, Ui.lp(dp(c, 20), dp(c, 20)));
        TextView t = Ui.text(c, label, 8.5f, Theme.TEXT2);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        col.addView(t, Ui.lp(-2, -2, 0, dp(c, 1), 0, 0));
        col.setContentDescription(label);
        col.setOnTouchListener(new DragTap(c, new Runnable() {
            @Override
            public void run() {
                onButton(id);
            }
        }, null));

        double a = Math.toRadians(-90 + slot * 90);
        float tx = (float) (dp(c, RADIUS) * Math.cos(a));
        float ty = (float) (dp(c, RADIUS) * Math.sin(a));
        bar.addView(col, new FrameLayout.LayoutParams(dp(c, BTN), dp(c, BTN), Gravity.CENTER));
        // fly out from the middle to its place on the circle
        col.setAlpha(0f);
        col.setScaleX(0.4f);
        col.setScaleY(0.4f);
        col.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(tx).translationY(ty)
            .setDuration(220).setInterpolator(new OvershootInterpolator(1.1f)).start();
    }

    private static void expand() {
        if (bar == null || lp == null || open || ctx == null) return;
        Ui.haptic(bar, Store.haptics(ctx));
        open = true;
        int s = 2 * (dp(ctx, RADIUS) + dp(ctx, BTN) / 2) + dp(ctx, 8);
        lp.width = s;
        lp.height = s;
        lp.x = cx - s / 2;
        lp.y = cy - s / 2;
        fill();
        clampAndApply();
    }

    private static void collapse() {
        if (bar == null || lp == null || !open || ctx == null) return;
        open = false;
        lp.width = dp(ctx, ORB);
        lp.height = dp(ctx, ORB);
        lp.x = cx - lp.width / 2;
        lp.y = cy - lp.height / 2;
        fill();
        clampAndApply();
    }

    // ---------- what the icons do ----------

    private static void onButton(int id) {
        if (ctx == null) return;
        if (bar != null) Ui.haptic(bar, Store.haptics(ctx));
        collapse(); // the ring closes after every choice so it never covers the app
        switch (id) {
            case VOICE:
                if (VoiceHub.running) VoiceHub.stop(ctx);
                else VoiceHub.start(ctx);
                break;
            case HOME:
                placeholder("Home");
                break;
            case INTERACT:
                ScreenAnalysis.dismiss(); // one panel at a time
                AppInteraction.toggle(ctx);
                break;
            default:
                AppInteraction.closePanel(); // one panel at a time
                ScreenAnalysis.start(ctx);
                break;
        }
    }

    /** Hides the orb (long-press). Phone Control is NOT switched off. */
    private static void close() {
        dismissed = true;
        Context c = ctx;
        remove();
        if (c != null) Toast.makeText(c, "Ultron icon hidden. It returns when you switch apps.", Toast.LENGTH_SHORT).show();
    }

    private static void placeholder(String name) {
        Toast.makeText(ctx, name + ": placeholder, not built yet", Toast.LENGTH_SHORT).show();
    }
}
