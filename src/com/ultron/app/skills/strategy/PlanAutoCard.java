package com.ultron.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Plan screen card: Bybit demo keys, connection test, auto-trade switch. */
final class PlanAutoCard {
    private PlanAutoCard() {
    }

    static void attach(final Activity a, LinearLayout host, final Runnable redraw) {
        host.addView(Ui.label(a, "Auto-trading \u00B7 Bybit DEMO"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 18), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        host.addView(card, Ui.lp(-1, -2));
        final boolean keys = BybitApi.hasKeys(a);
        card.addView(Ui.text(a, keys ? "Keys saved. " + PlanConfig.str(a, "bb_status", "Not tested yet.")
            : "No keys yet. In Bybit Demo Trading create System-generated keys with Read + Spot Trade only. Never allow Withdraw.", 12.5f, keys ? Theme.TEXT2 : Theme.AMBER));
        card.addView(Ui.toggleRow(a, "Auto-trade (demo money)", "Buys confirmed short/mid ENTRY CANDIDATES, sells at target, stop or exit review",
            PlanAuto.on(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    if (on && !keys) {
                        Ui.toast(a, "Save your Bybit demo keys first.");
                        redraw.run();
                        return;
                    }
                    PlanConfig.put(a, "auto", on ? "1" : "0");
                    PlanLedger.log(a, "NOTE", "", "Auto-trade (demo) turned " + (on ? "ON" : "OFF") + " by you.");
                }
            }));
        LinearLayout row = new LinearLayout(a);
        Button k = Ui.button(a, "API keys", Ui.GHOST, 14f);
        Button t = Ui.button(a, "Test connection", Ui.GHOST, 14f);
        row.addView(k, Ui.lpw(Ui.dp(a, 44), 0));
        row.addView(t, Ui.lpw(Ui.dp(a, 44), Ui.dp(a, 8)));
        card.addView(row, Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
        k.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                keysDialog(a, redraw);
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.toast(a, "Testing...");
                TradeCards.async(a, new TradeCards.Job() {
                    @Override
                    public String run() throws Exception {
                        String r = "Connected. Demo balance " + String.format(java.util.Locale.US, "%.2f", BybitApi.usdtBalance(a)) + " USDT.";
                        PlanConfig.put(a, "bb_status", r);
                        return r;
                    }
                }, new TradeCards.Out() {
                    @Override
                    public void show(String s) {
                        if (s.startsWith("\u26A0")) PlanConfig.put(a, "bb_status", s);
                        redraw.run();
                    }
                });
            }
        });
        String info = PlanConfig.str(a, "scan_info", "");
        if (!info.isEmpty()) card.addView(Ui.text(a, "Scan: " + info, 11.5f, Theme.CYAN), Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
        card.addView(Ui.text(a, "Demo only: there is no live-money mode. Max 3 buys a day, 3 open at once, 6 h pause after any loss. Long-term (and long-term BTC) is never auto-traded. "
            + "Demo orders are raised to the exchange minimum (about $6). Stops are checked each cycle, not placed on the exchange, so a fast crash can pass them. "
            + "The phone must be awake and Market watch on for it to run in the background.", 11.5f, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
    }

    private static void keysDialog(final Activity a, final Runnable redraw) {
        final EditText key = Ui.field(a, "API key", false);
        final EditText sec = Ui.field(a, "API secret", true);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(key, Ui.lp(-1, Ui.dp(a, 50)));
        box.addView(sec, Ui.lp(-1, Ui.dp(a, 50), 0, Ui.dp(a, 8), 0, 0));
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Bybit DEMO keys")
            .setMessage("Demo keys only (made inside Demo Trading). Stored on this phone.")
            .setView(box)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    PlanConfig.put(a, "bb_key", key.getText().toString());
                    PlanConfig.put(a, "bb_secret", sec.getText().toString());
                    PlanConfig.put(a, "bb_status", "Not tested yet.");
                    redraw.run();
                }
            })
            .setNegativeButton("Cancel", null).show();
    }
}
