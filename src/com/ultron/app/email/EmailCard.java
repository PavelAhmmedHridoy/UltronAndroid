package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Dashboard card: unread count and the newest unread mail (sender + subject only). */
final class EmailCard {
    private EmailCard() {
    }

    /** `changed` rebuilds the Dashboard; it is called on the UI thread after a background check. */
    static void attach(final Activity a, LinearLayout parent, final Runnable changed) {
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 12)));
        final boolean on = EmailConfig.configured(a);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(a, "EMAIL  \u00B7  UNREAD", 11, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pill = new TextView(a);
        Ui.stylePill(pill, on ? "Refresh" : "Connect email", Theme.CYAN, Theme.ACCENT_BG);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!on) {
                    a.startActivity(new Intent(a, EmailSettingsActivity.class));
                    a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
                    return;
                }
                Ui.toast(a, "Checking your inbox...");
                refresh(a, changed);
            }
        });
        head.addView(pill, Ui.lp(-2, -2));
        card.addView(head, Ui.lp(-1, -2));

        if (!on) {
            card.addView(Ui.text(a, "Let Ultron read your inbox (Gmail, Yahoo, iCloud or any IMAP mail). Reads your mail and, "
                + "only if you switch Auto-reply on, answers it. It never deletes or marks mail. You log in with an app password.", 13, Theme.TEXT2),
                Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
            return;
        }
        if (EmailReader.due(a)) refresh(a, changed);

        long t = EmailReader.checkedAt(a);
        String err = EmailReader.error(a);
        if (t == 0) {
            card.addView(Ui.text(a, err.isEmpty() ? "Reading your inbox..." : err, 13, err.isEmpty() ? Theme.TEXT2 : Theme.RED),
                Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
            return;
        }
        int unread = EmailReader.unread(a);
        TextView count = Ui.title(a, unread == 0 ? "Inbox clear" : unread + " unread", 18, unread == 0 ? Theme.GREEN : Theme.TEXT);
        card.addView(count, Ui.lp(-2, -2, 0, Ui.dp(a, 12), 0, 0));
        ArrayList<EmailClient.Msg> list = EmailReader.cached(a);
        int shown = 0;
        for (EmailClient.Msg m : list) {
            if (shown == 4) break;
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView from = Ui.text(a, m.from, 12.5f, Theme.CYAN);
            from.setSingleLine(true);
            col.addView(from);
            TextView sub = Ui.text(a, m.subject, 14, Theme.TEXT);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(sub);
            card.addView(col, Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
            shown++;
        }
        String foot = "Checked " + EmailReader.ago(t) + (err.isEmpty() ? "" : "  \u00B7  " + err);
        card.addView(Ui.text(a, foot, 11.5f, err.isEmpty() ? Theme.MUTED : Theme.AMBER), Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
    }

    private static void refresh(final Activity a, final Runnable changed) {
        EmailReader.refreshAsync(a, new Runnable() {
            @Override
            public void run() {
                if (a.isFinishing() || a.isDestroyed()) return;
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!a.isFinishing() && !a.isDestroyed() && changed != null) changed.run();
                    }
                });
            }
        });
    }
}
