package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Dashboard card: the temperature read from the phone's own weather. */
final class PhoneWeatherCard {
    private PhoneWeatherCard() {
    }

    static void attach(Activity a, LinearLayout parent) {
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 12)));
        fill(a, card, false);
    }

    private static void fill(final Activity a, final LinearLayout card, boolean busy) {
        card.removeAllViews();
        busy = busy || PhoneWeather.isReading();
        boolean has = PhoneWeather.has(a);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(a, "WEATHER  \u00B7  FROM YOUR PHONE", 11, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pill = new TextView(a);
        if (busy) {
            Ui.stylePill(pill, "Reading\u2026", Theme.MUTED, Theme.GRAY_BG);
        } else {
            Ui.stylePill(pill, has ? "Read again" : "Read phone weather", Theme.CYAN, Theme.ACCENT_BG);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    fill(a, card, true);
                    PhoneWeather.read(a, new PhoneWeather.Done() {
                        @Override
                        public void done(String error) {
                            if (a.isFinishing()) return;
                            if (error != null) Ui.toast(a, error);
                            fill(a, card, false);
                        }
                    });
                }
            });
        }
        head.addView(pill, Ui.lp(-2, -2, Ui.dp(a, 8), 0, 0, 0));
        card.addView(head, Ui.lp(-1, -2));

        if (!has) {
            card.addView(Ui.text(a, "Ultron opens your phone's own weather, reads the temperature and brings you back here. "
                + "Needs Ultron switched on in Accessibility.", 13, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
            return;
        }
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView temp = Ui.text(a, PhoneWeather.temp(a), 44, Theme.TEXT);
        temp.setTypeface(Theme.medium());
        row.addView(temp);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        String c = PhoneWeather.cond(a);
        col.addView(Ui.text(a, c.isEmpty() ? "Current" : c, 15, Theme.TEXT2));
        col.addView(Ui.text(a, "From " + PhoneWeather.source(a), 12.5f, Theme.MUTED), Ui.lp(-2, -2, 0, Ui.dp(a, 2), 0, 0));
        row.addView(col, Ui.lp(-2, -2, Ui.dp(a, 16), 0, 0, 0));
        card.addView(row, Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));
        long m = PhoneWeather.age(a) / 60000;
        card.addView(Ui.text(a, m < 1 ? "Read just now" : "Read " + m + " min ago", 11.5f, Theme.MUTED),
            Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
    }
}
