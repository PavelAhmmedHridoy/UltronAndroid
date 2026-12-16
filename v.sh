cat > src/com/ultron/app/skills/strategy/PlanActivity.java <<'EOF'
package com.ultron.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Trading plan screen: capital layers, BTC long-term rule, decisions with full reasons, positions, honest results, log. */
public class PlanActivity extends PageActivity {
    private LinearLayout host;

    @Override
    protected String pageTitle() {
        return "Trading plan";
    }

    @Override
    protected String pageSubtitle() {
        return "Capital protection first. Ultron advises, you decide.";
    }

    @Override
    protected void build(LinearLayout c) {
        host = c;
        draw();
        if (PlanWatch.due(this, 5 * 60 * 1000L)) refresh(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (host != null) draw();
    }

    private void refresh(boolean force) {
        if (force) Ui.toast(this, "Analysing the market...");
        PlanWatch.refreshAsync(this, force, new Runnable() {
            @Override
            public void run() {
                draw();
            }
        });
    }

    private LinearLayout section(String title) {
        host.addView(Ui.label(this, title), Ui.lp(-2, -2, dp(4), dp(18), 0, dp(8)));
        LinearLayout card = Ui.card(this);
        host.addView(card, Ui.lp(-1, -2));
        return card;
    }

    private TextView add(LinearLayout card, String s, float sp, int color, int topDp) {
        TextView t = Ui.text(this, s, sp, color);
        card.addView(t, Ui.lp(-1, -2, 0, dp(topDp), 0, 0));
        return t;
    }

    private void draw() {
        host.removeAllViews();
        LinearLayout row = new LinearLayout(this);
        Button go = Ui.button(this, "Analyse now", Ui.PRIMARY, 14.5f);
        Button set = Ui.button(this, "Settings", Ui.GHOST, 14.5f);
        row.addView(go, Ui.lpw(dp(46), 0));
        row.addView(set, Ui.lpw(dp(46), dp(8)));
        host.addView(row, Ui.lp(-1, -2));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh(true);
            }
        });
        set.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                settings();
            }
        });
        String err = PlanWatch.lastError(this);
        add(host, "Analysed " + PlanWatch.ago(PlanWatch.lastRun(this)) + (err.isEmpty() ? "" : "  \u00B7  " + err), 11.5f, err.isEmpty() ? Theme.MUTED : Theme.AMBER, 8);

        capitalCard();
        btcCard();
        for (String s : PlanConfig.coins(this)) symbolCard(s, true);
        for (String s : PlanConfig.stocks(this)) symbolCard(s, false);
        positionsCard();
        resultsCard();
        logCard();
    }

    private void capitalCard() {
        LinearLayout c = section("Capital and protection layers");
        double cap = PlanConfig.capital(this), dep = PlanLedger.deployed(this);
        TextView t = Ui.title(this, PlanEngine.bdt(cap), 22, Theme.TEXT);
        c.addView(t);
        add(c, "In use " + PlanEngine.bdt(dep) + " (" + String.format(Locale.US, "%.0f", cap == 0 ? 0 : dep / cap * 100) + "%)  \u00B7  Free " + PlanEngine.bdt(cap - dep), 12.5f, Theme.TEXT2, 2);
        for (int a = 0; a < 2; a++) {
            boolean crypto = a == 0;
            add(c, (crypto ? "CRYPTO  " : "STOCKS  ") + PlanEngine.bdt(PlanConfig.assetAmount(this, crypto)), 11.5f, Theme.CYAN, 14);
            for (int i = 0; i < 3; i++) {
                String s = PlanConfig.TERM_NAME[i] + " " + String.format(Locale.US, "%.0f", PlanConfig.TERM[i] * 100) + "% = " + PlanEngine.bdt(PlanConfig.bucket(this, crypto, i))
                    + "\nPrimary " + PlanEngine.bdt(PlanConfig.layer(this, crypto, i, 0)) + " (in use " + PlanEngine.bdt(PlanLedger.used(this, crypto, i, 0)) + ")  \u00B7  Backup "
                    + PlanEngine.bdt(PlanConfig.layer(this, crypto, i, 1)) + "  \u00B7  Reserve " + PlanEngine.bdt(PlanConfig.layer(this, crypto, i, 2));
                add(c, s, 12.5f, Theme.TEXT2, 6);
            }
        }
        add(c, "Backup and the final reserve are never used automatically and never to average down a loser. They need a fresh ENTRY CANDIDATE, and the reserve needs you to type RESERVE. No leverage, ever.", 11.5f, Theme.MUTED, 14);
    }

    private void btcCard() {
        LinearLayout c = section("Long-term BTC rule");
        double target = PlanConfig.btcTarget(this), price = PlanWatch.price(this, "BTCUSDT"), qty = PlanConfig.btcQty(this);
        if (price <= 0) {
            add(c, "Waiting for the first BTC reading. Tap Analyse now.", 13, Theme.TEXT2, 0);
        } else {
            c.addView(Ui.title(this, PlanEngine.usd(price) + "  \u2192  " + PlanEngine.usd(target), 17, Theme.TEXT));
            c.addView(new PlanCard.Bar(this, (float) (price / target), price >= target ? Theme.AMBER : Theme.CYAN), Ui.lp(-1, dp(8), 0, dp(8), 0, 0));
            add(c, String.format(Locale.US, "%.1f", price / target * 100) + "% of the way. Needs +" + String.format(Locale.US, "%.0f", Math.max(0, (target / price - 1) * 100)) + "% from here.", 12.5f, Theme.TEXT2, 0);
            if (qty > 0) add(c, "You hold " + qty + " BTC = " + PlanEngine.usd(qty * price) + " now, " + PlanEngine.usd(qty * target) + " at target.", 12.5f, Theme.TEXT2, 4);
            JSONObject o = PlanWatch.cached(this, "BTCUSDT");
            String em = o == null ? "" : o.optString("emerg");
            if (price >= target) add(c, "TARGET REACHED. Ultron is asking for YOUR approval. It will never sell by itself.", 13, Theme.AMBER, 8);
            else if (!em.isEmpty()) add(c, "EMERGENCY REVIEW: " + em, 13, Theme.RED, 8);
            else add(c, "Locked: no sale before the target unless you authorise it, an emergency review is raised, or the thesis breaks. Dips are not a reason to sell.", 12, Theme.MUTED, 8);
        }
    }

    private void symbolCard(final String sym, final boolean crypto) {
        LinearLayout c = section(sym);
        final JSONObject o = PlanWatch.cached(this, sym);
        if (o == null) {
            add(c, "No analysis yet.", 13, Theme.TEXT2, 0);
            return;
        }
        double price = o.optDouble("price"), fx = o.optDouble("fx", 122);
        c.addView(Ui.title(this, PlanEngine.usd(price) + "  \u00B7  " + PlanEngine.bdt(price * fx), 17, Theme.TEXT));
        add(c, o.optString("trend"), 12, Theme.CYAN, 4);
        add(c, o.optString("outlook"), 12, Theme.TEXT2, 2);
        JSONArray v = o.optJSONArray("v");
        if (v == null) return;
        final long at = o.optLong("t");
        for (int i = 0; i < v.length(); i++) {
            final int ti = i;
            final JSONObject x = v.optJSONObject(i);
            String cls = x.optString("cls");
            TextView pill = new TextView(this);
            Ui.stylePill(pill, PlanConfig.TERM_NAME[i].toUpperCase(Locale.US) + "  \u00B7  " + cls, PlanCard.color(cls), PlanCard.bg(cls));
            c.addView(pill, Ui.lp(-2, -2, 0, dp(14), 0, 0));
            add(c, x.optString("text"), 12.5f, Theme.TEXT2, 6);
            if (PlanEngine.ENTRY.equals(cls) && x.optDouble("spend") > 0) {
                Button b = Ui.button(this, "I bought this", Ui.GHOST, 13.5f);
                c.addView(b, Ui.lp(-1, dp(42), 0, dp(8), 0, 0));
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View vw) {
                        chooseLayer(sym, crypto, ti, x, at);
                    }
                });
            }
        }
    }

    private void chooseLayer(final String sym, final boolean crypto, final int ti, final JSONObject x, final long at) {
        String[] names = {"Primary capital", "Backup capital (primary must be used up)", "Final recovery reserve (type RESERVE)"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Which capital layer?")
            .setItems(names, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    amountDialog(sym, crypto, ti, x, at, which);
                }
            }).show();
    }

    private void amountDialog(final String sym, final boolean crypto, final int ti, final JSONObject x, final long at, final int li) {
        final EditText amt = Ui.field(this, "Amount you spent (BDT)", false);
        amt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amt.setText(String.format(Locale.US, "%.2f", x.optDouble("spend")));
        final EditText px = Ui.field(this, "Buy price (USD)", false);
        px.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        px.setText(String.valueOf(x.optDouble("entry")));
        final EditText word = Ui.field(this, "Type RESERVE", false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(amt, Ui.lp(-1, dp(50)));
        box.addView(px, Ui.lp(-1, dp(50), 0, dp(8), 0, 0));
        if (li == 2) box.addView(word, Ui.lp(-1, dp(50), 0, dp(8), 0, 0));
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Record your buy")
            .setMessage("Ultron never places orders. Record the buy you made on your exchange.")
            .setView(box)
            .setPositiveButton("Record", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    double bdt, price;
                    try {
                        bdt = Double.parseDouble(amt.getText().toString().trim());
                        price = Double.parseDouble(px.getText().toString().trim());
                    } catch (Exception e) {
                        Ui.toast(PlanActivity.this, "Numbers only.");
                        return;
                    }
                    boolean fresh = PlanEngine.ENTRY.equals(x.optString("cls")) && System.currentTimeMillis() - at < 15 * 60 * 1000L;
                    String err = PlanLedger.gate(PlanActivity.this, crypto, ti, li, bdt, fresh, word.getText().toString());
                    if (err == null && ti < 2 && bdt > x.optDouble("spend") * 1.01) {
                        err = "Above the risk-limited size " + PlanEngine.bdt(x.optDouble("spend")) + ".";
                    }
                    if (err != null) {
                        Ui.toast(PlanActivity.this, err);
                        return;
                    }
                    PlanLedger.add(PlanActivity.this, sym, crypto, ti, li, price, bdt, x.optDouble("stop"), x.optDouble("tp1"), x.optDouble("tp2"));
                    refresh(true);
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void positionsCard() {
        JSONArray a = PlanLedger.open(this);
        if (a.length() == 0) return;
        LinearLayout c = section("Open positions");
        for (int i = 0; i < a.length(); i++) {
            final JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            final String sym = o.optString("sym");
            double now = PlanWatch.price(this, sym), pl = PlanLedger.unrealised(this, o, now);
            double bdt = o.optDouble("bdt");
            add(c, sym + "  \u00B7  " + PlanConfig.TERM_NAME[o.optInt("ti")] + "  \u00B7  " + PlanConfig.LAYER[o.optInt("li")], 13, Theme.TEXT, i == 0 ? 0 : 14);
            add(c, "Spent " + PlanEngine.bdt(bdt) + " at " + PlanEngine.usd(o.optDouble("entry")) + (now > 0 ? "  \u00B7  now " + PlanEngine.usd(now) : "")
                + "\nNet after fees " + (pl >= 0 ? "+" : "-") + PlanEngine.bdt(Math.abs(pl)) + " (" + String.format(Locale.US, "%+.2f", bdt == 0 ? 0 : pl / bdt * 100) + "%)"
                + "\nStop " + PlanEngine.usd(o.optDouble("stop")) + (o.optDouble("tp1") > 0 ? "  \u00B7  Target " + PlanEngine.usd(o.optDouble("tp1")) : ""),
                12.5f, pl >= 0 ? Theme.GREEN : Theme.RED, 2);
            Button b = Ui.button(this, "I sold this", Ui.GHOST, 13.5f);
            c.addView(b, Ui.lp(-1, dp(42), 0, dp(8), 0, 0));
            final double cur = now;
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sellDialog(o, cur);
                }
            });
        }
    }

    private void sellDialog(final JSONObject o, double cur) {
        final EditText px = Ui.field(this, "Sell price (USD)", false);
        px.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (cur > 0) px.setText(String.valueOf(cur));
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(px, Ui.lp(-1, dp(50)));
        boolean lockedBtc = o.optInt("ti") == 2 && o.optString("sym").startsWith("BTC") && cur < PlanConfig.btcTarget(this);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Record your sale")
            .setMessage((lockedBtc ? "Long-term BTC is locked until " + PlanEngine.usd(PlanConfig.btcTarget(this)) + ". Record this only if YOU authorised the sale.\n\n" : "")
                + "The result is recorded exactly as it is, loss or profit, fees included.")
            .setView(box)
            .setPositiveButton("Record", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    double price;
                    try {
                        price = Double.parseDouble(px.getText().toString().trim());
                    } catch (Exception e) {
                        Ui.toast(PlanActivity.this, "Numbers only.");
                        return;
                    }
                    Ui.toast(PlanActivity.this, PlanLedger.close(PlanActivity.this, o.optLong("id"), price));
                    refresh(true);
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void resultsCard() {
        double[] s = PlanLedger.stats(this);
        LinearLayout c = section("Results (nothing hidden)");
        if (s[1] == 0) {
            add(c, "No closed trades yet.", 13, Theme.TEXT2, 0);
        } else {
            add(c, "Net after fees " + (s[0] >= 0 ? "+" : "-") + PlanEngine.bdt(Math.abs(s[0])) + "\n" + (int) s[1] + " trades  \u00B7  " + (int) s[2] + " wins  \u00B7  " + (int) s[3]
                + " losses  \u00B7  worst " + PlanEngine.bdt(s[4]), 13, s[0] >= 0 ? Theme.GREEN : Theme.RED, 0);
        }
        add(c, "Every closed trade is kept, losses included. Results cannot be edited or reset. Ultron cannot promise profit: zero loss is a goal, not a guarantee.", 11.5f, Theme.MUTED, 10);
    }

    private void logCard() {
        JSONArray a = PlanLedger.log(this);
        if (a.length() == 0) return;
        LinearLayout c = section("Decision log");
        int shown = 0;
        for (int i = a.length() - 1; i >= 0 && shown < 25; i--, shown++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            add(c, PlanLedger.when(o.optLong("t")) + "  " + o.optString("k") + "  " + o.optString("s") + "\n" + o.optString("x"), 11.5f, Theme.TEXT2, shown == 0 ? 0 : 10);
        }
    }

    private void settings() {
        final String[] keys = {"capital", "fee_pct", "risk_pct", "min_net", "btc_target", "btc_qty", "fx_manual", "coins", "stocks"};
        String[] labels = {"Capital (BDT)", "Fees + slippage per side (%)", "Max loss per trade (% of that asset's capital)", "Minimum net profit after fees (%)",
            "BTC long-term target (USD)", "BTC you hold long-term (units)", "USD to BDT rate (blank = automatic)", "Crypto watchlist (Binance pairs, e.g. BTCUSDT)",
            "Stock watchlist (Yahoo symbols, e.g. AAPL)"};
        String[] defs = {"1020.60", "0.15", "2", "1.0", "161000", "0", "", "BTCUSDT,ETHUSDT,SOLUSDT", ""};
        final EditText[] f = new EditText[keys.length];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        for (int i = 0; i < keys.length; i++) {
            box.addView(Ui.text(this, labels[i], 12, Theme.MUTED), Ui.lp(-1, -2, 0, dp(10), 0, dp(4)));
            f[i] = Ui.field(this, labels[i], false);
            f[i].setText(PlanConfig.str(this, keys[i], defs[i]));
            if (i < 7) f[i].setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            box.addView(f[i], Ui.lp(-1, dp(48)));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Plan settings").setView(sv)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    List<String> changed = new ArrayList<String>();
                    for (int i = 0; i < keys.length; i++) {
                        String val = f[i].getText().toString().trim();
                        if (i < 7 && !val.isEmpty()) {
                            try {
                                if (Double.parseDouble(val) < 0) throw new Exception();
                            } catch (Exception e) {
                                Ui.toast(PlanActivity.this, "Bad number in " + keys[i]);
                                continue;
                            }
                        }
                        if (!val.equals(PlanConfig.str(PlanActivity.this, keys[i], ""))) changed.add(keys[i]);
                        PlanConfig.put(PlanActivity.this, keys[i], val);
                    }
                    if (!changed.isEmpty()) PlanLedger.log(PlanActivity.this, "NOTE", "", "You changed: " + changed);
                    refresh(true);
                }
            })
            .setNegativeButton("Cancel", null).show();
    }
}
EOF