package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Prices and 3 months of daily closes from Yahoo Finance's public chart endpoint (delayed, unofficial). */
final class MarketData {
    static final class Snap {
        String symbol;
        double price;
        double[] closes;
    }

    private MarketData() {
    }

    static boolean validSymbol(String s) {
        return s != null && s.matches("[A-Za-z0-9.^=\\-]{1,15}");
    }

    static Snap get(String sym) throws Exception {
        if (!validSymbol(sym)) throw new Exception("Bad symbol: " + sym);
        String up = sym.toUpperCase(Locale.US);
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + URLEncoder.encode(up, "UTF-8")
            + "?range=1y&interval=1d";
        JSONObject chart = new JSONObject(TradeHttp.send("GET", url, null, null)).getJSONObject("chart");
        JSONArray res = chart.optJSONArray("result");
        if (res == null || res.length() == 0) throw new Exception("No market data for " + up);
        JSONObject r = res.getJSONObject(0);
        JSONArray cl = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close");
        List<Double> list = new ArrayList<Double>();
        for (int i = 0; i < cl.length(); i++) if (!cl.isNull(i)) list.add(cl.getDouble(i));
        if (list.size() < 2) throw new Exception("Not enough price history for " + up);
        Snap s = new Snap();
        s.symbol = up;
        s.closes = new double[list.size()];
        for (int i = 0; i < s.closes.length; i++) s.closes[i] = list.get(i);
        s.price = r.getJSONObject("meta").optDouble("regularMarketPrice", s.closes[s.closes.length - 1]);
        if (s.price <= 0) throw new Exception("No price for " + up);
        return s;
    }
}
