package com.ultron.app;

import android.content.Context;

/** A place where orders go: the built-in simulator, or Alpaca (paper or live). */
abstract class TradeBroker {
    abstract String name();

    abstract String summary(Context c) throws Exception;

    /** Sends the order and sets o.status (FILLED or SENT). Throws if it fails. */
    abstract String place(Context c, TradeOrder o) throws Exception;

    static TradeBroker current(Context c) {
        String m = TradeConfig.mode(c);
        if (TradeConfig.ALP_LIVE.equals(m)) return new AlpacaBroker(true);
        if (TradeConfig.ALP_PAPER.equals(m)) return new AlpacaBroker(false);
        return new PaperBroker();
    }
}
