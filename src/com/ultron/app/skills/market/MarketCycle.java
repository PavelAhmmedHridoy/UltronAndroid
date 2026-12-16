package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** One round: read every watched symbol, update the outlook, send alerts, and (if allowed) let the auto trader act. */
final class MarketCycle {
    private MarketCycle() {
    }

    private static Map<String, Boolean> symbols(Context c) {
        Map<String, Boolean> m = new LinkedHashMap<String, Boolean>();
        for (String raw : TradeConfig.watchlist(c).split("[,\\s]+")) {
            String s = raw.trim().toUpperCase(Locale.US);
            if (MarketData.validSymbol(s) && m.size() < 8) m.put(s, true);
        }
        java.util.Iterator<String> it = AutoBook.positions(c).keys();
        while (it.hasNext()) m.put(it.next(), true);
        return m;
    }

    private static void alert(Context c, String sym, String title, String text) {
        if (MarketConfig.alertsOn(c)) WorkerNotify.post(c, 7900 + Math.abs(sym.hashCode() % 90), title, text);
    }

    static String run(Context c, boolean allowAuto) {
        Map<String, MarketData.Snap> snaps = new LinkedHashMap<String, MarketData.Snap>();
        Map<String, Forecast.Outlook> outs = new LinkedHashMap<String, Forecast.Outlook>();
        StringBuilder line = new StringBuilder();
        int bad = 0;
        for (String sym : symbols(c).keySet()) {
            try {
                MarketData.Snap s = MarketData.get(sym);
                Forecast.Outlook o = Forecast.of(s);
                snaps.put(sym, s);
                outs.put(sym, o);
                check(c, sym, o);
                line.append(sym).append(o.dir.equals("UP") ? " \u25B2 " : (o.dir.equals("DOWN") ? " \u25BC " : " \u25BA "));
                Thread.sleep(700);
            } catch (Exception e) {
                bad++;
            }
        }
        try { PlanWatch.tick(c, false); } catch (Throwable t) { WorkerLog.err(c, "plan watch", t); }
        if (allowAuto && MarketConfig.autoOn(c)) {
            try {
                AutoTrader.step(c, snaps, outs);
            } catch (Throwable t) {
                WorkerLog.err(c, "auto trader", t);
            }
        }
        return (line.length() == 0 ? "No data" : line.toString().trim()) + (bad > 0 ? "  (" + bad + " failed)" : "");
    }

    private static void check(Context c, String sym, Forecast.Outlook o) {
        JSONObject prev = MarketBook.get(c, sym);
        double base = o.price;
        if (prev != null) {
            base = prev.optDouble("base", prev.optDouble("price", o.price));
            double move = (o.price / base - 1) * 100;
            if (Math.abs(move) >= MarketConfig.alertPct(c)) {
                alert(c, sym, sym + (move > 0 ? " is going up" : " is going down"), sym + " moved "
                    + String.format(Locale.US, "%+.1f", move) + "% since the last alert. Price "
                    + TradeOrder.fmt(o.price) + ". Outlook " + o.dir + ".");
                base = o.price;
            } else if (!o.dir.equals(prev.optString("dir", o.dir))) {
                alert(c, sym, sym + " outlook changed", sym + " outlook is now " + o.dir + " (" + o.conf
                    + " confidence). Price " + TradeOrder.fmt(o.price) + ".");
            }
        }
        MarketBook.put(c, sym, o, base);
    }
}
