package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Automatic trading on the Bybit DEMO account. Runs after each analysis. Only short and mid-term ENTRY CANDIDATES from the engine are bought.
 * Long-term (and so long-term BTC) is never touched. Limits: 3 buys a day, 3 open at once, 6 hours pause after any loss.
 * Exits: short-term gets a resting limit sell at the target; stop-loss and EXIT REVIEW are checked every cycle (not a server-side stop).
 */
final class PlanAuto {
    private static final int MAX_DAY = 3, MAX_OPEN = 3;

    private PlanAuto() {
    }

    static boolean on(Context c) {
        return "1".equals(PlanConfig.str(c, "auto", "0")) && BybitApi.hasKeys(c);
    }

    private static JSONObject map(Context c) {
        try {
            return new JSONObject(PlanConfig.str(c, "auto_pos", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void saveMap(Context c, JSONObject m) {
        PlanConfig.put(c, "auto_pos", m.toString());
    }

    private static void say(Context c, String sym, String title, String text) {
        PlanLedger.log(c, "AUTO", sym, text);
        WorkerNotify.post(c, 7992, title, text);
    }

    static synchronized void step(Context c) throws Exception {
        if (!on(c)) return;
        exits(c);
        entries(c);
    }

    private static String cls(Context c, String sym, int ti) {
        JSONObject o = PlanWatch.cached(c, sym);
        JSONArray v = o == null ? null : o.optJSONArray("v");
        return v == null || v.optJSONObject(ti) == null ? "" : v.optJSONObject(ti).optString("cls");
    }

    private static double fill(Context c, String sym, String oid, double fallback) {
        for (int i = 0; i < 3; i++) {
            try {
                Thread.sleep(800);
                JSONObject od = BybitApi.order(c, sym, oid);
                if (od != null && od.optDouble("avgPrice", 0) > 0) return od.optDouble("avgPrice");
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    private static void exits(Context c) throws Exception {
        JSONObject map = map(c);
        JSONArray pos = PlanLedger.open(c);
        for (int i = 0; i < pos.length(); i++) {
            JSONObject o = pos.optJSONObject(i);
            if (o == null) continue;
            String id = String.valueOf(o.optLong("id"));
            JSONObject m = map.optJSONObject(id);
            if (m == null) continue;
            String sym = o.optString("sym");
            int ti = o.optInt("ti");
            double price = PlanWatch.price(c, sym);
            if (price <= 0) continue;
            String tp = m.optString("tp");
            boolean done = false;
            double exit = 0;
            String why = "";
            try {
                if (!tp.isEmpty()) {
                    JSONObject od = BybitApi.order(c, sym, tp);
                    if (od != null && "Filled".equals(od.optString("orderStatus")) && od.optDouble("avgPrice", 0) > 0) {
                        exit = od.optDouble("avgPrice");
                        why = "target filled";
                        done = true;
                    }
                }
                if (!done) {
                    boolean stop = price <= o.optDouble("stop");
                    if (stop || PlanEngine.EXIT.equals(cls(c, sym, ti))) {
                        if (!tp.isEmpty()) {
                            try {
                                BybitApi.cancel(c, sym, tp);
                            } catch (Exception ignored) {
                            }
                        }
                        String oid = BybitApi.marketSell(c, sym, m.optString("qty"));
                        exit = fill(c, sym, oid, price);
                        why = stop ? "stop-loss hit" : "engine says EXIT REVIEW";
                        done = true;
                    }
                }
            } catch (Exception e) {
                PlanLedger.log(c, "ERROR", sym, "Auto exit failed: " + e.getMessage());
            }
            if (done) {
                String r = PlanLedger.close(c, o.optLong("id"), exit);
                map.remove(id);
                saveMap(c, map);
                say(c, sym, "Auto sell " + sym, "Demo " + PlanConfig.TERM_NAME[ti].toLowerCase(Locale.US) + " sold (" + why + ") at " + PlanEngine.usd(exit) + ". " + r + ".");
                if (r.startsWith("LOSS")) {
                    PlanConfig.p(c).edit().putLong("auto_cool", System.currentTimeMillis() + 6 * 3600000L).apply();
                    PlanLedger.log(c, "AUTO", sym, "Loss recorded. No new auto entries for 6 hours (no revenge trading).");
                }
            }
        }
    }

    private static void entries(Context c) throws Exception {
        long now = System.currentTimeMillis();
        if (now < PlanConfig.p(c).getLong("auto_cool", 0)) return;
        JSONObject map = map(c);
        if (map.length() >= MAX_OPEN) return;
        String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        int n = day.equals(PlanConfig.str(c, "auto_day", "")) ? (int) PlanConfig.num(c, "auto_n", 0) : 0;
        if (n >= MAX_DAY) return;
        for (String sym : PlanScan.all(c)) {
            JSONObject e = PlanWatch.cached(c, sym);
            if (e == null || now - e.optLong("t") > 15 * 60 * 1000L) continue;
            JSONArray v = e.optJSONArray("v");
            if (v == null) continue;
            for (int ti = 0; ti < 2; ti++) {
                JSONObject x = v.optJSONObject(ti);
                if (x == null || !PlanEngine.ENTRY.equals(x.optString("cls")) || x.optDouble("spend") <= 0) continue;
                if (buy(c, sym, ti, x, e.optDouble("fx", 122), map)) {
                    PlanConfig.put(c, "auto_day", day);
                    PlanConfig.put(c, "auto_n", String.valueOf(n + 1));
                }
                return;
            }
        }
    }

    private static boolean buy(Context c, String sym, int ti, JSONObject x, double fx, JSONObject map) throws Exception {
        try {
            JSONObject ins = BybitApi.instrument(sym);
            JSONObject lot = ins.getJSONObject("lotSizeFilter");
            double plan = x.optDouble("spend") / fx;
            double floor = Math.max(PlanConfig.num(c, "auto_min_usd", 6), lot.optDouble("minOrderAmt", 5) * 1.05);
            double usd = Math.max(plan, floor);
            if (BybitApi.usdtBalance(c) < usd * 1.02) {
                PlanLedger.log(c, "AUTO", sym, "Skipped: not enough demo USDT for $" + String.format(Locale.US, "%.2f", usd) + ".");
                return false;
            }
            String oid = BybitApi.marketBuyUsdt(c, sym, usd);
            JSONObject od = null;
            for (int i = 0; i < 4; i++) {
                Thread.sleep(800);
                od = BybitApi.order(c, sym, oid);
                if (od != null && "Filled".equals(od.optString("orderStatus"))) break;
            }
            if (od == null || !"Filled".equals(od.optString("orderStatus"))) {
                PlanLedger.log(c, "ERROR", sym, "Buy sent but not confirmed filled (" + (od == null ? "unknown" : od.optString("orderStatus")) + "). Check Bybit; nothing recorded.");
                return false;
            }
            double avg = od.optDouble("avgPrice"), got = od.optDouble("cumExecQty");
            String qty = BybitApi.floorTo(got * 0.998, lot.optString("basePrecision", "0.000001"));
            PlanLedger.add(c, sym, true, ti, 0, avg, usd * fx, x.optDouble("stop"), x.optDouble("tp1"), x.optDouble("tp2"));
            JSONArray pos = PlanLedger.open(c);
            String id = String.valueOf(pos.getJSONObject(pos.length() - 1).optLong("id"));
            JSONObject m = new JSONObject();
            m.put("qty", qty);
            m.put("tp", "");
            if (ti == 0 && x.optDouble("tp1") > 0) {
                try {
                    String tick = ins.getJSONObject("priceFilter").optString("tickSize", "0.01");
                    m.put("tp", BybitApi.limitSell(c, sym, qty, BybitApi.floorTo(x.optDouble("tp1"), tick)));
                } catch (Exception e) {
                    PlanLedger.log(c, "ERROR", sym, "Could not place the target sell: " + e.getMessage() + ". Stop-loss still watched.");
                }
            }
            map.put(id, m);
            saveMap(c, map);
            say(c, sym, "Auto buy " + sym, "Demo " + PlanConfig.TERM_NAME[ti].toLowerCase(Locale.US) + " buy $" + String.format(Locale.US, "%.2f", usd) + " at " + PlanEngine.usd(avg)
                + ". Stop " + PlanEngine.usd(x.optDouble("stop")) + ", target " + PlanEngine.usd(x.optDouble("tp1")) + "."
                + (usd > plan * 1.01 ? " Demo size raised from the plan's $" + String.format(Locale.US, "%.2f", plan) + " to the exchange minimum." : ""));
            return true;
        } catch (Exception e) {
            PlanLedger.log(c, "ERROR", sym, "Auto buy failed: " + e.getMessage());
            return false;
        }
    }
}
