package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

/** Last seen numbers per symbol (saved on the phone), used by the screen, alerts and the report. */
final class MarketBook {
    private MarketBook() {
    }

    static synchronized JSONObject all(Context c) {
        try {
            return new JSONObject(TradeConfig.p(c).getString("m_book", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static JSONObject get(Context c, String sym) {
        return all(c).optJSONObject(sym);
    }

    static synchronized void put(Context c, String sym, Forecast.Outlook o, double base) {
        try {
            JSONObject b = all(c);
            JSONObject e = new JSONObject();
            e.put("price", o.price).put("dir", o.dir).put("conf", o.conf).put("score", o.score);
            e.put("ch1", o.ch1).put("lo", o.lo).put("hi", o.hi).put("hit", o.hit).put("n", o.n);
            e.put("rsi", o.rsi).put("base", base).put("t", System.currentTimeMillis());
            b.put(sym, e);
            TradeConfig.p(c).edit().putString("m_book", b.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
