package com.ultron.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Email memory, top to bottom: live status, numbers, where every mail went (one bar), a graph with 7 / 14 / 30 days (touch a day),
 * topics with share, people (clear or block), recent mails, blocked senders, clear all.
 */
public class EmailStatsActivity extends PageActivity {
    private static final int[] PALETTE = {0xFF8EDBCB, 0xFF7FA8F0, 0xFFA89BF5, 0xFF7BE0A8, 0xFFF4C269, 0xFFF28B82, 0xFF9C9A94, 0xFFD6D3CD};

    private int days = 14;
    private boolean first = true;
    private LinearLayout bannerHost;
    private final Handler handler = new Handler();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshBanner();
            handler.postDelayed(this, 5000);
        }
    };
    private final Runnable rebuild = new Runnable() {
        @Override public void run() { redraw(); }
    };

    @Override protected String pageTitle() { return "Email memory"; }
    @Override protected String pageSubtitle() { return "What came in, what was answered"; }

    @Override
    protected void onResume() {
        super.onResume();
        if (first) first = false;
        else redraw();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 5000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private void redraw() {
        content.removeAllViews();
        build(content);
    }

    private void refreshBanner() {
        if (bannerHost == null) return;
        bannerHost.removeAllViews();
        bannerHost.addView(EmailUi.banner(this, rebuild));
    }

    private void head(LinearLayout c, String text) {
        c.addView(Ui.label(this, text), Ui.lp(-2, -2, dp(4), dp(8), 0, dp(10)));
    }

    @Override
    protected void build(LinearLayout c) {
        bannerHost = new LinearLayout(this);
        bannerHost.setOrientation(LinearLayout.VERTICAL);
        bannerHost.addView(EmailUi.banner(this, rebuild));
        c.addView(bannerHost, Ui.lp(-1, -2, 0, 0, 0, dp(14)));

        ArrayList<EmailStats.Rec> all = EmailStats.all(this);
        if (all.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.title(this, "Nothing here yet", 15, Theme.TEXT));
            empty.addView(Ui.text(this, "Every mail Ultron reads is remembered here: who wrote, which topic, and whether it was answered. "
                + "Turn on Auto-reply and Background power, or type email business run in the Agent chat.", 13, Theme.MUTED), Ui.lp(-1, -2, 0, dp(6), 0, 0));
            c.addView(empty, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
            blockedSection(c);
            return;
        }
        numbers(c, all);
        breakdown(c, all);
        graph(c);
        topics(c, all.size());
        people(c);
        recent(c, all);
        blockedSection(c);
        clearButton(c);
    }

    // ---------- sections ----------

    private void numbers(LinearLayout c, ArrayList<EmailStats.Rec> all) {
        int rep = EmailStats.count(all, "replied");
        int ro = EmailStats.count(all, "skipped") + EmailStats.count(all, "auto");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(EmailUi.tileRow(this,
            EmailUi.tile(this, "Received", String.valueOf(all.size()), "all time", Theme.BLUE),
            EmailUi.tile(this, "Replied", String.valueOf(rep), (rep * 100 / all.size()) + "% answered", Theme.GREEN)));
        col.addView(EmailUi.tileRow(this,
            EmailUi.tile(this, "Read only", String.valueOf(ro), "no answer needed", Theme.MUTED),
            EmailUi.tile(this, "Pending", String.valueOf(EmailStats.pending(this)), "drafts + new", Theme.AMBER)), Ui.lp(-1, -2, 0, dp(10), 0, 0));
        c.addView(col, Ui.lp(-1, -2, 0, 0, 0, dp(14)));
    }

    private void breakdown(LinearLayout c, ArrayList<EmailStats.Rec> all) {
        head(c, "Where your mail went");
        LinearLayout card = Ui.card(this);
        int rep = EmailStats.count(all, "replied");
        int ro = EmailStats.count(all, "skipped") + EmailStats.count(all, "auto");
        int wait = EmailStats.count(all, "draft") + EmailStats.count(all, "failed");
        int bl = EmailStats.count(all, "blocked");
        card.addView(EmailUi.segments(this, new int[]{rep, ro, wait, bl}, new int[]{Theme.GREEN, Theme.MUTED, Theme.AMBER, Theme.VIOLET}));
        card.addView(Ui.text(this, "\u25CF replied " + rep + "   \u25CF read only " + ro + "   \u25CF draft or failed " + wait + "   \u25CF blocked " + bl,
            12, Theme.MUTED), Ui.lp(-1, -2, 0, dp(10), 0, 0));
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void graph(LinearLayout c) {
        head(c, "Activity");
        LinearLayout card = Ui.card(this);
        LinearLayout chips = new LinearLayout(this);
        int[] opts = {7, 14, 30};
        for (int i = 0; i < opts.length; i++) {
            final int d = opts[i];
            TextView chip = EmailUi.chip(this, d + " days", d == days);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    days = d;
                    redraw();
                }
            });
            chips.addView(chip, Ui.lp(-2, -2, 0, 0, dp(8), 0));
        }
        card.addView(chips);
        String[] lab = new String[days];
        final int[][] d = EmailStats.perDay(this, days, lab);
        final String[] names = EmailUi.dayNames(days);
        GraphPaperView g = new GraphPaperView(this);
        g.setData(lab, d[0], d[1]);
        final TextView caption = Ui.text(this, "Touch a day to see its numbers.", 12.5f, Theme.MUTED);
        g.setOnPick(new GraphPaperView.OnPick() {
            @Override public void onPick(int i) {
                caption.setText(names[i] + ":  " + d[0][i] + " received,  " + d[1][i] + " replied");
                caption.setTextColor(Theme.TEXT);
            }
        });
        card.addView(g, Ui.lp(-1, dp(230), 0, dp(12), 0, 0));
        card.addView(caption, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void topics(LinearLayout c, int total) {
        head(c, "Topics  (\u2715 clears a topic)");
        LinearLayout card = Ui.card(this);
        ArrayList<String[]> topics = EmailStats.topics(this, 8);
        int tmax = Math.max(1, Integer.parseInt(topics.get(0)[1]));
        for (int i = 0; i < topics.size(); i++) {
            final String[] t = topics.get(i);
            int n = Integer.parseInt(t[1]);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = Ui.text(this, t[0], 13, Theme.TEXT);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(dp(104), -2));
            LinearLayout track = new LinearLayout(this);
            track.setBackground(Theme.rect(this, Theme.SURFACE2, 4, 0, 0));
            View fill = new View(this);
            fill.setBackground(Theme.rect(this, PALETTE[i % PALETTE.length], 4, 0, 0));
            track.addView(fill, new LinearLayout.LayoutParams(0, dp(10), n));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, dp(10), Math.max(0, tmax - n)));
            row.addView(track, new LinearLayout.LayoutParams(0, dp(10), 1f));
            row.addView(Ui.text(this, "  " + n + "  \u00B7  " + (n * 100 / Math.max(1, total)) + "%", 12, Theme.MUTED));
            TextView x = Ui.text(this, "\u2715", 16, Theme.RED);
            x.setPadding(dp(12), dp(6), dp(2), dp(6));
            x.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int removed = EmailStats.clearTopic(EmailStatsActivity.this, t[0]);
                    Ui.toast(EmailStatsActivity.this, "Cleared " + removed + " mail(s) of \"" + t[0] + "\"");
                    redraw();
                }
            });
            row.addView(x);
            card.addView(row, Ui.lp(-1, -2, 0, dp(5), 0, dp(5)));
        }
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void people(LinearLayout c) {
        head(c, "People  (Block = never answered)");
        LinearLayout card = Ui.card(this);
        ArrayList<String[]> people = EmailStats.people(this, 8);
        if (people.isEmpty()) card.addView(Ui.text(this, "No senders yet.", 13, Theme.MUTED));
        for (final String[] p : people) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.text(this, (p[1].isEmpty() ? p[0] : p[1]) + "  (" + p[2] + ")", 13.5f, Theme.TEXT);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(name);
            if (!p[1].isEmpty()) {
                TextView mail = Ui.text(this, p[0], 11.5f, Theme.MUTED);
                mail.setSingleLine(true);
                mail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(mail);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            final boolean isBlocked = EmailStats.isBlocked(this, p[0]);
            TextView blk = new TextView(this);
            Ui.stylePill(blk, isBlocked ? "Blocked" : "Block", isBlocked ? Theme.VIOLET : Theme.AMBER, isBlocked ? 0x26A89BF5 : Theme.AMBER_BG);
            blk.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (isBlocked) EmailStats.unblock(EmailStatsActivity.this, p[0]);
                    else EmailStats.block(EmailStatsActivity.this, p[0]);
                    Ui.toast(EmailStatsActivity.this, isBlocked ? "Unblocked " + p[0] : "Blocked " + p[0] + ". Ultron only reads their mail now.");
                    redraw();
                }
            });
            row.addView(blk, Ui.lp(-2, -2, dp(8), 0, 0, 0));
            TextView x = Ui.text(this, "\u2715", 16, Theme.RED);
            x.setPadding(dp(12), dp(6), dp(2), dp(6));
            x.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int removed = EmailStats.clearPerson(EmailStatsActivity.this, p[0]);
                    Ui.toast(EmailStatsActivity.this, "Cleared " + removed + " mail(s) of " + p[0]);
                    redraw();
                }
            });
            row.addView(x);
            card.addView(row, Ui.lp(-1, -2, 0, dp(6), 0, dp(6)));
        }
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void recent(LinearLayout c, ArrayList<EmailStats.Rec> all) {
        head(c, "Recent mail");
        LinearLayout card = Ui.card(this);
        int shown = 0;
        for (int i = all.size() - 1; i >= 0 && shown < 8; i--, shown++) {
            EmailStats.Rec r = all.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView chip = new TextView(this);
            int col = EmailUi.statusColor(r.st);
            Ui.stylePill(chip, EmailUi.statusLabel(r.st), col, (col & 0x00FFFFFF) | 0x26000000);
            row.addView(chip, new LinearLayout.LayoutParams(dp(82), -2));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView who = Ui.text(this, r.name.isEmpty() ? r.who : r.name, 13, Theme.TEXT);
            who.setSingleLine(true);
            who.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView sub = Ui.text(this, EmailMime.clean(r.subj, 60) + "  \u00B7  " + r.topic + "  \u00B7  " + EmailReader.ago(r.t), 11.5f, Theme.MUTED);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(who);
            txt.addView(sub);
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));
            card.addView(row, Ui.lp(-1, -2, 0, dp(6), 0, dp(6)));
        }
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void blockedSection(LinearLayout c) {
        ArrayList<String> blocked = EmailStats.blocked(this);
        if (blocked.isEmpty()) return;
        head(c, "Blocked senders");
        LinearLayout card = Ui.card(this);
        for (final String b : blocked) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(Ui.text(this, b, 13, Theme.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView un = new TextView(this);
            Ui.stylePill(un, "Unblock", Theme.CYAN, Theme.ACCENT_BG);
            un.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    EmailStats.unblock(EmailStatsActivity.this, b);
                    redraw();
                }
            });
            row.addView(un);
            card.addView(row, Ui.lp(-1, -2, 0, dp(5), 0, dp(5)));
        }
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void clearButton(LinearLayout c) {
        Button clear = Ui.button(this, "Clear all email data", Ui.DANGER, 14);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(EmailStatsActivity.this)
                    .setTitle("Clear all email data?")
                    .setMessage("The counts, topics, people and graph are erased. Mails already answered are NOT answered again.")
                    .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dlg, int which) {
                            EmailStats.clearAll(EmailStatsActivity.this);
                            redraw();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            }
        });
        c.addView(clear, Ui.lp(-1, dp(46), 0, 0, 0, 0));
    }
}
