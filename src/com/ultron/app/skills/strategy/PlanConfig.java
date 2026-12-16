package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Owner's capital plan. Defaults = the owner's own numbers; everything is editable in Trading plan > Settings. */
final class PlanConfig {
    static final double[] TERM = {0.20, 0.35, 0.45};
    static final String[] TERM_NAME = {"Short-term", "Middle-term", "Long-term"};
    static final String[] LAYER = {"Primary", "Backup", "Final reserve"};

    private PlanConfig() {
    }

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ultron_plan", 0);
    }

    static String str(Context c, String k, String def) {
        return p(c).getString(k, def);
    }

    static double num(Context c, String k, double def) {
        try {
            return Double.parseDouble(p(c).getString(k, String.valueOf(def)));
        } catch (Exception e) {
            return def;
        }
    }

    static void put(Context c, String k, String v) {
        p(c).edit().putString(k, v.trim()).apply();
    }

    static double capital(Context c) {
        return num(c, "capital", 1020.60);
    }

    static double assetAmount(Context c, boolean crypto) {
        double a = capital(c) * num(c, "crypto_pct", 50) / 100;
        return crypto ? a : capital(c) - a;
    }

    static double bucket(Context c, boolean crypto, int ti) {
        return assetAmount(c, crypto) * TERM[ti];
    }

    static double layerPct(Context c, int li) {
        double pr = num(c, "lay_p", 60), bk = num(c, "lay_b", 25);
        return li == 0 ? pr : (li == 1 ? bk : Math.max(0, 100 - pr - bk));
    }

    static double layer(Context c, boolean crypto, int ti, int li) {
        return bucket(c, crypto, ti) * layerPct(c, li) / 100;
    }

    static double fee(Context c) {
        return num(c, "fee_pct", 0.15) / 100;
    }

    static double risk(Context c) {
        return num(c, "risk_pct", 2) / 100;
    }

    static double minNet(Context c) {
        return num(c, "min_net", 1.0);
    }

    static double btcTarget(Context c) {
        return num(c, "btc_target", 161000);
    }

    static double btcQty(Context c) {
        return num(c, "btc_qty", 0);
    }

    private static List<String> list(String raw, int max, boolean crypto) {
        List<String> out = new ArrayList<String>();
        for (String s : raw.split("[,\\s]+")) {
            s = s.trim().toUpperCase(Locale.US);
            if (s.isEmpty() || out.contains(s) || out.size() >= max) continue;
            if (crypto ? s.matches("[A-Z0-9]{5,15}") : MarketData.validSymbol(s)) out.add(s);
        }
        return out;
    }

    static List<String> coins(Context c) {
        List<String> l = list(str(c, "coins", "BTCUSDT,ETHUSDT,SOLUSDT"), 6, true);
        l.remove("BTCUSDT");
        l.add(0, "BTCUSDT");
        return l;
    }

    static List<String> stocks(Context c) {
        return list(str(c, "stocks", ""), 4, false);
    }
}
