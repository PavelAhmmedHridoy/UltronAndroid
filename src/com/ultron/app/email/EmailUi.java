package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Shared widgets for every email screen, so Settings and Memory look and behave the same. */
final class EmailUi {
    private EmailUi() {
    }

    static View dot(Context c, int color) {
        View v = new View(c);
        v.setBackground(Theme.oval(color));
        return v;
    }

    /** Live status card: a coloured dot, what is happening, and one button that fixes the usual reason it is not working. */
    static LinearLayout banner(final Activity a, final Runnable after) {
        EmailStatus s = EmailStatus.now(a);
        LinearLayout card = Ui.card(a);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(dot(a, s.color), Ui.lp(Ui.dp(a, 12), Ui.dp(a, 12), 0, 0, Ui.dp(a, 10), 0));
        top.addView(Ui.title(a, s.headline, 15, Theme.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(top);
        card.addView(Ui.text(a, s.detail, 12.5f, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        if (s.state == EmailStatus.SLEEPING) {
            Button b = Ui.button(a, "Turn on Background power", Ui.PRIMARY, 13);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    BgPower.set(a, true);
                    if (after != null) after.run();
                }
            });
            card.addView(b, Ui.lp(-1, Ui.dp(a, 42), 0, Ui.dp(a, 12), 0, 0));
        } else if (s.state == EmailStatus.OFF) {
            Button b = Ui.button(a, "Turn on Auto-reply", Ui.PRIMARY, 13);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    EmailAutoOn.set(a, true);
                    if (!BgPower.on(a)) Ui.toast(a, "Saved. It runs while Background power is ON.");
                    if (after != null) after.run();
                }
            });
            card.addView(b, Ui.lp(-1, Ui.dp(a, 42), 0, Ui.dp(a, 12), 0, 0));
        }
        return card;
    }

    /** A small number tile: label, big value, one line under it. */
    static LinearLayout tile(Context c, String label, String value, String sub, int color) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setBackground(Theme.rect(c, Theme.SURFACE2, 14, 0, 0));
        t.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        t.addView(Ui.text(c, label, 11.5f, Theme.MUTED));
        t.addView(Ui.title(c, value, 24, color), Ui.lp(-2, -2, 0, Ui.dp(c, 2), 0, 0));
        t.addView(Ui.text(c, sub, 11, Theme.MUTED));
        return t;
    }

    /** Two tiles side by side. */
    static LinearLayout tileRow(Context c, View left, View right) {
        LinearLayout r = new LinearLayout(c);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -2, 1f);
        a.setMargins(0, 0, Ui.dp(c, 5), 0);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, -2, 1f);
        b.setMargins(Ui.dp(c, 5), 0, 0, 0);
        r.addView(left, a);
        r.addView(right, b);
        return r;
    }

    static TextView chip(Context c, String text, boolean selected) {
        TextView t = new TextView(c);
        if (selected) Ui.stylePill(t, text, Theme.CYAN, Theme.ACCENT_BG);
        else Ui.stylePill(t, text, Theme.MUTED, Theme.GRAY_BG);
        return t;
    }

    static int statusColor(String st) {
        if ("replied".equals(st)) return Theme.GREEN;
        if ("draft".equals(st)) return Theme.AMBER;
        if ("failed".equals(st)) return Theme.RED;
        if ("blocked".equals(st)) return Theme.VIOLET;
        if ("auto".equals(st)) return Theme.BLUE;
        return Theme.MUTED;
    }

    static String statusLabel(String st) {
        if ("replied".equals(st)) return "Replied";
        if ("draft".equals(st)) return "Draft";
        if ("failed".equals(st)) return "Failed";
        if ("blocked".equals(st)) return "Blocked";
        if ("auto".equals(st)) return "Automatic";
        return "Read only";
    }

    /** A horizontal bar made of coloured parts, sized by value. All zero = a grey bar. */
    static LinearLayout segments(Context c, int[] values, int[] colors) {
        LinearLayout bar = new LinearLayout(c);
        bar.setBackground(Theme.rect(c, Theme.SURFACE2, 6, 0, 0));
        int total = 0;
        for (int v : values) total += v;
        for (int i = 0; i < values.length; i++) {
            if (values[i] <= 0) continue;
            View p = new View(c);
            p.setBackgroundColor(colors[i]);
            bar.addView(p, new LinearLayout.LayoutParams(0, Ui.dp(c, 10), values[i]));
        }
        if (total == 0) bar.addView(new View(c), new LinearLayout.LayoutParams(0, Ui.dp(c, 10), 1f));
        return bar;
    }

    /** Names of the last `days` days, oldest first ("Mon 24 Nov"), matching EmailStats.perDay. */
    static String[] dayNames(int days) {
        String[] out = new String[days];
        SimpleDateFormat f = new SimpleDateFormat("EEE d MMM", Locale.getDefault());
        Calendar cal = Calendar.getInstance();
        for (int i = days - 1; i >= 0; i--) {
            out[i] = f.format(cal.getTime());
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return out;
    }

    static LinearLayout.LayoutParams gap(Context c, int top) {
        return Ui.lp(-1, -2, 0, Ui.dp(c, top), 0, 0);
    }
}
