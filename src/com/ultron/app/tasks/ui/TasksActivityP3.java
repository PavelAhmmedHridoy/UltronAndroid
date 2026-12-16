package com.ultron.app;

import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tasks, reminders and the work-schedule assistant. */

abstract class TasksActivityP3 extends TasksActivityP2 {
    View taskRow(final Task t) {
        boolean late = !t.done && t.due > 0 && t.due < System.currentTimeMillis();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Theme.card(row.getContext()));
        row.setPadding(dp(6), dp(8), dp(14), dp(8));

        LinearLayout hit = new LinearLayout(this);
        hit.setGravity(Gravity.CENTER);
        hit.setClickable(true);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Theme.rect(this, t.done ? Theme.CYAN : 0x00000000, 13,
            t.done ? Theme.CYAN : Theme.MUTED, 2));
        if (t.done) {
            IconView ck = new IconView(this);
            ck.setType(IconView.CHECK);
            ck.setColor(0xFF05060B);
            box.addView(ck, Ui.lp(dp(16), dp(16)));
        }
        hit.addView(box, Ui.lp(dp(26), dp(26)));
        row.addView(hit, Ui.lp(dp(44), dp(44)));
        hit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                t.done = !t.done;
                TaskStore.update(TasksActivityP3.this, t);
                Ui.haptic(v, Store.haptics(TasksActivityP3.this));
                render();
            }
        });

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.title(this, t.title, 15.5f, t.done ? Theme.MUTED : Theme.TEXT);
        if (t.done) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        col.addView(title);
        String sub = (t.due > 0 ? TaskStore.describe(t.due) : "No date") + (t.remind && !t.done ? " · reminder" : "");
        col.addView(Ui.text(this, sub, 12.5f, late ? Theme.RED : Theme.MUTED), Ui.lp(-2, -2, 0, dp(2), 0, 0));
        if (!t.notes.isEmpty()) {
            TextView n = Ui.text(this, t.notes, 12.5f, Theme.MUTED);
            n.setMaxLines(2);
            n.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(n, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        }
        if (!t.answer.isEmpty()) {
            TextView an = Ui.text(this, "Ultron: " + t.answer, 12.5f, Theme.CYAN);
            an.setMaxLines(6);
            an.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(an, Ui.lp(-2, -2, 0, dp(4), 0, 0));
        } else if (!t.question.isEmpty() && !t.done) {
            TextView an = Ui.text(this, "Ultron will answer: " + t.question, 12.5f, Theme.MUTED);
            an.setMaxLines(2);
            an.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(an, Ui.lp(-2, -2, 0, dp(4), 0, 0));
        }
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(dp(4), 0, 0, 0);
        row.addView(col, cp);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(t);
            }
        });
        return row;
    }
}
