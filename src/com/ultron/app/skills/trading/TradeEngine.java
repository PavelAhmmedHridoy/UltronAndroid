package com.ultron.app;

import android.content.Context;

import java.util.Locale;

/** The only place that turns a proposal into an order. Nothing is sent until approve() is called by the owner. */
final class TradeEngine {
    private TradeEngine() {
    }

    static String analyze(Context c, String sym) throws Exception {
        return queue(c, TradeAnalyst.propose(c, sym));
    }

    /** Owner typed "trade buy 3 AAPL": still only a proposal, still needs approval. */
    static String manual(Context c, String side, int qty, String sym) throws Exception {
        MarketData.Snap s = MarketData.get(sym);
        TradeOrder o = new TradeOrder();
        o.symbol = s.symbol;
        o.price = s.price;
        o.side = side;
        o.qty = qty;
        o.mode = TradeConfig.mode(c);
        o.reason = "Requested by you.";
        return queue(c, o);
    }

    private static String queue(Context c, TradeOrder o) {
        if (o.isHold()) {
            return "HOLD " + o.symbol + " @ " + TradeOrder.fmt(o.price) + "\n" + o.reason
                + (o.note.isEmpty() ? "" : "\n" + o.note);
        }
        String block = RiskGuard.check(c, o);
        if (block != null) {
            return "Blocked before it was queued: " + block + "\n(" + o.side + " " + o.qty + " " + o.symbol + ")";
        }
        TradeStore.add(c, o);
        return "Proposal " + o.line() + "\n" + o.reason + "\nNothing is traded until you approve. Tap Approve in "
            + "Trading, or type: trade approve " + o.id;
    }

    static String approve(Context c, long id) {
        TradeOrder o = TradeStore.find(c, id);
        if (o == null) return "No order #" + id + ".";
        if (!TradeOrder.PENDING.equals(o.status)) return "Order #" + id + " is already " + o.status + ".";
        try {
            o.price = MarketData.get(o.symbol).price;
        } catch (Exception e) {
            return "Could not refresh the price, so I did not trade. Try again.";
        }
        String block = RiskGuard.check(c, o);
        if (block != null) {
            o.status = TradeOrder.BLOCKED;
            o.note = block;
            TradeStore.update(c, o);
            return "Blocked: " + block;
        }
        o.mode = TradeConfig.mode(c);
        try {
            String res = TradeBroker.current(c).place(c, o);
            TradeStore.update(c, o);
            return "\u2713 " + res;
        } catch (Exception e) {
            o.status = TradeOrder.FAILED;
            o.note = String.valueOf(e.getMessage());
            TradeStore.update(c, o);
            return "Order failed: " + o.note;
        }
    }

    static String reject(Context c, long id) {
        TradeOrder o = TradeStore.find(c, id);
        if (o == null || !TradeOrder.PENDING.equals(o.status)) return "No pending order #" + id + ".";
        o.status = TradeOrder.REJECTED;
        TradeStore.update(c, o);
        return "Rejected #" + id + ".";
    }

    static String status(Context c) {
        String s;
        try {
            s = TradeBroker.current(c).summary(c);
        } catch (Exception e) {
            s = "Account: " + e.getMessage();
        }
        return s + "\nMode: " + TradeConfig.modeLabel(c) + " \u00B7 Kill switch " + (TradeConfig.killed(c) ? "ON" : "off")
            + "\nPending approvals: " + TradeStore.pending(c).size();
    }

    static String scan(Context c) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String raw : TradeConfig.watchlist(c).split("[,\\s]+")) {
            String sym = raw.trim().toUpperCase(Locale.US);
            if (sym.isEmpty() || n >= 5) continue;
            n++;
            try {
                sb.append(analyze(c, sym)).append("\n\n");
            } catch (Exception e) {
                sb.append(sym).append(": ").append(e.getMessage()).append("\n\n");
            }
        }
        return n == 0 ? "Your watchlist is empty. Add symbols in Trading > Settings." : sb.toString().trim();
    }

    static String setKill(Context c, boolean on) {
        TradeConfig.setKilled(c, on);
        return on ? "Kill switch ON. No order can be approved until you resume." : "Kill switch off. Trading is allowed again.";
    }
}
