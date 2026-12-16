package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/** Alpaca Markets REST API (US stocks). Paper account = fake money, live account = real money. */
final class AlpacaBroker extends TradeBroker {
    private final boolean live;

    AlpacaBroker(boolean live) {
        this.live = live;
    }

    @Override
    String name() {
        return live ? "Alpaca LIVE" : "Alpaca paper";
    }

    private String base() {
        return live ? "https://api.alpaca.markets" : "https://paper-api.alpaca.markets";
    }

    private String[][] hdr(Context c) throws Exception {
        if (TradeConfig.keyId(c).isEmpty() || TradeConfig.secret(c).isEmpty()) {
            throw new Exception("Add your Alpaca key and secret in Trading > Settings.");
        }
        return new String[][]{{"APCA-API-KEY-ID", TradeConfig.keyId(c)}, {"APCA-API-SECRET-KEY", TradeConfig.secret(c)}};
    }

    @Override
    String summary(Context c) throws Exception {
        String[][] h = hdr(c);
        JSONObject a = new JSONObject(TradeHttp.send("GET", base() + "/v2/account", null, h));
        StringBuilder sb = new StringBuilder(name() + "\nCash $" + a.optString("cash") + " \u00B7 Equity $"
            + a.optString("equity") + "\nBuying power $" + a.optString("buying_power"));
        JSONArray p = new JSONArray(TradeHttp.send("GET", base() + "/v2/positions", null, h));
        for (int i = 0; i < p.length(); i++) {
            JSONObject x = p.getJSONObject(i);
            sb.append("\n").append(x.optString("symbol")).append(": ").append(x.optString("qty"))
                .append(" \u00B7 P/L $").append(x.optString("unrealized_pl"));
        }
        if (p.length() == 0) sb.append("\nNo positions.");
        return sb.toString();
    }

    @Override
    String place(Context c, TradeOrder o) throws Exception {
        JSONObject b = new JSONObject();
        b.put("symbol", o.symbol).put("qty", String.valueOf(o.qty)).put("side", o.side);
        b.put("type", "market").put("time_in_force", "day");
        JSONObject r = new JSONObject(TradeHttp.send("POST", base() + "/v2/orders", b.toString(), hdr(c)));
        o.status = TradeOrder.SENT;
        o.note = "broker id " + r.optString("id");
        return name() + " accepted the order (" + r.optString("status") + "). Market orders fill when the market is open.";
    }
}
