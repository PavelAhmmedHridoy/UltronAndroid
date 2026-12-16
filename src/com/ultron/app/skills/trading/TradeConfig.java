package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Trading settings. Default: built-in paper simulator, kill switch off, live money locked. */
final class TradeConfig {
    static final String PAPER = "paper", ALP_PAPER = "alpaca_paper", ALP_LIVE = "alpaca_live";

    private TradeConfig() {
    }

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ultron_trade", 0);
    }

    static String mode(Context c) {
        return p(c).getString("mode", PAPER);
    }

    static void setMode(Context c, String m) {
        p(c).edit().putString("mode", m).apply();
    }

    static boolean isLive(Context c) {
        return ALP_LIVE.equals(mode(c));
    }

    static String modeLabel(Context c) {
        String m = mode(c);
        if (ALP_LIVE.equals(m)) return "LIVE (real money)";
        if (ALP_PAPER.equals(m)) return "Alpaca paper";
        return "Paper (simulator)";
    }

    static String keyId(Context c) {
        return p(c).getString("key_id", "");
    }

    static String secret(Context c) {
        return p(c).getString("secret", "");
    }

    static void setKeys(Context c, String id, String sec) {
        p(c).edit().putString("key_id", id.trim()).putString("secret", sec.trim()).apply();
    }

    static double maxOrder(Context c) {
        try {
            return Double.parseDouble(p(c).getString("max_order", "500"));
        } catch (Exception e) {
            return 500;
        }
    }

    static int maxPerDay(Context c) {
        return p(c).getInt("max_day", 5);
    }

    static void setLimits(Context c, String maxOrder, int perDay) {
        p(c).edit().putString("max_order", maxOrder.trim()).putInt("max_day", perDay).apply();
    }

    static String watchlist(Context c) {
        return p(c).getString("watch", "AAPL,MSFT,NVDA");
    }

    static void setWatchlist(Context c, String w) {
        p(c).edit().putString("watch", w.trim()).apply();
    }

    static boolean killed(Context c) {
        return p(c).getBoolean("kill", false);
    }

    static void setKilled(Context c, boolean k) {
        p(c).edit().putBoolean("kill", k).apply();
    }

    static boolean liveOk(Context c) {
        return p(c).getBoolean("live_ok", false);
    }

    static void setLiveOk(Context c, boolean b) {
        p(c).edit().putBoolean("live_ok", b).apply();
    }
}
