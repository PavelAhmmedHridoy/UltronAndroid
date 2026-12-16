package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.Locale;

/** Computes the numbers locally, then asks the AI for a cautious buy / sell / hold idea. The AI only proposes. */
final class TradeAnalyst {
    private static final String SYSTEM =
        "You are a cautious stock analyst helping a human owner. You get market numbers for one stock. "
            + "Decide buy, sell or hold. Prefer hold unless the signal is clear. Never promise profit. "
            + "Reply with ONLY a JSON object, no markdown: "
            + "{\"action\":\"buy|sell|hold\",\"qty\":whole number of shares,\"reason\":\"one or two short sentences\"}";

    private TradeAnalyst() {
    }

    static TradeOrder propose(Context c, String sym) throws Exception {
        if (Store.key(c).isEmpty()) throw new Exception("No AI key connected. Add it in Settings > API & Connection.");
        MarketData.Snap s = MarketData.get(sym);
        double[] cl = s.closes;
        String data = String.format(Locale.US,
            "Symbol %s. Price %.2f. SMA20 %.2f. SMA50 %.2f. RSI14 %.1f. Change 5d %.1f%%. Change 20d %.1f%%. "
                + "Max order value %.0f. Daily closes (oldest to newest, last 10): %s",
            s.symbol, s.price, Indicators.sma(cl, 20), Indicators.sma(cl, 50), Indicators.rsi(cl, 14),
            Indicators.pct(cl, 5), Indicators.pct(cl, 20), TradeConfig.maxOrder(c), last(cl, 10));
        String raw = Api.generate(Store.key(c), Store.model(c), Api.single(data), SYSTEM, 0.2f);
        TradeOrder o = new TradeOrder();
        o.symbol = s.symbol;
        o.price = s.price;
        o.mode = TradeConfig.mode(c);
        int i = raw.indexOf('{');
        int j = raw.lastIndexOf('}');
        if (i < 0 || j <= i) {
            o.reason = "The AI answer could not be read, so no trade.";
            return o;
        }
        JSONObject r = new JSONObject(raw.substring(i, j + 1));
        o.side = r.optString("action", "hold").trim().toLowerCase(Locale.US);
        o.qty = r.optInt("qty", 0);
        o.reason = r.optString("reason", "").trim();
        int cap = (int) Math.floor(TradeConfig.maxOrder(c) / s.price);
        if (o.qty > cap) o.qty = cap;
        if (!o.isHold() && o.qty <= 0) {
            o.side = "hold";
            o.note = "One share costs more than your max order.";
        }
        return o;
    }

    private static String last(double[] c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, c.length - n); i < c.length; i++) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(String.format(Locale.US, "%.2f", c[i]));
        }
        return sb.toString();
    }
}
