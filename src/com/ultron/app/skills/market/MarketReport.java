package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;

/** Plain-text market summary used by chat and by the screen. */
final class MarketReport {
    private MarketReport() {
    }

    static String arrow(String dir) {
        return "UP".equals(dir) ? "\u25B2" : ("DOWN".equals(dir) ? "\u25BC" : "\u25BA");
    }

    static String head(String sym, JSONObject e) {
        return arrow(e.optString("dir")) + " " + sym + "  " + TradeOrder.fmt(e.optDouble("price")) + "  ("
            + String.format(Locale.US, "%+.1f", e.optDouble("ch1")) + "% today)";
    }

    static String detail(JSONObject e) {
        String hit = e.optInt("hit", -1) < 0 ? "no test data"
            : "this rule was right " + e.optInt("hit") + "% of " + e.optInt("n") + " past calls";
        return "Outlook " + e.optString("dir") + " \u00B7 " + e.optString("conf") + " confidence\n5-day range about "
            + TradeOrder.fmt(e.optDouble("lo")) + " to " + TradeOrder.fmt(e.optDouble("hi")) + "\n" + hit;
    }

    static String text(Context c) {
        JSONObject book = MarketBook.all(c);
        if (book.length() == 0) return "No market data yet. Turn on Market watch, or say: market report";
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = book.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject e = book.optJSONObject(k);
            if (e != null) sb.append(head(k, e)).append("\n").append(detail(e)).append("\n\n");
        }
        return sb.toString().trim() + "\n\nThis is a trend rule plus a volatility range, not a promise of future prices.";
    }

    static String status(Context c) {
        AutoBook.rollDay(c);
        return "Market watch: " + (MarketConfig.watchOn(c) ? "ON" : "off") + " \u00B7 Auto-trade: "
            + (MarketConfig.autoOn(c) ? "ON" : "off") + " \u00B7 Mode: " + TradeConfig.modeLabel(c)
            + "\nAuto positions: " + AutoBook.positions(c).length() + " \u00B7 Today's auto result: $"
            + TradeOrder.fmt(AutoBook.pl(c)) + (AutoBook.halted(c) ? " (paused for today)" : "");
    }
}
