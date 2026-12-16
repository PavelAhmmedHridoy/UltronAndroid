package com.ultron.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;

/**
 * Ultron's "hands and eyes". The user must switch it on in Android's Accessibility settings.
 * It can describe the current screen as text and perform ONE action at a time (open app, tap, type,
 * scroll, back, home). It does nothing on its own: every action is refused unless
 * {@link #actionsAllowed} has been set to true by Ultron's agent, and setting it to false at any time
 * (Stop button, revoked, disconnected) immediately blocks everything.
 */

abstract class UltronAccessibilityServiceP1 extends AccessibilityService {
    static volatile UltronAccessibilityService instance;

    /** Master kill switch. Starts false; only the agent sets it true while the user's task is running. */
    static volatile boolean actionsAllowed = false;

    static final int MAX_NODES = 200;

    static final int MAX_CHARS = 8000;

    ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<AccessibilityNodeInfo>();

    // ---------- Browse Apps: apps the user switched OFF ----------

    static final String EXCLUDED =
        "blocked: this app is switched OFF for Ultron by the user, so it must not be read or used. "
        + "Go home or open a different app.";

    static final String BLOCKED = "blocked: actions are not allowed right now";

    static boolean isReady() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = (UltronAccessibilityService) this;
        actionsAllowed = false;
        AdSkipper.disarm();
        // the system rebinds this service after the app process was killed or the phone rebooted:
        // bring Phone Control back if the user had left it ON
        if (BgPower.on(this)) AgentService.ensure(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        AdSkipper.onEvent(this, event);
        FloatingControls.onWindowEvent(this, event); // the screen itself is still read on demand
    }

    @Override
    public void onInterrupt() {
        actionsAllowed = false;
        AdSkipper.disarm();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        actionsAllowed = false;
        AdSkipper.disarm();
        instance = null;
        synchronized (nodes) {
            nodes.clear();
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        actionsAllowed = false;
        AdSkipper.disarm();
        instance = null;
        super.onDestroy();
    }

    /** Package of the window on screen right now, or null if it cannot be read. */
    String foregroundPackage() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        CharSequence p = root == null ? null : root.getPackageName();
        return p == null ? null : p.toString();
    }

    boolean excluded(String pkg) {
        return pkg != null && !Store.appAllowed(this, pkg);
    }

    /** True if the app on screen right now is switched OFF. */
    boolean screenExcluded() {
        return excluded(foregroundPackage());
    }

    /** True if the remembered element with this number belongs to an app that is switched OFF. */
    boolean nodeExcluded(int id) {
        AccessibilityNodeInfo n = nodeAt(id);
        CharSequence p = n == null ? null : n.getPackageName();
        return p != null && excluded(p.toString());
    }

    // ---------- eyes: describe the screen ----------

    /** Compact text description of what is on screen. Each useful element gets a number to act on. */
    String snapshot() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "(screen is not readable right now)";
        CharSequence rootPkg = root.getPackageName();
        if (rootPkg != null && excluded(rootPkg.toString())) {
            synchronized (nodes) {
                nodes.clear();
            }
            return "APP: " + rootPkg + "\n(switched OFF for Ultron by the user: this app is not read. "
                + "Go home or open a different app.)\n";
        }
        StringBuilder sb = new StringBuilder();
        synchronized (nodes) {
            nodes.clear();
            sb.append("APP: ").append(root.getPackageName()).append('\n');
            walk(root, 0, sb);
        }
        return sb.toString();
    }

    static String shortClass(CharSequence c) {
        if (c == null) return "View";
        String s = c.toString();
        int dot = s.lastIndexOf('.');
        return dot >= 0 ? s.substring(dot + 1) : s;
    }

    static String clip(CharSequence s, int max) {
        String t = s.toString().replace('\n', ' ');
        return t.length() > max ? t.substring(0, max) + "..." : t;
    }

    void walk(AccessibilityNodeInfo n, int depth, StringBuilder sb) {
        if (n == null || nodes.size() >= MAX_NODES || sb.length() >= MAX_CHARS) return;
        if (!n.isVisibleToUser()) return;
        CharSequence text = n.getText();
        CharSequence desc = n.getContentDescription();
        boolean useful = n.isClickable() || n.isEditable() || n.isScrollable() || n.isCheckable()
            || (text != null && text.length() > 0) || (desc != null && desc.length() > 0);
        if (useful) {
            int id = nodes.size();
            nodes.add(n);
            sb.append('[').append(id).append("] ").append(shortClass(n.getClassName()));
            if (n.isPassword()) {
                sb.append(" (password field, hidden)");
            } else {
                if (text != null && text.length() > 0) sb.append(" \"").append(clip(text, 80)).append('"');
                if (desc != null && desc.length() > 0) sb.append(" desc=\"").append(clip(desc, 60)).append('"');
            }
            if (n.isClickable()) sb.append(" clickable");
            if (n.isEditable()) sb.append(" editable");
            if (n.isScrollable()) sb.append(" scrollable");
            if (n.isCheckable()) sb.append(n.isChecked() ? " checked" : " unchecked");
            sb.append('\n');
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            walk(n.getChild(i), depth + 1, sb);
        }
    }

    // ---------- hands: one action at a time ----------

    AccessibilityNodeInfo nodeAt(int id) {
        synchronized (nodes) {
            return (id >= 0 && id < nodes.size()) ? nodes.get(id) : null;
        }
    }

    String click(int id) {
        if (screenExcluded() || nodeExcluded(id)) return EXCLUDED;
        if (!actionsAllowed) return BLOCKED;
        AccessibilityNodeInfo n = nodeAt(id);
        if (n == null) return "error: no element " + id + " (read the screen again)";
        AccessibilityNodeInfo c = n;
        while (c != null && !c.isClickable()) c = c.getParent();
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "ok: tapped " + id;
        if (Build.VERSION.SDK_INT >= 24) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (tapAt(r.centerX(), r.centerY())) return "ok: tapped " + id + " by position";
        }
        return "error: could not tap " + id;
    }

    boolean tapAt(int x, int y) {
        if (Build.VERSION.SDK_INT < 24) return false;
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
        return dispatchGesture(b.build(), null, null);
    }

    String type(int id, String text) {
        if (screenExcluded() || nodeExcluded(id)) return EXCLUDED;
        if (!actionsAllowed) return BLOCKED;
        AccessibilityNodeInfo n = nodeAt(id);
        if (n == null) return "error: no element " + id + " (read the screen again)";
        if (n.isPassword()) return "refused: Ultron never types into password fields";
        if (!n.isEditable()) return "error: element " + id + " is not a text field";
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            ? "ok: typed into " + id : "error: could not type into " + id;
    }

    String scroll(boolean forward) {
        if (screenExcluded()) return EXCLUDED;
        if (!actionsAllowed) return BLOCKED;
        AccessibilityNodeInfo target = null;
        synchronized (nodes) {
            for (AccessibilityNodeInfo n : nodes) {
                if (n.isScrollable()) {
                    target = n;
                    break;
                }
            }
        }
        if (target == null) return "error: nothing scrollable on screen";
        int a = forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        return target.performAction(a) ? "ok: scrolled" : "error: could not scroll (end of list?)";
    }

    String back() {
        if (screenExcluded()) return EXCLUDED;
        if (!actionsAllowed) return BLOCKED;
        return performGlobalAction(GLOBAL_ACTION_BACK) ? "ok: back" : "error: back failed";
    }

    String home() {
        if (!actionsAllowed) return BLOCKED;
        return performGlobalAction(GLOBAL_ACTION_HOME) ? "ok: home" : "error: home failed";
    }
}
