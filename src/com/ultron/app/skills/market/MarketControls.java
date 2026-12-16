package com.ultron.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Switches and rules of the Market screen. Auto-trade and live auto-trade each need a confirmation. */
final class MarketControls {
    private MarketControls() {
    }

    private static void confirm(final MarketActivity a, String title, String msg, final boolean live) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(msg)
            .setPositiveButton("Turn on", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    if (live) MarketConfig.setAutoLive(a, true);
                    else MarketConfig.setAuto(a, true);
                    if (!MarketConfig.watchOn(a)) MarketService.start(a);
                    a.draw();
                }
            }).setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    a.draw();
                }
            }).setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override
                public void onCancel(DialogInterface d) {
                    a.draw();
                }
            }).show();
    }

    static void switches(final MarketActivity a, LinearLayout p) {
        LinearLayout card = Ui.card(a);
        card.addView(Ui.toggleRow(a, "Market watch", "Checks your watchlist in the background and alerts you",
            MarketConfig.watchOn(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    if (on) MarketService.start(a);
                    else MarketService.halt(a);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, 1, 0, Ui.dp(a, 12), 0, Ui.dp(a, 12)));
        card.addView(Ui.toggleRow(a, "Alerts", "Up, down and outlook-change notifications", MarketConfig.alertsOn(a),
            new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    MarketConfig.setAlerts(a, on);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, 1, 0, Ui.dp(a, 12), 0, Ui.dp(a, 12)));
        card.addView(Ui.toggleRow(a, "Auto-trade", "Buys and sells by itself inside your limits (mode: "
            + TradeConfig.modeLabel(a) + ")", MarketConfig.autoOn(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    if (!on) {
                        MarketConfig.setAuto(a, false);
                        return;
                    }
                    confirm(a, "Turn on auto-trade?", "Ultron will buy and sell by itself while you are away, "
                        + "using the rules below and the mode " + TradeConfig.modeLabel(a) + ". It can still lose "
                        + "money. The kill switch in Trading stops it.", false);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, 1, 0, Ui.dp(a, 12), 0, Ui.dp(a, 12)));
        card.addView(Ui.toggleRow(a, "Allow auto-trade on LIVE money", "Extra lock. Off by default",
            MarketConfig.autoLiveOk(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    if (!on) {
                        MarketConfig.setAutoLive(a, false);
                        return;
                    }
                    if (!TradeConfig.liveOk(a)) {
                        Ui.toast(a, "First turn on real-money risk in Trading settings");
                        a.draw();
                        return;
                    }
                    confirm(a, "Real money, no tap needed", "Auto-trade will place REAL orders without asking you. "
                        + "Test in paper mode for weeks first. Continue?", true);
                }
            }));
        p.addView(card, Ui.lp(-1, -2));
    }

    private static EditText field(LinearLayout p, MarketActivity a, String hint, String v) {
        EditText e = Ui.field(a, hint, false);
        e.setText(v);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        p.addView(e, Ui.lp(-1, Ui.dp(a, 50), 0, 0, 0, Ui.dp(a, 8)));
        return e;
    }

    private static String s(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    static void rules(final MarketActivity a, LinearLayout p) {
        p.addView(Ui.label(a, "Auto-trade rules"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 18), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        final EditText stop = field(card, a, "Stop-loss % (sell if it falls this much)", s(MarketConfig.stopPct(a)));
        final EditText take = field(card, a, "Take-profit % (sell if it rises this much)", s(MarketConfig.takePct(a)));
        final EditText open = field(card, a, "Max open positions", s(MarketConfig.maxOpen(a)));
        final EditText loss = field(card, a, "Daily loss limit $ (then stop for the day)", s(MarketConfig.dailyLoss(a)));
        final EditText per = field(card, a, "Money per trade $", s(MarketConfig.perTrade(a)));
        final EditText every = field(card, a, "Check every N minutes (5 or more)", s(MarketConfig.everyMin(a)));
        final EditText alert = field(card, a, "Alert when a stock moves %", s(MarketConfig.alertPct(a)));
        Button save = Ui.button(a, "Save rules", Ui.PRIMARY, 15);
        card.addView(save, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 6), 0, 0));
        p.addView(card, Ui.lp(-1, -2));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MarketConfig.setRules(a, stop.getText().toString(), take.getText().toString(),
                    open.getText().toString(), loss.getText().toString(), per.getText().toString(),
                    every.getText().toString(), alert.getText().toString());
                Ui.toast(a, "Saved");
                a.draw();
            }
        });
    }
}
