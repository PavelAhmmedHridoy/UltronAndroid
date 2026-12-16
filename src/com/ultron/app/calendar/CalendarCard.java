package com.ultron.app;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Dashboard card: today's events from the phone's calendar. */
final class CalendarCard {
    private CalendarCard() {
    }

    static void attach(final Activity a, LinearLayout parent) {
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 12)));
        final boolean ok = CalendarReader.allowed(a);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(a, "CALENDAR  \u00B7  TODAY", 11, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        if (!ok) {
            TextView allow = new TextView(a);
            Ui.stylePill(allow, "Allow calendar", Theme.CYAN, Theme.ACCENT_BG);
            allow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CalendarReader.request(a);
                }
            });
            head.addView(allow, Ui.lp(-2, -2));
        }
        card.addView(head, Ui.lp(-1, -2));

        if (!ok) {
            card.addView(Ui.text(a, "Let Ultron read your phone's calendar (Google Calendar synced to this phone). "
                + "Read only: it can never change or delete an event.", 13, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
            return;
        }
        ArrayList<CalendarReader.Event> all = CalendarReader.upcoming(a, 3);
        int shown = 0;
        for (CalendarReader.Event e : all) {
            if (CalendarReader.dayIndex(e) != 0) continue;
            if (shown == 4) break;
            LinearLayout row = new LinearLayout(a);
            TextView when = Ui.text(a, CalendarReader.when(e), 13, Theme.CYAN);
            when.setTypeface(Theme.medium());
            row.addView(when, Ui.lp(Ui.dp(a, 92), -2));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(Ui.text(a, e.title, 14, Theme.TEXT));
            if (!e.where.isEmpty()) col.addView(Ui.text(a, e.where, 12, Theme.MUTED));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            card.addView(row, Ui.lp(-1, -2, 0, Ui.dp(a, shown == 0 ? 12 : 10), 0, 0));
            shown++;
        }
        if (shown == 0) {
            String next = "";
            for (CalendarReader.Event e : all) {
                next = (CalendarReader.dayIndex(e) == 1 ? "Tomorrow " : "Soon ") + CalendarReader.when(e) + "  " + e.title;
                break;
            }
            card.addView(Ui.text(a, next.isEmpty() ? "Nothing on your calendar today." : "Nothing today. Next: " + next, 13, Theme.TEXT2),
                Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
        }
    }

    /** Called from the Dashboard when the permission answer comes back. */
    static void onResult(Activity a, int code, int[] res, Runnable changed) {
        if (code != CalendarReader.REQ) return;
        boolean ok = false;
        for (int r : res) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
        if (ok) {
            if (changed != null) changed.run();
        } else {
            Ui.toast(a, "Calendar is off. You can allow it later from this card.");
        }
    }
}
