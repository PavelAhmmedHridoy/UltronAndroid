package com.ultron.app;

import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Mode, Alpaca keys, limits, watchlist. Live money stays locked until you switch it on here. */
public class TradeSettingsActivity extends PageActivity {
    private LinearLayout host;

    @Override
    protected String pageTitle() {
        return "Trading settings";
    }

    @Override
    protected String pageSubtitle() {
        return "Mode, keys and safety limits";
    }

    @Override
    protected void build(LinearLayout c) {
        host = c;
        draw();
    }

    private void mode(LinearLayout p, String label, final String m) {
        boolean on = m.equals(TradeConfig.mode(this));
        Button b = Ui.button(this, (on ? "\u2713 " : "") + label, on ? Ui.PRIMARY : Ui.GHOST, 14.5f);
        p.addView(b, Ui.lp(-1, dp(46), 0, 0, 0, dp(8)));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TradeConfig.setMode(TradeSettingsActivity.this, m);
                draw();
            }
        });
    }

    private EditText field(LinearLayout p, String hint, String value, boolean pw, int type) {
        EditText e = Ui.field(this, hint, pw);
        e.setText(value);
        if (type != 0) e.setInputType(type);
        p.addView(e, Ui.lp(-1, dp(50), 0, 0, 0, dp(8)));
        return e;
    }

    private void draw() {
        host.removeAllViews();
        host.addView(Ui.label(this, "Mode"), Ui.lp(-2, -2, dp(4), 0, 0, dp(8)));
        LinearLayout m = Ui.card(this);
        mode(m, "Paper simulator (fake money, no account)", TradeConfig.PAPER);
        mode(m, "Alpaca paper (fake money, real broker test)", TradeConfig.ALP_PAPER);
        mode(m, "Alpaca LIVE (real money)", TradeConfig.ALP_LIVE);
        m.addView(Ui.toggleRow(this, "I accept real-money risk", "Required before any live order",
            TradeConfig.liveOk(this), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    TradeConfig.setLiveOk(TradeSettingsActivity.this, on);
                }
            }));
        host.addView(m, Ui.lp(-1, -2));

        host.addView(Ui.label(this, "Alpaca keys, US stocks"), Ui.lp(-2, -2, dp(4), dp(18), 0, dp(8)));
        LinearLayout k = Ui.card(this);
        final EditText id = field(k, "API key ID", TradeConfig.keyId(this), false, 0);
        final EditText sec = field(k, "Secret key", TradeConfig.secret(this), true, 0);
        host.addView(k, Ui.lp(-1, -2));

        host.addView(Ui.label(this, "Limits and watchlist"), Ui.lp(-2, -2, dp(4), dp(18), 0, dp(8)));
        LinearLayout l = Ui.card(this);
        final EditText max = field(l, "Max value of one order", String.valueOf((long) TradeConfig.maxOrder(this)), false,
            InputType.TYPE_CLASS_NUMBER);
        final EditText day = field(l, "Max orders per day", String.valueOf(TradeConfig.maxPerDay(this)), false,
            InputType.TYPE_CLASS_NUMBER);
        final EditText watch = field(l, "Watchlist, comma separated", TradeConfig.watchlist(this), false, 0);
        host.addView(l, Ui.lp(-1, -2));

        Button save = Ui.button(this, "Save", Ui.PRIMARY, 15);
        host.addView(save, Ui.lp(-1, dp(50), 0, dp(16), 0, 0));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int perDay = 5;
                try {
                    perDay = Integer.parseInt(day.getText().toString().trim());
                } catch (Exception ignored) {
                }
                TradeConfig.setKeys(TradeSettingsActivity.this, id.getText().toString(), sec.getText().toString());
                TradeConfig.setLimits(TradeSettingsActivity.this, max.getText().toString(), Math.max(1, perDay));
                TradeConfig.setWatchlist(TradeSettingsActivity.this, watch.getText().toString());
                Ui.toast(TradeSettingsActivity.this, "Saved");
            }
        });

        Button reset = Ui.button(this, "Reset paper simulator", Ui.DANGER, 14.5f);
        host.addView(reset, Ui.lp(-1, dp(46), 0, dp(10), 0, 0));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PaperBroker.reset(TradeSettingsActivity.this);
                Ui.toast(TradeSettingsActivity.this, "Simulator reset to $100,000");
            }
        });
    }
}
