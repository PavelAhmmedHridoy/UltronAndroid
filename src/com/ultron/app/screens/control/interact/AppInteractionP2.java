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

abstract class AppInteractionP2 extends AppInteractionP1 {
    static void run() {
        if (input == null || ctx == null) return;
        String goal = input.getText().toString().trim();
        if (goal.isEmpty()) {
            show("Type what Ultron should do, for example: Open Chrome and search for the weather.", Theme.AMBER);
            return;
        }
        String p = problem();
        if (p != null) {
            refresh();
            return;
        }
        String hit = excludedMention(goal);
        if (hit != null) {
            show(hit + " is switched OFF in Browse Apps, so Ultron will not open or use it. "
                + "Switch it ON there, or ask for something else.", Theme.RED);
            return;
        }
        startDone = AgentService.tasksDone;
        if (!AgentService.submit(goal, false)) {
            show("Phone Control is OFF, so the task was not started.", Theme.RED);
            return;
        }
        hideKeyboard();
        input.setText("");
        removePanel();
        startedAt = System.currentTimeMillis();
        tracking = true;
        showStrip("Starting\u2026");
        main.postDelayed(poll, 400);
    }

    static final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!tracking || ctx == null) return;
            if (AgentService.tasksDone > startDone) {
                finish(AgentService.lastOk, AgentService.lastResult);
                return;
            }
            if (!AgentService.running) {
                finish(false, "Phone Control was turned off, so the task stopped.");
                return;
            }
            if (!UltronAccessibilityService.isReady()) {
                finish(false, "Accessibility was turned off, so the task stopped.");
                return;
            }
            if (!AgentService.busy && System.currentTimeMillis() - startedAt > 8000) {
                finish(false, "The task did not start. Try again.");
                return;
            }
            String note = AgentService.liveNote;
            setStrip(AgentService.busy
                ? "Working \u00B7 step " + AgentService.step + (note == null || note.isEmpty() ? "" : " \u00B7 " + clip(note, 60))
                : "Starting\u2026");
            main.postDelayed(this, 400);
        }
    };

    static void finish(boolean ok, String result) {
        tracking = false;
        removeStrip();
        if (ctx == null) return;
        String r = result == null || result.isEmpty() ? (ok ? "Done." : "The task did not finish.") : result;
        open();
        if (panel == null) return;
        if (ok) {
            show("\u2713 Done: " + clip(r, 400), Theme.GREEN);
        } else if (r.startsWith("Stopped")) {
            show("\u25A0 " + r + " Nothing more will be done.", Theme.AMBER);
        } else {
            show("\u26A0 " + clip(r.startsWith("Couldn\u2019t finish") ? r : "Task failed: " + r, 400), Theme.RED);
        }
    }

    static void open() {
        buildPanel();
        if (panel != null) refresh();
    }

    /** Re-checks everything and shows the result of the checks on the panel. */
    static void refresh() {
        if (panel == null || ctx == null) return;
        String pkg = FloatingControls.lastApp();
        int off = Store.blockedApps(ctx).size();
        String offLine = off == 0 ? "" : "  \u00B7  " + off + " app" + (off == 1 ? "" : "s") + " switched OFF are never touched";
        if (pkg == null || pkg.isEmpty()) {
            appLine.setText("Ultron starts from the home screen" + offLine);
        } else if (Store.appAllowed(ctx, pkg)) {
            appLine.setText("Last app: " + label(pkg) + offLine);
        } else {
            appLine.setText("Last app: " + label(pkg) + " is switched OFF, Ultron will not use it" + offLine);
        }
        String p = problem();
        boolean a11y = !UltronAccessibilityService.isReady();
        a11yBtn.setVisibility(a11y ? View.VISIBLE : View.GONE);
        if (p != null) show("\u26A0 " + p, Theme.RED);
        else show("Tell Ultron what to do in your apps, for example: Open YouTube and search for lo-fi music.", Theme.MUTED);
    }

    static void buildPanel() {
        final Context c = ctx;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);

        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(Theme.rect(c, Theme.SURFACE, 18, Theme.VIOLET, 1));
        p.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 14));

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.title(c, "Ultron \u00B7 App Interaction", 14.5f, Theme.TEXT), Ui.lp(-2, -2));
        appLine = Ui.text(c, "", 11.5f, Theme.MUTED);
        titles.addView(appLine, Ui.lp(-2, -2, 0, dp(c, 2), 0, 0));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        Button close = Ui.button(c, "\u2715", Ui.GHOST, 14);
        head.addView(close, Ui.lp(dp(c, 40), dp(c, 34), dp(c, 6), 0, 0, 0));
        p.addView(head, Ui.lp(-1, -2));

        status = Ui.text(c, "", 13.5f, Theme.MUTED);
        status.setLineSpacing(0f, 1.15f);
        status.setBackground(Theme.rect(c, Theme.SURFACE2, 12, Theme.BORDER_SOFT, 1));
        status.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        p.addView(status, Ui.lp(-1, -2, 0, dp(c, 10), 0, 0));

        a11yBtn = Ui.button(c, "Open Accessibility settings", Ui.PRIMARY, 13);
        a11yBtn.setVisibility(View.GONE);
        p.addView(a11yBtn, Ui.lp(-1, dp(c, 40), 0, dp(c, 8), 0, 0));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = Ui.field(c, "What should Ultron do\u2026", false);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        row.addView(input, new LinearLayout.LayoutParams(0, dp(c, 44), 1f));
        Button go = Ui.button(c, "Run", Ui.PRIMARY, 14);
        row.addView(go, Ui.lp(dp(c, 64), dp(c, 44), dp(c, 8), 0, 0, 0));
        p.addView(row, Ui.lp(-1, -2, 0, dp(c, 10), 0, 0));

        input.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    focusable(true); // only while typing, so the app underneath stays usable
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (input == null || ctx == null) return;
                            input.requestFocus();
                            InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                        }
                    }, 120);
                }
                return false;
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    run();
                    return true;
                }
                return false;
            }
        });
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                run();
            }
        });
        a11yBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    ctx.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    show("\u26A0 Could not open Accessibility settings. Open them from Android Settings.", Theme.RED);
                }
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closePanel();
            }
        });

        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(dm.widthPixels - dp(c, 20),
            WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(c, 12);
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        try {
            wm.addView(p, lp);
            panel = p;
            plp = lp;
        } catch (RuntimeException e) {
            panel = null;
            plp = null;
            appLine = null;
            status = null;
            a11yBtn = null;
            input = null;
            toast("Allow \"Display over other apps\" for Ultron to see the App Interaction panel");
        }
    }
}
