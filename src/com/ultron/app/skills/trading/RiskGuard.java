package com.ultron.app;

import android.content.Context;

/** Hard limits checked in code, not by the AI. Returns null when the order may go, else the reason it may not. */
final class RiskGuard {
    private RiskGuard() {
    }

    static String check(Context c, TradeOrder o) {
        if (TradeConfig.killed(c)) return "Kill switch is ON. Type \"trade resume\" or switch it off in Trading.";
        if (!MarketData.validSymbol(o.symbol)) return "Bad symbol.";
        if (o.qty <= 0 || o.price <= 0) return "Quantity or price is zero.";
        if (o.value() > TradeConfig.maxOrder(c)) {
            return "Order value $" + TradeOrder.fmt(o.value()) + " is above your max order $"
                + TradeOrder.fmt(TradeConfig.maxOrder(c)) + ".";
        }
        if (TradeStore.executedToday(c) >= TradeConfig.maxPerDay(c)) {
            return "Daily limit of " + TradeConfig.maxPerDay(c) + " orders reached.";
        }
        if (TradeConfig.isLive(c) && !TradeConfig.liveOk(c)) {
            return "Live mode is locked. Turn on \"I accept real-money risk\" in Trading > Settings.";
        }
        return null;
    }
}
