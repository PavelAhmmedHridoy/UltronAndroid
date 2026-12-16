package com.ultron.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Dashboard profile card: glowing animated avatar, live greeting and clock, counting stats, edit dialog. */
final class ProfileCard {
    private ProfileCard() {
    }

    private static int mix(int a, int b, float f) {
        int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int g = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    static void attach(final Activity a, LinearLayout parent, int total, int today, int[] week, final Runnable changed) {
        final String n = Profile.name(a);
        final int acc = Theme.CYAN;
        int days = 0;
        for (int d : week) if (d > 0) days++;

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 16));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{mix(Theme.SURFACE, acc, 0.22f), Theme.SURFACE});
        bg.setCornerRadius(Ui.dp(a, 24));
        bg.setStroke(Ui.dp(a, 1), (acc & 0xFFFFFF) | 0x44000000);
        card.setBackground(bg);

        // ---- top row: avatar, greeting + name + live clock, edit ----
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ring(a, Profile.initial(a), acc), Ui.lp(Ui.dp(a, 76), Ui.dp(a, 76)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView greet = Ui.text(a, Mood.greeting(), 12.5f, Theme.MUTED);
        col.addView(greet);
        TextView name = Ui.title(a, n.isEmpty() ? "Welcome" : n, 22, Theme.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name, Ui.lp(-2, -2, 0, Ui.dp(a, 1), 0, 0));
        final TextView clock = Ui.text(a, "", 12, Theme.MUTED);
        col.addView(clock, Ui.lp(-2, -2, 0, Ui.dp(a, 3), 0, 0));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(Ui.dp(a, 16), 0, Ui.dp(a, 8), 0);
        top.addView(col, cp);

        TextView edit = new TextView(a);
        Ui.stylePill(edit, n.isEmpty() ? "Set name" : "Edit", acc, Theme.ACCENT_BG);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                edit(a, changed);
            }
        });
        top.addView(edit, Ui.lp(-2, -2));
        card.addView(top, Ui.lp(-1, -2));

        // live greeting + clock: runs only while the card is on screen
        final Handler h = new Handler(Looper.getMainLooper());
        final SimpleDateFormat fmt = new SimpleDateFormat("EEE, d MMM  \u00B7  HH:mm", Locale.getDefault());
        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                greet.setText(Mood.greeting());
                clock.setText(fmt.format(new Date()));
                h.postDelayed(this, 15000);
            }
        };
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                tick.run();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                h.removeCallbacks(tick);
            }
        });

        // ---- stats (numbers count up) ----
        if (n.isEmpty()) {
            TextView hint = Ui.text(a, "Tell Ultron who you are. Every agent will call you by this name.", 13, Theme.TEXT2);
            card.addView(hint, Ui.lp(-1, -2, 0, Ui.dp(a, 14), 0, 0));
        } else {
            LinearLayout stats = new LinearLayout(a);
            stats.setBackground(Theme.rect(a, 0x14FFFFFF, 16, 0, 0));
            stats.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
            addStat(a, stats, total, "Messages", acc, false);
            addStat(a, stats, today, "Today", acc, true);
            addStat(a, stats, days, "Active days", acc, true);
            card.addView(stats, Ui.lp(-1, -2, 0, Ui.dp(a, 16), 0, 0));
        }

        // ---- status ----
        TextView pill = new TextView(a);
        if (Store.key(a).isEmpty()) Ui.stylePill(pill, "\u25CF  Ultron not connected", Theme.RED, Theme.RED_BG);
        else if (Store.verified(a)) Ui.stylePill(pill, "\u25CF  Ultron online", Theme.GREEN, Theme.GREEN_BG);
        else Ui.stylePill(pill, "\u25CF  Key not tested", Theme.AMBER, Theme.AMBER_BG);
        card.addView(pill, Ui.lp(-2, -2, 0, Ui.dp(a, 14), 0, 0));

        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 12)));
    }

    private static void addStat(Context c, LinearLayout row, int value, String label, int acc, boolean divider) {
        if (divider) {
            View d = new View(c);
            d.setBackgroundColor(Theme.BORDER_SOFT);
            row.addView(d, Ui.lp(Ui.dp(c, 1), Ui.dp(c, 30)));
        }
        LinearLayout cell = new LinearLayout(c);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        final TextView num = Ui.text(c, "0", 20, acc);
        num.setTypeface(Theme.medium());
        cell.addView(num);
        cell.addView(Ui.text(c, label, 11, Theme.MUTED), Ui.lp(-2, -2, 0, Ui.dp(c, 2), 0, 0));
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        ValueAnimator va = ValueAnimator.ofInt(0, value);
        va.setDuration(800);
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                num.setText(String.valueOf((Integer) an.getAnimatedValue()));
            }
        });
        va.start();
    }

    private static void edit(final Activity a, final Runnable changed) {
        final EditText f = Ui.field(a, "Your name", false);
        f.setSingleLine(true);
        f.setText(Profile.name(a));
        f.setSelection(f.length());
        FrameLayout box = new FrameLayout(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(f, new FrameLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Your name")
            .setMessage("Ultron and all its agents will call you by it.")
            .setView(box)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    Profile.setName(a, f.getText().toString());
                    if (changed != null) changed.run();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    /** Avatar: pulsing glow, a comet ring that keeps turning, and the first letter of the name. */
    static final class Ring extends View {
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String letter;
        private final int acc;
        private float cx, cy, r;

        Ring(Context c, String letter, int acc) {
            super(c);
            this.letter = letter;
            this.acc = acc;
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeCap(Paint.Cap.ROUND);
            base.setStyle(Paint.Style.STROKE);
            fill.setColor(mix(0xFF101114, acc, 0.22f));
            txt.setColor(acc);
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            cx = w / 2f;
            cy = h / 2f;
            r = Math.min(w, h) / 2f;
            float sw = Math.max(2f, r * 0.07f);
            ring.setStrokeWidth(sw);
            base.setStrokeWidth(sw);
            base.setColor((acc & 0xFFFFFF) | 0x30000000);
            ring.setShader(new SweepGradient(cx, cy, new int[]{acc & 0xFFFFFF, acc}, null));
            glow.setShader(new RadialGradient(cx, cy, r, new int[]{(acc & 0xFFFFFF) | 0x80000000, acc & 0xFFFFFF},
                null, Shader.TileMode.CLAMP));
            txt.setTextSize(r * 0.78f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (r <= 0f) return;
            long t = SystemClock.uptimeMillis();
            float pulse = 0.5f + 0.5f * (float) Math.sin(t / 650.0);
            glow.setAlpha((int) (90 + 120 * pulse));
            canvas.drawCircle(cx, cy, r, glow);
            float rr = r * 0.84f;
            canvas.drawCircle(cx, cy, rr, base);
            canvas.save();
            canvas.rotate((t % 3500L) / 3500f * 360f, cx, cy);
            canvas.drawCircle(cx, cy, rr, ring);
            canvas.restore();
            canvas.drawCircle(cx, cy, r * 0.68f, fill);
            float y = cy - (txt.descent() + txt.ascent()) / 2f;
            canvas.drawText(letter, cx, y, txt);
            postInvalidateOnAnimation();
        }
    }
}
