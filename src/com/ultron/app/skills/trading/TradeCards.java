package com.ultron.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** The cards of the Trading screen. */
final class TradeCards {
    interface Job {
        String run() throws Exception;
    }

    interface Out {
        void show(String s);
    }

    private TradeCards() {
    }

    static void async(final Activity a, final Job job, final Out out) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String r;
                try {
                    r = job.run();
                } catch (Throwable t) {
                    r = "\u26A0\uFE0F " + (t.getMessage() == null ? "Error" : t.getMessage());
                }
                final String f = r;
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!a.isFinishing()) out.show(f);
                    }
                });
            }
        }).start();
    }

    private static int dp(Activity a, float v) {
        return Ui.dp(a, v);
    }

    static void status(final TradeActivity a, LinearLayout p) {
        LinearLayout card = Ui.card(a);
        boolean live = TradeConfig.isLive(a);
        TextView pill = new TextView(a);
        Ui.stylePill(pill, TradeConfig.modeLabel(a), live ? Theme.RED : Theme.GREEN, live ? Theme.RED_BG : Theme.GREEN_BG);
        card.addView(pill, Ui.lp(-2, -2));
        final TextView sum = Ui.text(a, "Loading account...", 13, Theme.TEXT2);
        card.addView(sum, Ui.lp(-1, -2, 0, dp(a, 10), 0, dp(a, 10)));
        async(a, new Job() {
            @Override
            public String run() throws Exception {
                return TradeBroker.current(a).summary(a);
            }
        }, new Out() {
            @Override
            public void show(String s) {
                sum.setText(s);
            }
        });
        card.addView(Ui.toggleRow(a, "Kill switch", "Blocks every order until switched off", TradeConfig.killed(a),
            new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    TradeConfig.setKilled(a, on);
                }
            }));
        Button set = Ui.button(a, "Settings, keys and limits", Ui.GHOST, 14.5f);
        card.addView(set, Ui.lp(-1, dp(a, 46), 0, dp(a, 12), 0, 0));
        set.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(a, TradeSettingsActivity.class));
            }
        });
        p.addView(card, Ui.lp(-1, -2));
    }

    static void analyze(final TradeActivity a, LinearLayout p) {
        p.addView(Ui.label(a, "Analyse a stock"), Ui.lp(-2, -2, dp(a, 4), dp(a, 18), 0, dp(a, 8)));
        LinearLayout card = Ui.card(a);
        final EditText sym = Ui.field(a, "Symbol, e.g. AAPL or RELIANCE.NS", false);
        card.addView(sym, Ui.lp(-1, dp(a, 50)));
        LinearLayout row = new LinearLayout(a);
        Button go = Ui.button(a, "Analyse", Ui.PRIMARY, 14.5f);
        Button scan = Ui.button(a, "Scan watchlist", Ui.GHOST, 14.5f);
        row.addView(go, Ui.lpw(dp(a, 46), 0));
        row.addView(scan, Ui.lpw(dp(a, 46), dp(a, 8)));
        card.addView(row, Ui.lp(-1, -2, 0, dp(a, 10), 0, 0));
        if (!a.lastResult.isEmpty()) {
            card.addView(Ui.text(a, a.lastResult, 13, Theme.TEXT2), Ui.lp(-1, -2, 0, dp(a, 12), 0, 0));
        }
        p.addView(card, Ui.lp(-1, -2));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String s = sym.getText().toString().trim();
                if (!MarketData.validSymbol(s)) {
                    Ui.toast(a, "Enter a valid symbol");
                    return;
                }
                run(a, "Analysing " + s + "...", new Job() {
                    @Override
                    public String run() throws Exception {
                        return TradeEngine.analyze(a, s);
                    }
                });
            }
        });
        scan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                run(a, "Scanning watchlist...", new Job() {
                    @Override
                    public String run() {
                        return TradeEngine.scan(a);
                    }
                });
            }
        });
    }

    private static void run(final TradeActivity a, String wait, Job job) {
        Ui.toast(a, wait);
        async(a, job, new Out() {
            @Override
            public void show(String s) {
                a.lastResult = s;
                a.draw();
            }
        });
    }

    static void pending(final TradeActivity a, LinearLayout p) {
        List<TradeOrder> l = TradeStore.pending(a);
        if (l.isEmpty()) return;
        p.addView(Ui.label(a, "Waiting for your approval"), Ui.lp(-2, -2, dp(a, 4), dp(a, 18), 0, dp(a, 8)));
        for (final TradeOrder o : l) {
            LinearLayout card = Ui.card(a);
            card.addView(Ui.title(a, o.line(), 15, Theme.AMBER));
            card.addView(Ui.text(a, o.reason, 12.5f, Theme.MUTED), Ui.lp(-1, -2, 0, dp(a, 4), 0, 0));
            LinearLayout row = new LinearLayout(a);
            Button ok = Ui.button(a, "Approve", Ui.PRIMARY, 14.5f);
            Button no = Ui.button(a, "Reject", Ui.GHOST, 14.5f);
            row.addView(ok, Ui.lpw(dp(a, 44), 0));
            row.addView(no, Ui.lpw(dp(a, 44), dp(a, 8)));
            card.addView(row, Ui.lp(-1, -2, 0, dp(a, 12), 0, 0));
            p.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(a, 8)));
            ok.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (TradeConfig.isLive(a)) confirmLive(a, o);
                    else approve(a, o);
                }
            });
            no.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TradeEngine.reject(a, o.id);
                    a.draw();
                }
            });
        }
    }

    private static void approve(final TradeActivity a, final TradeOrder o) {
        run(a, "Sending order...", new Job() {
            @Override
            public String run() {
                return TradeEngine.approve(a, o.id);
            }
        });
    }

    private static void confirmLive(final TradeActivity a, final TradeOrder o) {
        new AlertDialog.Builder(a).setTitle("Real money")
            .setMessage(o.line() + "\n\nThis sends a real order to your broker. Continue?")
            .setPositiveButton("Place order", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    approve(a, o);
                }
            }).setNegativeButton("Cancel", null).show();
    }

    static void history(TradeActivity a, LinearLayout p) {
        List<TradeOrder> l = TradeStore.all(a);
        int shown = 0;
        LinearLayout card = Ui.card(a);
        for (int i = l.size() - 1; i >= 0 && shown < 8; i--) {
            TradeOrder o = l.get(i);
            if (TradeOrder.PENDING.equals(o.status)) continue;
            boolean good = TradeOrder.FILLED.equals(o.status) || TradeOrder.SENT.equals(o.status);
            card.addView(Ui.text(a, o.line() + (o.note.isEmpty() ? "" : "\n" + o.note), 12.5f,
                good ? Theme.GREEN : Theme.MUTED), Ui.lp(-1, -2, 0, 0, 0, dp(a, 8)));
            shown++;
        }
        if (shown == 0) return;
        p.addView(Ui.label(a, "History"), Ui.lp(-2, -2, dp(a, 4), dp(a, 18), 0, dp(a, 8)));
        p.addView(card, Ui.lp(-1, -2));
    }
}
