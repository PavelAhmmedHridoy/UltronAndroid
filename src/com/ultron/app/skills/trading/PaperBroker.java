package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.Iterator;

/** Built-in simulator with fake money ($100,000). Needs no account. Real prices, pretend orders. */
final class PaperBroker extends TradeBroker {
    private static final String START = "100000";

    @Override
    String name() {
        return "Paper simulator";
    }

    private static double cash(Context c) {
        try {
            return Double.parseDouble(TradeConfig.p(c).getString("paper_cash", START));
        } catch (Exception e) {
            return 100000;
        }
    }

    private static JSONObject positions(Context c) {
        try {
            return new JSONObject(TradeConfig.p(c).getString("paper_pos", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void reset(Context c) {
        TradeConfig.p(c).edit().putString("paper_cash", START).putString("paper_pos", "{}").apply();
    }

    @Override
    String summary(Context c) {
        StringBuilder sb = new StringBuilder(name() + "\nCash $" + TradeOrder.fmt(cash(c)));
        JSONObject pos = positions(c);
        Iterator<String> it = pos.keys();
        boolean any = false;
        while (it.hasNext()) {
            String k = it.next();
            JSONObject s = pos.optJSONObject(k);
            if (s == null) continue;
            any = true;
            sb.append("\n").append(k).append(": ").append(s.optInt("qty")).append(" @ avg ")
                .append(TradeOrder.fmt(s.optDouble("avg")));
        }
        if (!any) sb.append("\nNo positions yet.");
        return sb.toString();
    }

    @Override
    String place(Context c, TradeOrder o) throws Exception {
        double cash = cash(c);
        JSONObject pos = positions(c);
        JSONObject s = pos.optJSONObject(o.symbol);
        int have = s == null ? 0 : s.optInt("qty");
        double avg = s == null ? 0 : s.optDouble("avg");
        double v = o.value();
        int left;
        if ("buy".equals(o.side)) {
            if (v > cash) throw new Exception("Not enough paper cash ($" + TradeOrder.fmt(cash) + ").");
            left = have + o.qty;
            avg = (have * avg + v) / left;
            cash -= v;
        } else {
            if (o.qty > have) throw new Exception("You only hold " + have + " " + o.symbol + " in the simulator.");
            left = have - o.qty;
            cash += v;
        }
        if (left == 0) pos.remove(o.symbol);
        else pos.put(o.symbol, new JSONObject().put("qty", left).put("avg", avg));
        TradeConfig.p(c).edit().putString("paper_cash", String.valueOf(cash)).putString("paper_pos", pos.toString()).apply();
        o.status = TradeOrder.FILLED;
        return "Paper order filled: " + o.side + " " + o.qty + " " + o.symbol + " @ " + TradeOrder.fmt(o.price);
    }
}
