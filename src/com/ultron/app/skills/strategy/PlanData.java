package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

/** Candles and the USD to BDT rate. Crypto: Binance public candles (1H, 4H, 1D, 1W). Stocks: Yahoo daily closes. */
final class PlanData {
    private static final String[] HOSTS = {"https://api.binance.com", "https://data-api.binance.vision"};

    private PlanData() {
    }

    static PlanEngine.Series klines(String sym, String iv, int limit) throws Exception {
        Exception last = new Exception("No data");
        try { return BybitApi.klines(sym, iv, limit); } catch (Exception e) { last = e; }
        for (String h : HOSTS) {
            try {
                String r = TradeHttp.send("GET", h + "/api/v3/klines?symbol=" + sym + "&interval=" + iv + "&limit=" + limit, null, null);
                JSONArray a = new JSONArray(r);
                int n = a.length();
                if (n < 30) throw new Exception("Too few candles for " + sym);
                PlanEngine.Series s = new PlanEngine.Series();
                s.o = new double[n];
                s.h = new double[n];
                s.l = new double[n];
                s.c = new double[n];
                for (int i = 0; i < n; i++) {
                    JSONArray k = a.getJSONArray(i);
                    s.o[i] = k.getDouble(1);
                    s.h[i] = k.getDouble(2);
                    s.l[i] = k.getDouble(3);
                    s.c[i] = k.getDouble(4);
                }
                return s;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last;
    }

    private static PlanEngine.Series fromCloses(double[] c) {
        PlanEngine.Series s = new PlanEngine.Series();
        s.c = c;
        s.o = c;
        s.h = c;
        s.l = c;
        return s;
    }

    static double fx(Context c) {
        double man = PlanConfig.num(c, "fx_manual", 0);
        if (man > 0) return man;
        SharedPreferences p = PlanConfig.p(c);
        double v = PlanConfig.num(c, "fx", 0);
        long now = System.currentTimeMillis();
        if (v > 0 && now - p.getLong("fx_t", 0) < 6 * 3600000L) return v;
        try {
            double x = MarketData.get("BDT=X").price;
            if (x > 50 && x < 300) {
                p.edit().putString("fx", String.valueOf(x)).putLong("fx_t", now).apply();
                return x;
            }
        } catch (Exception ignored) {
        }
        return v > 0 ? v : 122;
    }

    static PlanEngine.Data load(Context c, String sym, boolean crypto) throws Exception {
        PlanEngine.Data d = new PlanEngine.Data();
        d.sym = sym;
        d.crypto = crypto;
        if (crypto) {
            d.h1 = klines(sym, "1h", 300);
            d.h4 = klines(sym, "4h", 300);
            d.d1 = klines(sym, "1d", 300);
            d.w1 = klines(sym, "1w", 120);
            d.price = d.h1.c[d.h1.n() - 1];
        } else {
            MarketData.Snap s = MarketData.get(sym);
            d.d1 = fromCloses(s.closes);
            int n = s.closes.length, w = n / 5;
            double[] wk = new double[w];
            for (int i = 0; i < w; i++) wk[w - 1 - i] = s.closes[n - 1 - i * 5];
            d.w1 = fromCloses(wk);
            d.price = s.price;
        }
        d.fx = fx(c);
        return d;
    }
}
