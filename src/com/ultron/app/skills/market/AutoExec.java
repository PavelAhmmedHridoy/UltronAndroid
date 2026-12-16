package com.ultron.app;

import android.content.Context;

/** Sends one automatic order through the broker with hard guards. Returns null on success, else the reason. */
final class AutoExec {
    private AutoExec() {
    }

    private static String guard(Context c, TradeOrder o, boolean exit) {
        if (TradeConfig.killed(c)) return "Kill switch is ON";
        if (!MarketData.validSymbol(o.symbol) || o.qty <= 0 || o.price <= 0) return "Bad order";
        if (TradeConfig.isLive(c) && !(TradeConfig.liveOk(c) && MarketConfig.autoLiveOk(c))) {
            return "Auto-trade on live money is not enabled";
        }
        if (exit) return null;
        if (o.value() > TradeConfig.maxOrder(c)) return "Above your max order value";
        if (TradeStore.executedToday(c) >= TradeConfig.maxPerDay(c)) return "Daily order limit reached";
        return null;
    }

    static String run(Context c, String side, int qty, String sym, double price, String reason, boolean exit) {
        TradeOrder o = new TradeOrder();
        o.symbol = sym;
        o.side = side;
        o.qty = qty;
        o.price = price;
        o.mode = TradeConfig.mode(c);
        o.reason = "AUTO: " + reason;
        String block = guard(c, o, exit);
        if (block != null) return block;
        try {
            TradeBroker.current(c).place(c, o);
            TradeStore.add(c, o);
            return null;
        } catch (Exception e) {
            o.status = TradeOrder.FAILED;
            o.note = String.valueOf(e.getMessage());
            TradeStore.add(c, o);
            return o.note;
        }
    }
}
