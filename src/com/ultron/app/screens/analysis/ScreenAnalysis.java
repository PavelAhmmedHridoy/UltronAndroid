package com.ultron.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Screen Analysis (the "Analyze" button on the floating controls).
 *
 * Flow: tap Analyze -> checks (API key, accessibility, no App Interaction task running, current app not
 * switched OFF in Browse Apps) -> Android's own capture prompt -> ONE screenshot -> the Ultron panel shows
 * an analysis (explanation, answers, suggestions) and lets the user ask follow-ups about that screenshot.
 *
 * It is read-only and separate from App Interaction: it never taps, types or scrolls, never touches
 * {@link UltronAccessibilityService#actionsAllowed} and never talks to AgentService. Excluded apps are
 * checked before asking for capture and again right after the shot; if the app is excluded (or cannot be
 * identified) the screenshot is thrown away and nothing is sent anywhere.
 */

final class ScreenAnalysis extends ScreenAnalysisP2 {
    // ---------- the Ultron panel ----------

    static void buildPanel() {
        final Context c = ctx;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);

        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(Theme.rect(c, Theme.SURFACE, 18, Theme.GREEN, 1));
        p.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 14));

        // header
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.title(c, "Ultron \u00B7 Screen Analysis", 14.5f, Theme.TEXT), Ui.lp(-2, -2));
        appLine = Ui.text(c, "", 11.5f, Theme.MUTED);
        titles.addView(appLine, Ui.lp(-2, -2, 0, dp(c, 2), 0, 0));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        Button rescan = Ui.button(c, "Rescan", Ui.GHOST, 12);
        head.addView(rescan, Ui.lp(dp(c, 64), dp(c, 34)));
        Button close = Ui.button(c, "\u2715", Ui.GHOST, 14);
        head.addView(close, Ui.lp(dp(c, 40), dp(c, 34), dp(c, 6), 0, 0, 0));
        p.addView(head, Ui.lp(-1, -2));

        // quick buttons
        LinearLayout chips = new LinearLayout(c);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.addView(chip(c, "Explain", EXPLAIN, 0));
        chips.addView(chip(c, "Suggest", SUGGEST, dp(c, 6)));
        chips.addView(chip(c, "Answer", ANSWER, dp(c, 6)));
        p.addView(chips, Ui.lp(-1, -2, 0, dp(c, 10), 0, 0));

        // result
        ScrollView sv = new ScrollView(c);
        sv.setBackground(Theme.rect(c, Theme.SURFACE2, 12, Theme.BORDER_SOFT, 1));
        result = Ui.text(c, "", 14, Theme.TEXT);
        result.setLineSpacing(0f, 1.15f);
        result.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        sv.addView(result, new ScrollView.LayoutParams(-1, -2));
        p.addView(sv, Ui.lp(-1, dp(c, 240), 0, dp(c, 10), 0, 0));

        // follow-up question
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = Ui.field(c, "Ask about this screen\u2026", false);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        row.addView(input, new LinearLayout.LayoutParams(0, dp(c, 44), 1f));
        Button send = Ui.button(c, "Send", Ui.PRIMARY, 14);
        row.addView(send, Ui.lp(dp(c, 64), dp(c, 44), dp(c, 8), 0, 0, 0));
        p.addView(row, Ui.lp(-1, -2, 0, dp(c, 10), 0, 0));

        input.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    focusable(true); // only while typing, so the app underneath stays usable
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (input == null) return;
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
                    sendTyped();
                    return true;
                }
                return false;
            }
        });
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendTyped();
            }
        });
        rescan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (capturing || asking) return;
                focusable(false);
                hideKeyboard();
                begin(true);
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });

        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(dm.widthPixels - dp(c, 20),
            WindowManager.LayoutParams.WRAP_CONTENT,
            Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE,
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
            result = null;
            input = null;
            shot = null;
            screenText = "";
            capturing = false;
            FloatingControls.setVisible(true);
            toast("Allow \"Display over other apps\" for Ultron to see the Screen Analysis panel");
        }
    }

    static void onCaptured(final Bitmap bmp) {
        if (!capturing) { // the user closed everything meanwhile
            bmp.recycle();
            return;
        }
        final UltronAccessibilityService svc = UltronAccessibilityService.instance;
        if (svc == null) {
            bmp.recycle();
            fail("Accessibility turned off, so the app could not be checked. The screenshot was discarded.");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                // the app must still be the one we checked (the invisible prompt may need a moment to leave)
                String snap = null;
                String pkg = null;
                for (int i = 0; i < 5; i++) {
                    snap = svc.snapshot();
                    pkg = pkgOf(snap);
                    if (pkg != null && pkg.equals(prePkg)) break;
                    sleep(350);
                }
                final String fSnap = snap;
                final String fPkg = pkg;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!capturing) {
                            bmp.recycle();
                            return;
                        }
                        if (fPkg != null && blocked(fPkg)) {
                            bmp.recycle();
                            fail(label(fPkg) + " is switched OFF in Browse Apps. The screenshot was discarded.");
                            return;
                        }
                        if (fPkg == null || !fPkg.equals(prePkg)) {
                            bmp.recycle();
                            fail("The screen changed while capturing, so the screenshot was discarded. Try again.");
                            return;
                        }
                        capturing = false;
                        shot = bmp;
                        screenText = fSnap == null ? "" : fSnap;
                        shotPkg = fPkg;
                        history.clear();
                        if (panel == null) buildPanel();
                        if (panel == null) return; // overlay not allowed
                        appLine.setText(label(fPkg) + " \u00B7 captured just now");
                        hideUi(false);
                        ask(FIRST);
                    }
                });
            }
        }).start();
    }

    ScreenAnalysis() {
    }
}
