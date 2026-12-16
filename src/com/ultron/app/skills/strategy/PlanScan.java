package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Looks at EVERY spot USDT pair on Bybit in one call, keeps the liquid ones that pulled back, and passes the best few to the full engine. */
final class PlanScan {
    private static final int KEEP = 8;

    private PlanScan() {
    }

    static boolean on(Context c) {
        return !"0".equals(PlanConfig.str(c, "scan", "1"));
    }

    static void refresh(Context c) {
        if (!on(c) || System.currentTimeMillis() - PlanConfig.p(c).getLong("scan_t", 0) < 30 * 60 * 1000L) return;
        try {
            JSONArray a = BybitApi.tickers();
            final List<JSONObject> good = new ArrayList<JSONObject>();
            int total = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String s = o.optString("symbol");
                if (!s.endsWith("USDT")) continue;
                total++;
                String base = s.substring(0, s.length() - 4);
                if (base.endsWith("UP") || base.endsWith("DOWN") || base.endsWith("3L") || base.endsWith("3S") || base.length() < 2) continue;
                double turn = o.optDouble("turnover24h", 0), chg = o.optDouble("price24hPcnt", 0) * 100;
                if (turn < 2000000 || chg > 1.5 || chg < -12) continue;
                good.add(o);
            }
            Collections.sort(good, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject x, JSONObject y) {
                    return Double.compare(y.optDouble("turnover24h", 0), x.optDouble("turnover24h", 0));
                }
            });
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < good.size() && i < KEEP; i++) sb.append(i > 0 ? "," : "").append(good.get(i).optString("symbol"));
            PlanConfig.put(c, "scan_list", sb.toString());
            PlanConfig.put(c, "scan_info", total + " USDT pairs checked, " + good.size() + " liquid pullbacks, top " + Math.min(KEEP, good.size()) + " analysed in full");
            PlanConfig.p(c).edit().putLong("scan_t", System.currentTimeMillis()).apply();
        } catch (Exception e) {
            PlanConfig.put(c, "scan_info", "Scan failed: " + e.getMessage());
        }
    }

    static List<String> extra(Context c) {
        List<String> out = new ArrayList<String>();
        if (!on(c)) return out;
        List<String> pinned = PlanConfig.coins(c);
        for (String s : PlanConfig.str(c, "scan_list", "").split(",")) if (!s.isEmpty() && !pinned.contains(s)) out.add(s);
        return out;
    }

    static List<String> all(Context c) {
        List<String> l = new ArrayList<String>(PlanConfig.coins(c));
        l.addAll(extra(c));
        JSONArray op = PlanLedger.open(c); for (int i = 0; i < op.length(); i++) { JSONObject q = op.optJSONObject(i); if (q != null && q.optBoolean("crypto") && !l.contains(q.optString("sym"))) l.add(q.optString("sym")); }
        return l;
    }

    static List<String> interesting(Context c) {
        List<String> out = new ArrayList<String>();
        for (String s : extra(c)) {
            JSONObject o = PlanWatch.cached(c, s);
            JSONArray v = o == null ? null : o.optJSONArray("v");
            if (v == null) continue;
            for (int i = 0; i < v.length(); i++) {
                String k = v.optJSONObject(i).optString("cls");
                if (k.equals(PlanEngine.WATCH) || k.equals(PlanEngine.ENTRY) || k.equals(PlanEngine.EXIT)) {
                    out.add(s);
                    break;
                }
            }
        }
        return out;
    }
}
