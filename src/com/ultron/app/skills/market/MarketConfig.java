package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Market watch and auto-trade settings. Everything starts OFF. Saved with the trading prefs. */
final class MarketConfig {
    private MarketConfig() {
    }

    private static SharedPreferences p(Context c) {
        return TradeConfig.p(c);
    }

    private static double num(Context c, String k, double def) {
        try {
            return Double.parseDouble(p(c).getString(k, String.valueOf(def)));
        } catch (Exception e) {
            return def;
        }
    }

    static boolean watchOn(Context c) {
        return p(c).getBoolean("m_watch", false);
    }

    static void setWatch(Context c, boolean v) {
        p(c).edit().putBoolean("m_watch", v).apply();
    }

    static boolean alertsOn(Context c) {
        return p(c).getBoolean("m_alerts", true);
    }

    static void setAlerts(Context c, boolean v) {
        p(c).edit().putBoolean("m_alerts", v).apply();
    }

    static boolean autoOn(Context c) {
        return p(c).getBoolean("m_auto", false);
    }

    static void setAuto(Context c, boolean v) {
        p(c).edit().putBoolean("m_auto", v).apply();
    }

    static boolean autoLiveOk(Context c) {
        return p(c).getBoolean("m_auto_live", false);
    }

    static void setAutoLive(Context c, boolean v) {
        p(c).edit().putBoolean("m_auto_live", v).apply();
    }

    static double stopPct(Context c) {
        return num(c, "m_stop", 3);
    }

    static double takePct(Context c) {
        return num(c, "m_take", 6);
    }

    static int maxOpen(Context c) {
        return (int) num(c, "m_open", 3);
    }

    static double dailyLoss(Context c) {
        return num(c, "m_loss", 50);
    }

    static double perTrade(Context c) {
        return num(c, "m_per", 200);
    }

    static int everyMin(Context c) {
        return (int) num(c, "m_every", 15);
    }

    static double alertPct(Context c) {
        return num(c, "m_alert", 3);
    }

    private static String clamp(String s, double def, double lo, double hi) {
        double v;
        try {
            v = Double.parseDouble(s.trim());
        } catch (Exception e) {
            v = def;
        }
        return String.valueOf(Math.max(lo, Math.min(hi, v)));
    }

    static void setRules(Context c, String stop, String take, String open, String loss, String per, String every,
                         String alert) {
        p(c).edit().putString("m_stop", clamp(stop, 3, 0.5, 20)).putString("m_take", clamp(take, 6, 1, 50))
            .putString("m_open", clamp(open, 3, 1, 10)).putString("m_loss", clamp(loss, 50, 1, 1000000))
            .putString("m_per", clamp(per, 200, 1, 1000000)).putString("m_every", clamp(every, 15, 5, 240))
            .putString("m_alert", clamp(alert, 3, 0.5, 20)).apply();
    }
}
