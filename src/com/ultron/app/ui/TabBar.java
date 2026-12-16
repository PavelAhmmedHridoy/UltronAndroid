package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bottom navigation: Home, Chat, Dashboard, Settings. Add to any activity whose root is a vertical LinearLayout. */
final class TabBar {
    static final int HOME = 0, CHAT = 1, DASH = 2, SETTINGS = 3;

    private static final String[] LABELS = {"Home", "Chat", "Dashboard", "Settings"};
    private static final int[] ICONS = {IconView.HOME, IconView.CHAT, IconView.DASH, IconView.SETTINGS};

    private static Class<?> target(int tab) {
        switch (tab) {
            case CHAT:
                return ChatActivity.class;
            case DASH:
                return DashboardActivity.class;
            case SETTINGS:
                return SettingsActivity.class;
            default:
                return HomeActivity.class;
        }
    }

    static void go(Activity cur, int from, int to) {
        if (from == to) return;
        Intent i = new Intent(cur, target(to));
        if (to == HOME) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        cur.startActivity(i);
        if (from != HOME && to != HOME) cur.finish();
        cur.overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    static void attach(final Activity a, final int selected) {
        ViewGroup content = (ViewGroup) a.findViewById(android.R.id.content);
        final LinearLayout root = (LinearLayout) content.getChildAt(0);

        final LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        View line = new View(a);
        line.setBackgroundColor(Theme.BORDER_SOFT);
        wrap.addView(line, Ui.lp(-1, Ui.dp(a, 1)));

        LinearLayout bar = new LinearLayout(a);
        bar.setBackgroundColor(Theme.BG_BAR);
        bar.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 10));
        wrap.addView(bar, Ui.lp(-1, -2));

        for (int i = 0; i < 4; i++) {
            final int tab = i;
            boolean on = i == selected;
            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setClickable(true);

            LinearLayout pill = new LinearLayout(a);
            pill.setGravity(Gravity.CENTER);
            if (on) pill.setBackground(Theme.rect(a, Theme.ACCENT_BG, 16, 0, 0));
            IconView ic = new IconView(a);
            ic.setType(ICONS[i]);
            ic.setColor(on ? Theme.CYAN : Theme.MUTED);
            pill.addView(ic, Ui.lp(Ui.dp(a, 22), Ui.dp(a, 22)));
            item.addView(pill, Ui.lp(Ui.dp(a, 60), Ui.dp(a, 32)));

            TextView label = Ui.text(a, Lang.t(a, LABELS[i]), 11f, on ? Theme.TEXT : Theme.MUTED);
            label.setTypeface(on ? Theme.medium() : android.graphics.Typeface.DEFAULT);
            item.addView(label, Ui.lp(-2, -2, 0, Ui.dp(a, 3), 0, 0));

            item.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    int act = e.getActionMasked();
                    if (act == MotionEvent.ACTION_DOWN) {
                        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                    } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                    }
                    return false;
                }
            });
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.haptic(v, Store.haptics(a));
                    go(a, selected, tab);
                }
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        root.addView(wrap, Ui.lp(-1, -2));

        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                Rect r = new Rect();
                root.getWindowVisibleDisplayFrame(r);
                int full = root.getRootView().getHeight();
                boolean keyboard = full > 0 && (full - r.bottom) > full * 0.15f;
                int vis = keyboard ? View.GONE : View.VISIBLE;
                if (wrap.getVisibility() != vis) wrap.setVisibility(vis);
            }
        });
    }
}
