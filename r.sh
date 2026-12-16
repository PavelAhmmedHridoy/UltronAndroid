cat > src/com/ultron/app/skills/strategy/PlanHome.java <<'EOF'
package com.ultron.app;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** The simple part of the Trading plan screen: what you HOLD (bought) and what Ultron is only WATCHING. Plain words, no jargon. */
final class PlanHome {
    private static final Set<String> expanded = new HashSet<String>();

    private PlanHome() {
    }

    static String word(String cls) {
        if (PlanEngine.ENTRY.equals(cls)) return "BUY SIGNAL";
        if (PlanEngine.EXIT.equals(cls)) return "SELL REVIEW";
        if (PlanEngine.WATCH.equals(cls)) return "ALMOST";
        if (PlanEngine.NO.equals(cls)) return "SKIP";
        return "WAIT";
    }

    static boolean held(Context c, String sym) {
        JSONArray a = PlanLedger.open(c);
        for (int i = 0; i < a.length(); i++) if (sym.equals(a.optJSONObject(i).optString("sym"))) return true;
        return false;
    }

    static String summary(Context c) {
        JSONArray a = PlanLedger.open(c);
        if (a.length() == 0) return "You hold nothing right now.";
        double pl = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            pl += PlanLedger.unrealised(c, o, PlanWatch.price(c, o.optString("sym")));
        }
        return "You hold " + a.length() + " position" + (a.length() == 1 ? "" : "s") + "  \u00B7  now " + (pl >= 0 ? "+" : "-") + PlanEngine.bdt(Math.abs(pl)) + " after fees";
    }

    private static void head(PlanActivity a, LinearLayout host, String title, String sub) {
        host.addView(Ui.label(a, title), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 20), 0, Ui.dp(a, 4)));
        if (!sub.isEmpty()) host.addView(Ui.text(a, sub, 11.5f, Theme.MUTED), Ui.lp(-1, -2, Ui.dp(a, 4), 0, 0, Ui.dp(a, 8)));
    }

    private static TextView pill(PlanActivity a, String s, int fg, int bg) {
        TextView t = new TextView(a);
        Ui.stylePill(t, s, fg, bg);
        return t;
    }

    static void holdings(final PlanActivity a, LinearLayout host) {
        head(a, "YOU HOLD  (bought)", summary(a));
        JSONArray pos = PlanLedger.open(a);
        if (pos.length() == 0) {
            LinearLayout c = Ui.card(a);
            host.addView(c, Ui.lp(-1, -2));
            c.addView(Ui.text(a, "Nothing bought yet. When Ultron finds a BUY SIGNAL and buys (or you record a buy), it shows here.", 13, Theme.TEXT2));
            return;
        }
        JSONObject am;
        try {
            am = new JSONObject(PlanConfig.str(a, "auto_pos", "{}"));
        } catch (Exception e) {
            am = new JSONObject();
        }
        for (int i = 0; i < pos.length(); i++) {
            final JSONObject o = pos.optJSONObject(i);
            if (o == null) continue;
            String sym = o.optString("sym");
            boolean auto = am.has(String.valueOf(o.optLong("id")));
            double now = PlanWatch.price(a, sym), bdt = o.optDouble("bdt"), pl = PlanLedger.unrealised(a, o, now);
            LinearLayout c = Ui.card(a);
            host.addView(c, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 10)));
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(Ui.title(a, sym.replace("USDT", ""), 19, Theme.TEXT));
            row.addView(pill(a, "BOUGHT", Theme.GREEN, Theme.GREEN_BG), Ui.lp(-2, -2, Ui.dp(a, 10), 0, 0, 0));
            row.addView(pill(a, auto ? "AUTO" : "BY YOU", Theme.CYAN, Theme.ACCENT_BG), Ui.lp(-2, -2, Ui.dp(a, 6), 0, 0, 0));
            c.addView(row);
            c.addView(Ui.text(a, PlanConfig.TERM_NAME[o.optInt("ti")] + "  \u00B7  bought " + PlanLedger.when(o.optLong("id")), 12, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 4), 0, 0));
            TextView big = Ui.title(a, (pl >= 0 ? "+" : "-") + PlanEngine.bdt(Math.abs(pl)) + "   (" + String.format(Locale.US, "%+.2f", bdt == 0 ? 0 : pl / bdt * 100) + "%)", 22, pl >= 0 ? Theme.GREEN : Theme.RED);
            c.addView(big, Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
            c.addView(Ui.text(a, "profit or loss right now, after fees", 11.5f, Theme.MUTED));
            c.addView(Ui.text(a, "Spent " + PlanEngine.bdt(bdt) + " at " + PlanEngine.usd(o.optDouble("entry")) + (now > 0 ? "  \u00B7  price now " + PlanEngine.usd(now) : ""), 12.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));
            String plan = "Sells if price falls to " + PlanEngine.usd(o.optDouble("stop")) + (o.optDouble("tp1") > 0 ? ", or rises to " + PlanEngine.usd(o.optDouble("tp1")) : "") + ".";
            c.addView(Ui.text(a, (auto ? "Ultron sells it for you (demo). " : "You sell it yourself on your exchange. ") + plan, 12, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 4), 0, 0));
            Button b = Ui.button(a, "I sold this", Ui.GHOST, 13.5f);
            c.addView(b, Ui.lp(-1, Ui.dp(a, 42), 0, Ui.dp(a, 10), 0, 0));
            final double cur = now;
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    a.sellDialog(o, cur);
                }
            });
        }
    }

    static void watch(final PlanActivity a, LinearLayout host) {
        head(a, "WATCHING  (not bought)", "BUY SIGNAL = good setup now  \u00B7  ALMOST = close  \u00B7  WAIT = not yet  \u00B7  SKIP = avoid  \u00B7  SELL REVIEW = check what you hold. Tap a coin for details.");
        Set<String> seen = new HashSet<String>();
        for (String s : PlanConfig.coins(a)) card(a, host, s, true, seen);
        for (String s : PlanScan.interesting(a)) card(a, host, s, true, seen);
        for (String s : PlanConfig.stocks(a)) card(a, host, s, false, seen);
    }

    private static void card(final PlanActivity a, LinearLayout host, final String sym, final boolean crypto, Set<String> seen) {
        if (!seen.add(sym)) return;
        final JSONObject o = PlanWatch.cached(a, sym);
        LinearLayout c = Ui.card(a);
        host.addView(c, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 10)));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.title(a, sym.replace("USDT", ""), 17, Theme.TEXT));
        if (held(a, sym)) row.addView(pill(a, "BOUGHT", Theme.GREEN, Theme.GREEN_BG), Ui.lp(-2, -2, Ui.dp(a, 10), 0, 0, 0));
        c.addView(row);
        if (o == null) {
            c.addView(Ui.text(a, "Analysing...", 12.5f, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
            return;
        }
        c.addView(Ui.text(a, PlanEngine.usd(o.optDouble("price")) + "  \u00B7  " + PlanEngine.bdt(o.optDouble("price") * o.optDouble("fx", 122)), 12.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 2), 0, Ui.dp(a, 6)));
        JSONArray v = o.optJSONArray("v");
        if (v == null) return;
        final boolean open = expanded.contains(sym);
        final long at = o.optLong("t");
        for (int i = 0; i < v.length(); i++) {
            final int ti = i;
            final JSONObject x = v.optJSONObject(i);
            String cls = x.optString("cls");
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(Ui.text(a, PlanConfig.TERM_NAME[i], 13, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(pill(a, word(cls), PlanCard.color(cls), PlanCard.bg(cls)), Ui.lp(-2, -2));
            c.addView(r, Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
            if (open) {
                c.addView(Ui.text(a, x.optString("text"), 12, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 4), 0, 0));
                if (PlanEngine.ENTRY.equals(cls) && x.optDouble("spend") > 0) {
                    Button b = Ui.button(a, "I bought this", Ui.GHOST, 13.5f);
                    c.addView(b, Ui.lp(-1, Ui.dp(a, 40), 0, Ui.dp(a, 6), 0, 0));
                    b.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View vw) {
                            a.chooseLayer(sym, crypto, ti, x, at);
                        }
                    });
                }
            }
        }
        if (open) {
            c.addView(Ui.text(a, o.optString("trend") + "\n" + o.optString("outlook"), 11.5f, Theme.CYAN), Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));
        }
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View vw) {
                if (!expanded.remove(sym)) expanded.add(sym);
                a.draw();
            }
        });
    }
}
EOF