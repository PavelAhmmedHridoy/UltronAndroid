package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int PRIMARY = 0;
    static final int GHOST = 1;
    static final int DANGER = 2;

    static int dp(Context c, float v) {
        return Theme.dp(c, v);
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    static LinearLayout.LayoutParams lpw(int h, int marginStart) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, h, 1f);
        p.setMarginStart(marginStart);
        return p;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(Theme.medium());
        return t;
    }

    static TextView label(Context c, String s) {
        TextView t = text(c, s, 12.5f, Theme.MUTED);
        t.setTypeface(Theme.medium());
        t.setLetterSpacing(0.02f);
        return t;
    }

    static void stylePill(TextView t, String s, int fg, int bg) {
        Context c = t.getContext();
        t.setText(s);
        t.setTextColor(fg);
        t.setTextSize(11.5f);
        t.setTypeface(Theme.medium());
        t.setBackground(Theme.rect(c, bg, 20, 0, 0));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
    }

    static Button button(Context c, String text, int style, float sp) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextSize(sp);
        b.setTransformationMethod(null);
        b.setTypeface(Theme.medium());
        b.setStateListAnimator(null);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        if (style == PRIMARY) {
            b.setBackgroundResource(R.drawable.btn_primary);
            b.setTextColor(0xFFFFFFFF);
        } else if (style == GHOST) {
            b.setBackgroundResource(R.drawable.btn_ghost);
            b.setTextColor(Theme.TEXT2);
        } else {
            b.setBackgroundResource(R.drawable.btn_danger);
            b.setTextColor(Theme.RED);
        }
        return b;
    }

    static EditText field(Context c, String hint, boolean password) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(0xFF77746E);
        e.setTextColor(Theme.TEXT);
        e.setTextSize(15);
        e.setBackgroundResource(R.drawable.field_box);
        e.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            e.setSingleLine(true);
        }
        return e;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Theme.card(l.getContext()));
        l.setPadding(dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18));
        return l;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Theme.BORDER_SOFT);
        return v;
    }

    static LinearLayout toggleRow(Context c, String title, String sub, boolean on, ToggleView.OnChange ch) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(title(c, title, 15, Theme.TEXT2));
        col.addView(text(c, sub, 12, Theme.MUTED));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ToggleView t = new ToggleView(c);
        t.setChecked(on, false);
        t.setOnChange(ch);
        row.addView(t, lp(-2, -2));
        return row;
    }

    static void enter(View v) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 14));
        v.animate().alpha(1f).translationY(0f).setDuration(260)
            .setInterpolator(new DecelerateInterpolator()).start();
    }

    static void haptic(View v, boolean on) {
        if (on) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    static void toast(Activity a, String msg) {
        final ViewGroup root = (ViewGroup) a.findViewById(android.R.id.content);
        if (root == null) return;
        final TextView t = text(a, msg, 14, Theme.TEXT);
        t.setTypeface(Theme.medium());
        t.setBackgroundResource(R.drawable.toast_bg);
        t.setPadding(dp(a, 20), dp(a, 12), dp(a, 20), dp(a, 12));
        t.setElevation(dp(a, 10));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = dp(a, 100);
        root.addView(t, p);
        t.setAlpha(0f);
        t.setTranslationY(dp(a, 12));
        t.animate().alpha(1f).translationY(0f).setDuration(200).start();
        t.postDelayed(new Runnable() {
            @Override
            public void run() {
                t.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        root.removeView(t);
                    }
                }).start();
            }
        }, 1900);
    }
}
