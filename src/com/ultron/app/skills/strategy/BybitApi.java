package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Bybit V5 spot, DEMO domain only (api-demo.bybit.com). HMAC "System-generated" keys. There is no live-money mode in this class. */
final class BybitApi {
    static final String BASE = "https://api-demo.bybit.com";
    private static long skew = 0, skewAt = 0;

    private BybitApi() {
    }

    static String hmac(String secret, String data) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(secret.getBytes("UTF-8"), "HmacSHA256"));
        byte[] r = m.doFinal(data.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : r) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    /** Rounds DOWN to a multiple of step (e.g. "0.000001"). */
    static String floorTo(double v, String step) {
        BigDecimal s = new BigDecimal(step).stripTrailingZeros();
        BigDecimal x = new BigDecimal(v).divideToIntegralValue(s).multiply(s);
        return x.setScale(Math.max(0, s.scale()), RoundingMode.DOWN).toPlainString();
    }

    static boolean hasKeys(Context c) {
        return !PlanConfig.str(c, "bb_key", "").isEmpty() && !PlanConfig.str(c, "bb_secret", "").isEmpty();
    }

    private static JSONObject check(String resp) throws Exception {
        JSONObject o = new JSONObject(resp);
        if (o.optInt("retCode", -1) != 0) throw new Exception("Bybit: " + o.optString("retMsg") + " (" + o.optInt("retCode") + ")");
        return o;
    }

    private static long now() {
        return System.currentTimeMillis() + skew;
    }

    private static void sync() {
        if (System.currentTimeMillis() - skewAt < 3600000L) return;
        try {
            JSONObject o = new JSONObject(TradeHttp.send("GET", BASE + "/v5/market/time", null, null));
            skew = o.optLong("time") - System.currentTimeMillis();
            skewAt = System.currentTimeMillis();
        } catch (Exception ignored) {
        }
    }

    static JSONObject pub(String path, String query) throws Exception {
        return check(TradeHttp.send("GET", BASE + path + "?" + query, null, null));
    }

    private static JSONObject signed(Context c, String method, String path, String query, String body) throws Exception {
        sync();
        String key = PlanConfig.str(c, "bb_key", ""), sec = PlanConfig.str(c, "bb_secret", ""), ts = String.valueOf(now()), rw = "5000";
        String payload = "GET".equals(method) ? query : body;
        String sign = hmac(sec, ts + key + rw + payload);
        String[][] h = {{"X-BAPI-API-KEY", key}, {"X-BAPI-TIMESTAMP", ts}, {"X-BAPI-SIGN", sign}, {"X-BAPI-RECV-WINDOW", rw}};
        String url = BASE + path + ("GET".equals(method) ? "?" + query : "");
        return check(TradeHttp.send(method, url, "GET".equals(method) ? null : body, h));
    }

    static PlanEngine.Series klines(String sym, String iv, int limit) throws Exception {
        String bi = iv.equals("1h") ? "60" : (iv.equals("4h") ? "240" : (iv.equals("1d") ? "D" : "W"));
        JSONArray a = pub("/v5/market/kline", "category=spot&symbol=" + sym + "&interval=" + bi + "&limit=" + limit).getJSONObject("result").getJSONArray("list");
        int n = a.length();
        if (n < 30) throw new Exception("Too few candles for " + sym);
        PlanEngine.Series s = new PlanEngine.Series();
        s.o = new double[n];
        s.h = new double[n];
        s.l = new double[n];
        s.c = new double[n];
        for (int i = 0; i < n; i++) {
            JSONArray k = a.getJSONArray(n - 1 - i);
            s.o[i] = k.getDouble(1);
            s.h[i] = k.getDouble(2);
            s.l[i] = k.getDouble(3);
            s.c[i] = k.getDouble(4);
        }
        return s;
    }

    static JSONArray tickers() throws Exception {
        return pub("/v5/market/tickers", "category=spot").getJSONObject("result").getJSONArray("list");
    }

    static JSONObject instrument(String sym) throws Exception {
        return pub("/v5/market/instruments-info", "category=spot&symbol=" + sym).getJSONObject("result").getJSONArray("list").getJSONObject(0);
    }

    static double usdtBalance(Context c) throws Exception {
        JSONObject r = signed(c, "GET", "/v5/account/wallet-balance", "accountType=UNIFIED&coin=USDT", null).getJSONObject("result");
        JSONArray l = r.getJSONArray("list");
        if (l.length() == 0) return 0;
        JSONArray coins = l.getJSONObject(0).optJSONArray("coin");
        if (coins == null) return 0;
        for (int i = 0; i < coins.length(); i++) {
            JSONObject o = coins.getJSONObject(i);
            if ("USDT".equals(o.optString("coin"))) return Double.parseDouble(o.optString("walletBalance", "0").isEmpty() ? "0" : o.optString("walletBalance", "0"));
        }
        return 0;
    }

    private static String place(Context c, JSONObject o) throws Exception {
        return signed(c, "POST", "/v5/order/create", null, o.toString()).getJSONObject("result").getString("orderId");
    }

    static String marketBuyUsdt(Context c, String sym, double usdt) throws Exception {
        JSONObject o = new JSONObject();
        o.put("category", "spot").put("symbol", sym).put("side", "Buy").put("orderType", "Market")
            .put("qty", String.format(Locale.US, "%.2f", usdt)).put("marketUnit", "quoteCoin");
        return place(c, o);
    }

    static String marketSell(Context c, String sym, String qty) throws Exception {
        JSONObject o = new JSONObject();
        o.put("category", "spot").put("symbol", sym).put("side", "Sell").put("orderType", "Market").put("qty", qty).put("marketUnit", "baseCoin");
        return place(c, o);
    }

    static String limitSell(Context c, String sym, String qty, String price) throws Exception {
        JSONObject o = new JSONObject();
        o.put("category", "spot").put("symbol", sym).put("side", "Sell").put("orderType", "Limit").put("qty", qty).put("price", price).put("timeInForce", "GTC");
        return place(c, o);
    }

    static void cancel(Context c, String sym, String orderId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("category", "spot").put("symbol", sym).put("orderId", orderId);
        signed(c, "POST", "/v5/order/cancel", null, o.toString());
    }

    static JSONObject order(Context c, String sym, String orderId) throws Exception {
        JSONArray l = signed(c, "GET", "/v5/order/realtime", "category=spot&symbol=" + sym + "&orderId=" + orderId, null).getJSONObject("result").getJSONArray("list");
        return l.length() == 0 ? null : l.getJSONObject(0);
    }
}
