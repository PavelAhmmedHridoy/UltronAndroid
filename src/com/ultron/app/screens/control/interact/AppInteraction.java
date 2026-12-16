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

/**
 * App Interaction (the "Interact" button on the floating controls).
 *
 * Flow: tap Interact -> a small panel asks what to do -> checks (API key, Accessibility, Phone Control,
 * no task already running, no app that is switched OFF in Browse Apps named in the request) -> the job goes to
 * {@link AgentService}, which opens apps and taps, types, scrolls and navigates through
 * {@link UltronAccessibilityService}. That service refuses every action in an app switched OFF in Browse Apps.
 *
 * While the job runs the panel is removed and only a small, touch-through status strip is shown, so nothing
 * blocks the app being operated. When it ends the panel comes back with a clear result: done, stopped or failed.
 *
 * It is separate from Screen Analysis: it never references {@link ScreenAnalysis}, takes no screenshots and
 * sends no screen image anywhere. FloatingControls makes sure only one of the two panels is open at a time.
 */
final class AppInteraction extends AppInteractionP2 {
    private AppInteraction() {
    }

    /** The Interact button. Tapping it while the panel is open closes the panel. */
    static void toggle(Context c) {
        ctx = c.getApplicationContext();
        if (panel != null) {
            closePanel();
            return;
        }
        if (tracking) {
            toast("Ultron is working on your task. Tap Stop task to cancel it.");
            return;
        }
        open();
    }

    /** Removes everything and stops following the job (the job itself is stopped by AgentService). */
    static void dismiss() {
        tracking = false;
        main.removeCallbacksAndMessages(null);
        removePanel();
        removeStrip();
        ctx = null;
    }
}
