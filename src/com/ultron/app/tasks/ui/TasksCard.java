package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** The "Tasks & reminders" card shown on the Dashboard. */
final class TasksCard {

    static void attach(final Activity a, LinearLayout parent) {
        ArrayList<Task> all = TaskStore.load(a);
        TaskStore.sort(all);
        long now = System.currentTimeMillis();
        int open = 0, overdue = 0, today = 0;
        ArrayList<Task> next = new ArrayList<Task>();
        for (Task t : all) {
            if (t.done) continue;
            open++;
            if (t.due > 0 && t.due < now) overdue++;
            else if (t.due > 0 && TaskStore.dayDiff(t.due) == 0) today++;
            if (next.size() < 3) next.add(t);
        }

        parent.addView(Ui.label(a, "Tasks & reminders"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 22), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView big = Ui.text(a, String.valueOf(open), 30, Theme.CYAN);
        big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        head.addView(big);
        head.addView(Ui.text(a, open == 1 ? "open task" : "open tasks", 13, Theme.MUTED),
            Ui.lp(-2, -2, Ui.dp(a, 10), Ui.dp(a, 8), 0, 0));
        head.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        if (overdue > 0) {
            TextView p = new TextView(a);
            Ui.stylePill(p, overdue + " overdue", Theme.RED, Theme.RED_BG);
            head.addView(p, Ui.lp(-2, -2, Ui.dp(a, 6), 0, 0, 0));
        }
        if (today > 0) {
            TextView p = new TextView(a);
            Ui.stylePill(p, today + " today", Theme.AMBER, Theme.AMBER_BG);
            head.addView(p, Ui.lp(-2, -2, Ui.dp(a, 6), 0, 0, 0));
        }
        card.addView(head);

        if (next.isEmpty()) {
            card.addView(Ui.text(a, "Nothing pending. Add a task, or ask Ultron to remember something for you.",
                13, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
        } else {
            for (Task t : next) {
                boolean late = t.due > 0 && t.due < now;
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                View dot = new View(a);
                dot.setBackground(Theme.oval(late ? Theme.RED : (t.due > 0 ? Theme.CYAN : Theme.MUTED)));
                row.addView(dot, Ui.lp(Ui.dp(a, 8), Ui.dp(a, 8)));
                TextView title = Ui.text(a, t.title, 14.5f, Theme.TEXT2);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
                tp.setMargins(Ui.dp(a, 10), 0, Ui.dp(a, 8), 0);
                row.addView(title, tp);
                row.addView(Ui.text(a, t.due > 0 ? TaskStore.describe(t.due) : "No date", 12,
                    late ? Theme.RED : Theme.MUTED));
                card.addView(row, Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
            }
        }

        LinearLayout btns = new LinearLayout(a);
        Button openBtn = Ui.button(a, "Open tasks", Ui.PRIMARY, 14.5f);
        Button addBtn = Ui.button(a, "Add task", Ui.GHOST, 14.5f);
        btns.addView(openBtn, Ui.lpw(Ui.dp(a, 46), 0));
        btns.addView(addBtn, Ui.lpw(Ui.dp(a, 46), Ui.dp(a, 8)));
        card.addView(btns, Ui.lp(-1, -2, 0, Ui.dp(a, 16), 0, 0));
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go(a, false);
            }
        });
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go(a, true);
            }
        });
    }

    private static void go(Activity a, boolean addNew) {
        Intent i = new Intent(a, TasksActivity.class);
        i.putExtra("new", addNew);
        a.startActivity(i);
        a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
    }
}
