package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Trades by itself inside strict limits, only with shares it bought itself:
 * stop-loss, take-profit, sell when the outlook turns DOWN, daily loss cap, max open positions.
 * Buys only when the outlook is UP with HIGH confidence AND the rule was right 55%+ on that stock last year.
 */
final class AutoTrader {
    private AutoTrader() {
    }

    private static void alert(Context c, String sym, String title, String text) {
        AutoBook.log(c, text);
        if (MarketConfig.alertsOn(c)) WorkerNotify.post(c, 7600 + Math.abs(sym.hashCode() % 300), title, text);
    }

    private static boolean sell(Context c, String sym, JSONObject p, double price, String why) {
        int qty = p.optInt("qty");
        double entry = p.optDouble("entry");
        String err = AutoExec.run(c, "sell", qty, sym, price, why, true);
        if (err == null) {
            double gain = (price - entry) * qty;
            AutoBook.addPl(c, gain);
            AutoBook.remove(c, sym);
            alert(c, sym, "Sold " + sym, "Sold " + qty + " " + sym + " @ " + TradeOrder.fmt(price) + " (" + why
                + "), result $" + TradeOrder.fmt(gain));
            return true;
        }
        int f = AutoBook.fail(c, sym);
        if (f == 1) alert(c, sym, "Could not sell " + sym, "Could not sell " + sym + ": " + err + ". Check your account.");
        if (f >= 3) AutoBook.remove(c, sym);
        return false;
    }

    static void step(Context c, Map<String, MarketData.Snap> snaps, Map<String, Forecast.Outlook> outs) {
        if (TradeConfig.killed(c)) return;
        if (TradeConfig.isLive(c) && !(TradeConfig.liveOk(c) && MarketConfig.autoLiveOk(c))) return;
        AutoBook.rollDay(c);
        JSONObject pos = AutoBook.positions(c);
        List<String> keys = new ArrayList<String>();
        Iterator<String> it = pos.keys();
        while (it.hasNext()) keys.add(it.next());
        double unreal = 0;
        List<String> kept = new ArrayList<String>();
        for (String sym : keys) {
            JSONObject p = pos.optJSONObject(sym);
            MarketData.Snap s = snaps.get(sym);
            if (p == null || s == null) continue;
            double ret = (s.price / p.optDouble("entry") - 1) * 100;
            Forecast.Outlook o = outs.get(sym);
            String why = null;
            if (ret <= -MarketConfig.stopPct(c)) why = "stop-loss " + TradeOrder.fmt(ret) + "%";
            else if (ret >= MarketConfig.takePct(c)) why = "take-profit +" + TradeOrder.fmt(ret) + "%";
            else if (o != null && "DOWN".equals(o.dir)) why = "outlook turned DOWN";
            if (why != null && sell(c, sym, p, s.price, why)) continue;
            unreal += (s.price - p.optDouble("entry")) * p.optInt("qty");
            kept.add(sym);
        }
        if (AutoBook.halted(c)) return;
        if (AutoBook.pl(c) + unreal <= -MarketConfig.dailyLoss(c)) {
            for (String sym : kept) sell(c, sym, pos.optJSONObject(sym), snaps.get(sym).price, "daily loss limit");
            AutoBook.halt(c);
            alert(c, "LOSSCAP", "Auto-trade paused", "Daily loss limit reached. Auto-trade is paused until tomorrow.");
            return;
        }
        enter(c, snaps, outs, AutoBook.positions(c));
    }

    private static void enter(Context c, Map<String, MarketData.Snap> snaps, Map<String, Forecast.Outlook> outs,
                              JSONObject pos) {
        List<String> cand = new ArrayList<String>();
        for (Map.Entry<String, Forecast.Outlook> e : outs.entrySet()) {
            Forecast.Outlook o = e.getValue();
            boolean ok = "UP".equals(o.dir) && "HIGH".equals(o.conf) && o.hit >= 55 && o.n >= 20;
            if (ok && !pos.has(e.getKey()) && !AutoBook.tradedToday(c, e.getKey())) cand.add(e.getKey());
        }
        int open = pos.length();
        while (open < MarketConfig.maxOpen(c) && !cand.isEmpty()) {
            String best = cand.get(0);
            for (String s : cand) if (outs.get(s).score > outs.get(best).score) best = s;
            cand.remove(best);
            double price = snaps.get(best).price;
            int qty = (int) Math.floor(Math.min(MarketConfig.perTrade(c), TradeConfig.maxOrder(c)) / price);
            if (qty < 1) continue;
            String err = AutoExec.run(c, "buy", qty, best, price, "outlook UP, HIGH confidence", false);
            if (err != null) {
                AutoBook.log(c, "Buy " + best + " blocked: " + err);
                break;
            }
            AutoBook.add(c, best, qty, price);
            AutoBook.markTraded(c, best);
            open++;
            alert(c, best, "Bought " + best, "Bought " + qty + " " + best + " @ " + TradeOrder.fmt(price)
                + ". Stop " + MarketConfig.stopPct(c) + "%, target " + MarketConfig.takePct(c) + "%.");
        }
    }
}
