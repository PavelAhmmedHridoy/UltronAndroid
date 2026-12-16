package com.ultron.app;

import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;

/**
 * The Assistant screen: switch Ultron "on duty", pick what it may watch, set quiet hours and the morning
 * briefing, manage routines and memory, and see everything it did while you were away.
 */

public class AssistantActivity extends AssistantActivityP2 {
    // ---------- memory ----------

    void memoryCard() {
        LinearLayout card = card("Memory");
        final ArrayList<String> facts = Memory.all(this);
        if (facts.isEmpty()) {
            card.addView(note("Nothing saved. Say \u201Cremember that\u2026\u201D in chat, or add a fact below. Facts "
                + "stay on this phone and are included in what Ultron sends to your AI provider."));
        }
        for (int i = 0; i < facts.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = Ui.text(this, facts.get(i), 13.5f, Theme.TEXT2);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            android.widget.Button del = Ui.button(this, "Forget", Ui.DANGER, 12);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Memory.removeAt(AssistantActivity.this, idx);
                    render();
                }
            });
            row.addView(del, Ui.lp(dp(68), dp(34)));
            card.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        }
        final EditText in = Ui.field(this, "Add something to remember", false);
        card.addView(in, Ui.lp(-1, dp(46), 0, dp(10), 0, 0));
        addButton(card, "Save", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String err = Memory.add(AssistantActivity.this, in.getText().toString());
                if (err != null) Ui.toast(AssistantActivity.this, err);
                render();
            }
        });
    }

    // ---------- activity ----------

    void logCard() {
        LinearLayout card = card("What I did");
        ArrayList<Object[]> items = ActivityLog.recent(this, 25);
        if (items.isEmpty()) {
            card.addView(note("Nothing yet."));
            return;
        }
        java.text.DateFormat df = DateFormat.getTimeFormat(this);
        java.text.DateFormat dd = DateFormat.getMediumDateFormat(this);
        for (Object[] it : items) {
            Date d = new Date((Long) it[0]);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(Ui.text(this, dd.format(d) + " " + df.format(d) + " \u00B7 " + it[1], 11, Theme.MUTED));
            col.addView(Ui.text(this, (String) it[2], 13, Theme.TEXT2));
            card.addView(col, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        }
        android.widget.Button clear = Ui.button(this, "Clear activity", Ui.GHOST, 13);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ActivityLog.clear(AssistantActivity.this);
                render();
            }
        });
        card.addView(clear, Ui.lp(-1, dp(42), 0, dp(6), 0, 0));
    }
}
