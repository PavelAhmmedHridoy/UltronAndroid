package com.ultron.app;

import android.graphics.Rect;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Taps YouTube's "Skip" button when it shows up, but only after the user asked for it ("... and skip the ads").
 * Such a request switches it on for 30 minutes. The Stop button, turning Phone Control off, or switching YouTube
 * OFF in Browse Apps switches it off again. It never touches any other app.
 */
final class AdSkipper {
    private static final long WINDOW_MS = 30L * 60 * 1000;
    private static final long GAP_MS = 600;
    private static final String YOUTUBE = "com.google.android.youtube";
    private static final String BUTTON_ID = YOUTUBE + ":id/skip_ad_button";
    private static final String AD = "(ads?|adverts?|advertisements?)";
    private static final Pattern ASKED = Pattern.compile(
        "(?is).*\\b(skip|bypass)\\b.{0,30}\\b" + AD + "\\b.*|.*\\b" + AD + "\\b.{0,40}\\b(skip|bypass)\\b.*");
    private static final Pattern LABEL = Pattern.compile("(?i)\\s*skip(\\s+ads?)?\\s*[>\u00BB\u203A]*\\s*");

    private static volatile long until;
    private static long last;

    private AdSkipper() {
    }

    /** Call with every request the user gives; arms the skipper when it asks to skip ads. */
    static void note(String goal) {
        if (goal != null && ASKED.matcher(goal).matches()) until = System.currentTimeMillis() + WINDOW_MS;
    }

    static void disarm() {
        until = 0;
    }

    static void onEvent(UltronAccessibilityServiceP1 s, AccessibilityEvent e) {
        long now = System.currentTimeMillis();
        if (e == null || now > until || now - last < GAP_MS) return;
        int t = e.getEventType();
        if (t != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && t != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence p = e.getPackageName();
        if (p == null || !YOUTUBE.contentEquals(p) || s.excluded(YOUTUBE)) return;
        last = now;
        try {
            AccessibilityNodeInfo root = s.getRootInActiveWindow();
            AccessibilityNodeInfo b = root == null ? null : find(root);
            if (b != null) tap(s, b);
        } catch (RuntimeException ignored) {
            // the screen changed while it was read: try again on the next event
        }
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> byId = root.findAccessibilityNodeInfosByViewId(BUTTON_ID);
        for (int i = 0; byId != null && i < byId.size(); i++) {
            if (byId.get(i).isVisibleToUser()) return byId.get(i);
        }
        List<AccessibilityNodeInfo> byText = root.findAccessibilityNodeInfosByText("skip");
        for (int i = 0; byText != null && i < byText.size(); i++) {
            AccessibilityNodeInfo n = byText.get(i);
            CharSequence tx = n.getText(), d = n.getContentDescription();
            if (n.isVisibleToUser() && ((tx != null && LABEL.matcher(tx).matches())
                || (d != null && LABEL.matcher(d).matches()))) return n;
        }
        return null;
    }

    private static void tap(UltronAccessibilityServiceP1 s, AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        while (c != null && !c.isClickable()) c = c.getParent();
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        if (Build.VERSION.SDK_INT >= 24) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            s.tapAt(r.centerX(), r.centerY());
        }
    }
}
