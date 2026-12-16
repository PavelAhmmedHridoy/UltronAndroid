package com.ultron.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;
import java.util.Set;

abstract class AppInteractionP1 {
    static final Handler main = new Handler(Looper.getMainLooper());

    static Context ctx;
    static WindowManager wm;
    static LinearLayout panel;
    static WindowManager.LayoutParams plp;
    static TextView appLine;
    static TextView status;
    static Button a11yBtn;
    static EditText input;

    static TextView strip;          // touch-through progress line shown while a job runs
    static boolean tracking = false; // a job started from this panel is running
    static int startDone = 0;
    static long startedAt = 0;

    static int dp(Context c, float v) {
        return Ui.dp(c, v);
    }

    static void toast(String s) {
        if (ctx != null) Toast.makeText(ctx, s, Toast.LENGTH_LONG).show();
    }

    /** Closes the panel only. A job that is already running keeps going. */
    static void closePanel() {
        removePanel();
    }

    /** Why a job cannot start right now, or null if everything is in place. */
    static String problem() {
        if (Store.key(ctx).isEmpty()) {
            return "No API key. Connect your key in Settings first: Ultron needs it to decide what to tap.";
        }
        if (!UltronAccessibilityService.isReady()) {
            return "Accessibility is OFF. Turn on Ultron in Accessibility settings so it can tap, scroll and navigate.";
        }
        if (!AgentService.running) {
            return "Phone Control is OFF. Switch it on in Settings > Manage Apps.";
        }
        if (AgentService.busy) {
            return "Ultron is already running a task. Wait for it to finish or tap Stop task.";
        }
        return null;
    }

    /** Label of an app switched OFF in Browse Apps that the request names, or null. */
    static String excludedMention(String goal) {
        Set<String> blocked = Store.blockedApps(ctx);
        if (blocked.isEmpty()) return null;
        String g = " " + norm(goal) + " ";
        PackageManager pm = ctx.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                if (!blocked.contains(ri.activityInfo.packageName)) continue;
                String label = String.valueOf(ri.loadLabel(pm));
                String l = norm(label);
                if (l.length() >= 3 && g.contains(" " + l + " ")) return label;
            }
        } catch (RuntimeException e) {
            // cannot list apps: the accessibility service still refuses excluded apps on its own
        }
        return null;
    }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static String label(String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    static String clip(String s, int max) {
        String t = s.replace('\n', ' ');
        return t.length() > max ? t.substring(0, max) + "\u2026" : t;
    }

    static void show(String msg, int color) {
        if (status == null) return;
        status.setText(msg);
        status.setTextColor(color);
    }

    static int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    static void removePanel() {
        hideKeyboard();
        if (wm != null && panel != null) {
            try {
                wm.removeView(panel);
            } catch (RuntimeException e) {
                // already gone
            }
        }
        panel = null;
        plp = null;
        appLine = null;
        status = null;
        a11yBtn = null;
        input = null;
    }

    /** The panel only takes keyboard focus while the user is typing. */
    static void focusable(boolean f) {
        if (panel == null || plp == null || wm == null) return;
        if (f) plp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else plp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        try {
            wm.updateViewLayout(panel, plp);
        } catch (RuntimeException e) {
            // view removed
        }
    }

    static void hideKeyboard() {
        if (input == null || ctx == null) return;
        InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    // ---------- progress strip (touch-through, so it never blocks the app being operated) ----------

    static void showStrip(String text) {
        if (ctx == null) return;
        if (wm == null) wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (strip == null) {
            TextView t = new TextView(ctx);
            t.setTextColor(Theme.CYAN);
            t.setTextSize(12);
            t.setTypeface(Theme.medium());
            t.setSingleLine(true);
            t.setPadding(dp(ctx, 14), dp(ctx, 7), dp(ctx, 14), dp(ctx, 7));
            t.setBackground(Theme.rect(ctx, Theme.SURFACE, 20, Theme.VIOLET, 1));
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getMetrics(dm);
            t.setMaxWidth(dm.widthPixels - dp(ctx, 24));
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = dp(ctx, 36);
            try {
                wm.addView(t, lp);
                strip = t;
            } catch (RuntimeException e) {
                strip = null; // the Stop pill still shows progress
            }
        }
        setStrip(text);
    }

    static void setStrip(String text) {
        if (strip != null) strip.setText(text);
    }

    static void removeStrip() {
        if (wm != null && strip != null) {
            try {
                wm.removeView(strip);
            } catch (RuntimeException e) {
                // already gone
            }
        }
        strip = null;
    }
}
