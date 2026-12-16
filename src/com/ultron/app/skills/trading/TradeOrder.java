package com.ultron.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** One proposed or executed order. */
final class TradeOrder {
    static final String PENDING = "PENDING", FILLED = "FILLED", SENT = "SENT",
        REJECTED = "REJECTED", FAILED = "FAILED", BLOCKED = "BLOCKED";

    long id;
    long time;
    String symbol = "";
    String side = "hold";
    int qty;
    double price;
    String status = PENDING;
    String mode = "";
    String reason = "";
    String note = "";

    boolean isHold() {
        return !("buy".equals(side) || "sell".equals(side));
    }

    double value() {
        return qty * price;
    }

    static String fmt(double d) {
        return String.format(Locale.US, "%.2f", d);
    }

    String line() {
        return "#" + id + " " + side.toUpperCase(Locale.US) + " " + qty + " " + symbol + " @ " + fmt(price)
            + " \u00B7 " + status;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("time", time).put("symbol", symbol).put("side", side).put("qty", qty);
        o.put("price", price).put("status", status).put("mode", mode).put("reason", reason).put("note", note);
        return o;
    }

    static TradeOrder fromJson(JSONObject o) {
        TradeOrder t = new TradeOrder();
        t.id = o.optLong("id");
        t.time = o.optLong("time");
        t.symbol = o.optString("symbol");
        t.side = o.optString("side", "hold");
        t.qty = o.optInt("qty");
        t.price = o.optDouble("price");
        t.status = o.optString("status", PENDING);
        t.mode = o.optString("mode");
        t.reason = o.optString("reason");
        t.note = o.optString("note");
        return t;
    }
}
