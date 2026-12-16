package com.ultron.app;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * Chat with Ultron the manager. Same look as the normal chat, but this one is only for the agent:
 * it answers, sets reminders through Task AI, or hands big goals to the company (HR > leaders > workers).
 * A pinned card at the top shows the live progress of the project.
 */

public class AgentChatActivity extends AgentChatActivityP2 {
    void renderCard() {
        cardSlot.removeAllViews();
        final OrgNode r = OrgStore.root(this);
        if (r == null) {
            cardSlot.setVisibility(View.GONE);
            return;
        }
        cardSlot.setVisibility(View.VISIBLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.rect(this, Theme.SURFACE, 16, Theme.BORDER, 1));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded = !expanded;
                cardSig = "";
                renderCard();
            }
        });

        int total = Math.max(1, r.estLeaves());
        int done = r.leavesFinished();
        int pct = r.status == OrgNode.DONE ? 100 : Math.min(99, done * 100 / total);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        String t = r.title.length() > 44 ? r.title.substring(0, 44) + "..." : r.title;
        col.addView(Ui.title(this, t, 14, Theme.TEXT));
        col.addView(Ui.text(this, stateWord() + "  \u00B7  " + done + " sections tested  \u00B7  " + pct + "%", 12, Theme.MUTED),
            Ui.lp(-2, -2, 0, dp(2), 0, 0));
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        if (r.status != OrgNode.DONE) {
            final boolean working = OrgEngine.running && !OrgStore.paused(this);
            Button b = Ui.button(this, working ? "Pause" : "Resume", Ui.GHOST, 12.5f);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (working) doPause();
                    else doResume();
                }
            });
            head.addView(b, Ui.lp(dp(86), dp(36), dp(8), 0, 0, 0));
        }
        card.addView(head, Ui.lp(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(Theme.rect(this, Theme.GRAY_BG, 3, 0, 0));
        View fill = new View(this);
        fill.setBackground(Theme.rect(this, Theme.CYAN, 3, 0, 0));
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(1, pct)));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(1, 100 - pct)));
        card.addView(bar, Ui.lp(-1, dp(6), 0, dp(10), 0, 0));

        if (OrgEngine.running && !OrgEngine.doing.isEmpty()) {
            card.addView(Ui.text(this, OrgEngine.doing, 12, Theme.CYAN), Ui.lp(-1, -2, 0, dp(8), 0, 0));
        }

        if (expanded) {
            for (int i = 0; i < r.kids.size(); i++) {
                final int idx = i;
                OrgNode d = r.kids.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(8), 0, dp(8));
                row.addView(Ui.text(this, symbol(d), 14, symbolColor(d)), Ui.lp(dp(20), -2));
                row.addView(Ui.text(this, d.title, 13.5f, Theme.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(Ui.text(this, d.planned ? d.kidsFinished() + "/" + d.kids.size() + " steps" : "planning", 12, Theme.MUTED));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openDept = openDept == idx ? -1 : idx;
                        cardSig = "";
                        renderCard();
                    }
                });
                card.addView(row, Ui.lp(-1, -2, 0, i == 0 ? dp(8) : 0, 0, 0));
                if (openDept == i) {
                    for (OrgNode s : d.kids) {
                        LinearLayout sr = new LinearLayout(this);
                        sr.setGravity(Gravity.CENTER_VERTICAL);
                        sr.setPadding(dp(22), dp(4), 0, dp(4));
                        sr.addView(Ui.text(this, symbol(s), 12.5f, symbolColor(s)), Ui.lp(dp(18), -2));
                        sr.addView(Ui.text(this, s.title, 12.5f, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
                        sr.addView(Ui.text(this, s.planned ? s.kidsFinished() + "/" + s.kids.size() : "", 11.5f, Theme.MUTED));
                        card.addView(sr, Ui.lp(-1, -2));
                    }
                }
            }
        } else {
            card.addView(Ui.text(this, "Tap to see departments", 11.5f, Theme.MUTED), Ui.lp(-1, -2, 0, dp(8), 0, 0));
        }
        cardSlot.addView(card, Ui.lp(-1, -2, dp(10), dp(8), dp(10), dp(2)));
    }
}
