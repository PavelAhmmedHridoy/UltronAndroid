package com.ultron.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Decision engine. Plain maths, no Android, no AI. Same inputs always give the same answer. */
final class PlanEngine {
    static final String WAIT = "WAIT", WATCH = "WATCH", ENTRY = "ENTRY CANDIDATE", EXIT = "EXIT REVIEW", NO = "NO TRADE";
    static final String[] TERMS = {"short", "mid", "long"};

    static final class Series {
        double[] o, h, l, c;

        int n() {
            return c.length;
        }
    }

    static final class Data {
        String sym;
        boolean crypto = true;
        Series h1, h4, d1, w1;
        double price, fx = 122;
    }

    static final class Params {
        double fee = 0.0015;
        double riskBdt = 10;
        double minNetPct = 1.0;
        double minRR = 1.5;
        double btcTarget = 161000;
        double[] avail = new double[3];
    }

    static final class Open {
        String term;
        double entry, stop, tp1;
    }

    static final class Verdict {
        String term, cls = WAIT, trendLine = "", limitIdea = "";
        double price, support, resistance, entry, stop, tp1, tp2, rr, spend, net, loss, breakEven;
        List<String> why = new ArrayList<String>();
    }

    private PlanEngine() {
    }

    static double net(double spend, double entry, double exit, double fee) {
        double inv = spend * (1 - fee);
        return inv * exit / entry * (1 - fee) - spend;
    }

    static double breakEven(double entry, double fee) {
        return entry / ((1 - fee) * (1 - fee));
    }

    static String trend(Series s) {
        if (s == null || s.n() < 50) return "NA";
        double c = s.c[s.n() - 1], a = Indicators.sma(s.c, 20), b = Indicators.sma(s.c, 50);
        if (c > a && a > b) return "UP";
        if (c < a && a < b) return "DOWN";
        return "SIDE";
    }

    static double atr(Series s, int k) {
        int n = s.n();
        double sum = 0;
        int cnt = 0;
        for (int i = Math.max(1, n - k); i < n; i++) {
            double tr = Math.max(s.h[i] - s.l[i], Math.max(Math.abs(s.h[i] - s.c[i - 1]), Math.abs(s.l[i] - s.c[i - 1])));
            sum += tr;
            cnt++;
        }
        return cnt == 0 ? 0 : sum / cnt;
    }

    static List<Double> pivots(Series s, boolean low, int k, int lookback) {
        List<Double> out = new ArrayList<Double>();
        int n = s.n();
        for (int i = Math.max(k, n - lookback); i < n - k; i++) {
            boolean ok = true;
            for (int j = i - k; j <= i + k && ok; j++) {
                if (j == i) continue;
                if (low ? s.l[j] < s.l[i] : s.h[j] > s.h[i]) ok = false;
            }
            if (ok) out.add(low ? s.l[i] : s.h[i]);
        }
        return out;
    }

    static double support(Series s, double price) {
        double best = Double.NaN;
        for (double p : pivots(s, true, 3, 150)) if (p < price * 0.9995 && (Double.isNaN(best) || p > best)) best = p;
        if (!Double.isNaN(best)) return best;
        double min = Double.MAX_VALUE;
        for (int i = Math.max(0, s.n() - 50); i < s.n(); i++) min = Math.min(min, s.l[i]);
        return min < price ? min : price * 0.97;
    }

    static List<Double> resistances(Series s, double price) {
        List<Double> r = new ArrayList<Double>();
        for (double p : pivots(s, false, 3, 150)) if (p > price * 1.0005) r.add(p);
        Collections.sort(r);
        List<Double> d = new ArrayList<Double>();
        for (double p : r) if (d.isEmpty() || p > d.get(d.size() - 1) * 1.005) d.add(p);
        if (d.isEmpty()) {
            double max = 0;
            for (int i = Math.max(0, s.n() - 100); i < s.n(); i++) max = Math.max(max, s.h[i]);
            d.add(max > price ? max : price * 1.05);
        }
        return d;
    }

    private static double[] upTo(double[] c, int endExclusive) {
        double[] r = new double[endExclusive];
        System.arraycopy(c, 0, r, 0, endExclusive);
        return r;
    }

    static boolean confirmed(Series cs, double support, double atrL) {
        int n = cs.n(), i = n - 2;
        if (n < 25) return false;
        boolean bull = cs.c[i] > cs.o[i];
        boolean reclaim = cs.c[i] > cs.h[i - 1];
        double low5 = cs.l[i];
        for (int j = i - 4; j < i; j++) low5 = Math.min(low5, cs.l[j]);
        boolean touched = low5 <= support + 0.5 * atrL;
        double r1 = Indicators.rsi(upTo(cs.c, i + 1), 14), r0 = Indicators.rsi(upTo(cs.c, i), 14);
        return bull && reclaim && touched && cs.c[i] > support && r1 > r0 && r1 < 65;
    }

    static String trendLine(Data d) {
        return "1H " + trend(d.h1) + " \u00B7 4H " + trend(d.h4) + " \u00B7 1D " + trend(d.d1) + " \u00B7 1W " + trend(d.w1);
    }

    static String outlook(Data d) {
        Series s = d.d1;
        if (s == null || s.n() < 20) return "No outlook (not enough data).";
        int score = 0;
        for (String t : new String[]{trend(d.h4), trend(d.d1), trend(d.w1)}) score += t.equals("UP") ? 1 : (t.equals("DOWN") ? -1 : 0);
        double a = atr(s, 14) * 0.9;
        double bias = score >= 2 ? a * 0.2 : (score <= -2 ? -a * 0.2 : 0);
        return "Next 24h guess: " + usd(d.price - a + bias) + " to " + usd(d.price + a + bias) + ", lean "
            + (score >= 2 ? "UP" : (score <= -2 ? "DOWN" : "SIDEWAYS")) + ". An estimate, not a promise.";
    }

    static String emergency(Data d) {
        if (d.d1 == null || d.w1 == null || d.d1.n() < 90) return null;
        double max = 0;
        for (int i = d.d1.n() - 90; i < d.d1.n(); i++) max = Math.max(max, d.d1.h[i]);
        if (trend(d.w1).equals("DOWN") && trend(d.d1).equals("DOWN") && d.price < 0.75 * max) {
            return "1W and 1D are both in a downtrend and price is " + String.format(Locale.US, "%.0f", (1 - d.price / max) * 100)
                + "% below the 90-day high. Review the investment thesis yourself. Ultron will not sell.";
        }
        return null;
    }

    static Verdict[] analyze(Data d, Params p, List<Open> opens) {
        Verdict[] out = new Verdict[3];
        for (int i = 0; i < 3; i++) out[i] = one(d, p, opens, i);
        return out;
    }

    private static Open openFor(List<Open> opens, String term) {
        if (opens != null) for (Open o : opens) if (term.equals(o.term)) return o;
        return null;
    }

    private static Verdict one(Data d, Params p, List<Open> opens, int ti) {
        String term = TERMS[ti];
        Verdict v = new Verdict();
        v.term = term;
        v.price = d.price;
        v.trendLine = trendLine(d);
        boolean btc = d.sym != null && d.sym.toUpperCase(Locale.US).startsWith("BTC");

        Series lv = ti == 0 ? d.h4 : (ti == 1 ? d.d1 : (d.w1 != null && d.w1.n() >= 40 ? d.w1 : d.d1));
        Series cs = ti == 0 ? d.h1 : (ti == 1 ? (d.h4 != null ? d.h4 : d.d1) : d.d1);
        if (lv == null || cs == null || lv.n() < 50) {
            v.cls = NO;
            v.why.add(ti == 0 ? "Short-term needs 1H/4H candles; this symbol only has daily data." : "Not enough price history.");
            return v;
        }
        String t1 = trend(d.h4), t2 = trend(d.d1), t3 = trend(d.w1);

        Open op = openFor(opens, term);
        if (op != null) return manage(d, p, v, op, ti, btc, t2, t3, lv);

        double a = atr(lv, 14);
        double sup = support(lv, d.price);
        List<Double> res = resistances(lv, d.price);
        v.support = sup;
        v.resistance = res.get(0);
        double dist = d.price - sup;
        boolean against = ti == 0 ? (t1.equals("DOWN") || t2.equals("DOWN")) : (ti == 1 ? (t2.equals("DOWN") || t3.equals("DOWN")) : t3.equals("DOWN"));
        v.limitIdea = "Limit idea: buy near " + usd(sup + 0.25 * a) + " (just above support " + usd(sup) + "), not at the current price.";
        if (against) {
            v.cls = NO;
            v.why.add("Higher timeframe trend is DOWN (" + v.trendLine + "). Not buying against it.");
            return v;
        }
        double rsiC = Indicators.rsi(cs.c, 14);
        if (rsiC > 72 || dist > 7 * a) {
            v.cls = WAIT;
            v.why.add(rsiC > 72 ? "RSI is " + String.format(Locale.US, "%.0f", rsiC) + " (overheated). No chasing, no FOMO."
                : "Price is " + String.format(Locale.US, "%.1f", dist / d.price * 100) + "% above support, far from a safe entry. No chasing, no FOMO.");
            return v;
        }
        double nearK = ti == 2 ? 3.0 : 2.5;
        if (dist > 5 * a) {
            v.cls = WAIT;
            v.why.add("Price is mid-range, " + String.format(Locale.US, "%.1f", dist / d.price * 100) + "% above support. Waiting for a pullback.");
            return v;
        }
        if (dist > nearK * a) {
            v.cls = WATCH;
            v.why.add("Approaching support " + usd(sup) + ". Watching for a confirmed bounce.");
            return v;
        }
        if (!confirmed(cs, sup, a)) {
            v.cls = WATCH;
            v.why.add("At support " + usd(sup) + " but no confirmed bounce yet (needs a closed bullish candle above the previous high with RSI rising).");
            return v;
        }

        v.entry = d.price;
        v.stop = sup - (ti == 2 ? 1.0 : 0.5) * a;
        double stopDist = (v.entry - v.stop) / v.entry;
        v.breakEven = breakEven(v.entry, p.fee);
        double avail = p.avail[ti];
        if (avail <= 0) {
            v.cls = NO;
            v.why.add("No free primary capital in the " + term + "-term bucket. Backup and final reserve stay locked and need fresh analysis and your approval.");
            return v;
        }
        if (ti == 2) {
            v.spend = avail * 0.25;
            if (btc) v.tp1 = p.btcTarget;
            v.cls = ENTRY;
            v.why.add("Long-term accumulation in one tranche (25% of free long-term primary). No short-term profit target; no stop-loss selling on dips.");
            v.why.add(btc ? "Long-term BTC is held until " + usd(p.btcTarget) + ". Selling needs your approval." : "Hold. Review only if the weekly trend breaks.");
            v.why.add("Invalidation: weekly close below " + usd(v.stop) + " triggers a review, not an automatic sale.");
            return v;
        }
        double req = v.entry * (1 + (p.minNetPct + 200 * p.fee) / 100);
        for (double r : res) {
            if (r * 0.998 >= req && v.tp1 == 0) v.tp1 = r * 0.998;
            else if (v.tp1 > 0 && v.tp2 == 0) v.tp2 = r * 0.998;
        }
        if (v.tp1 == 0) {
            v.cls = NO;
            v.why.add("No resistance far enough above to pay fees plus " + String.format(Locale.US, "%.1f", p.minNetPct) + "% net profit (needs " + usd(req) + ").");
            return v;
        }
        v.spend = Math.min(avail, p.riskBdt / (stopDist + 2 * p.fee));
        v.net = net(v.spend, v.entry, v.tp1, p.fee);
        v.loss = -net(v.spend, v.entry, v.stop, p.fee);
        v.rr = v.loss <= 0 ? 0 : v.net / v.loss;
        double netPct = v.net / v.spend * 100;
        if (netPct < p.minNetPct) {
            v.cls = NO;
            v.why.add("Net profit after fees would be only " + String.format(Locale.US, "%.2f", netPct) + "% (need " + String.format(Locale.US, "%.1f", p.minNetPct) + "%).");
        } else if (v.rr < p.minRR) {
            v.cls = NO;
            v.why.add("Risk/reward after fees is " + String.format(Locale.US, "%.2f", v.rr) + ", below the minimum " + String.format(Locale.US, "%.1f", p.minRR) + ".");
        } else {
            v.cls = ENTRY;
            v.why.add("Confirmed bounce off support " + usd(sup) + ", higher timeframes not down, risk/reward OK after fees.");
        }
        if (v.spend / d.fx < 5) v.why.add("Order is about $" + String.format(Locale.US, "%.2f", v.spend / d.fx) + ", below the usual $5 exchange minimum. Your exchange may refuse it.");
        return v;
    }

    private static Verdict manage(Data d, Params p, Verdict v, Open op, int ti, boolean btc, String t2, String t3, Series lv) {
        v.entry = op.entry;
        v.stop = op.stop;
        v.tp1 = op.tp1;
        v.support = support(lv, d.price);
        v.cls = WATCH;
        v.why.add("Position open since " + usd(op.entry) + ". Holding.");
        if (ti == 2) {
            if (btc && d.price >= p.btcTarget) {
                v.cls = EXIT;
                v.why.add("BTC reached " + usd(p.btcTarget) + ". Your approval is required before any sale. Ultron will not sell.");
            } else if (!btc && d.price <= op.stop && t3.equals("DOWN")) {
                v.cls = EXIT;
                v.why.add("Weekly invalidation hit and the weekly trend is DOWN. Review the thesis.");
            }
            return v;
        }
        if (d.price <= op.stop) {
            v.cls = EXIT;
            v.why.add("Price is at or below the stop " + usd(op.stop) + ". The idea is invalid. Review the exit.");
        } else if (op.tp1 > 0 && d.price >= op.tp1) {
            double n = net(1000, op.entry, d.price, p.fee);
            if (ti == 1 && t2.equals("UP") && !trend(d.h4).equals("DOWN")) {
                v.why.add("Target " + usd(op.tp1) + " reached but the trend is intact: keep exposure and raise your stop to break-even (" + usd(breakEven(op.entry, p.fee)) + ").");
            } else {
                v.cls = EXIT;
                v.why.add("Target " + usd(op.tp1) + " reached. Net result after fees is about " + String.format(Locale.US, "%+.2f", n / 10) + "%. Review taking profit.");
            }
        } else if (ti == 1 && t2.equals("DOWN")) {
            v.cls = EXIT;
            v.why.add("Daily trend turned DOWN: the mid-term thesis changed. Reassess.");
        }
        return v;
    }

    static String usd(double x) {
        if (x >= 100) return String.format(Locale.US, "$%,.0f", x);
        if (x >= 1) return String.format(Locale.US, "$%.2f", x);
        return String.format(Locale.US, "$%.4f", x);
    }

    static String bdt(double x) {
        return "\u09F3" + String.format(Locale.US, "%,.2f", x);
    }

    static String text(Verdict v, double fx) {
        StringBuilder b = new StringBuilder();
        b.append("Support ").append(v.support > 0 ? usd(v.support) : "-").append("  \u00B7  Resistance ").append(v.resistance > 0 ? usd(v.resistance) : "-").append('\n');
        if (v.entry > 0) {
            b.append("Entry ").append(usd(v.entry)).append("  Stop ").append(usd(v.stop));
            if (v.tp1 > 0) b.append("  TP1 ").append(usd(v.tp1));
            if (v.tp2 > 0) b.append("  TP2 ").append(usd(v.tp2));
            b.append('\n');
        }
        if (v.spend > 0 && v.tp1 > 0 && v.net != 0) {
            b.append("Spend ").append(bdt(v.spend)).append(" \u2192 net profit ").append(bdt(v.net)).append(" / max loss ").append(bdt(v.loss))
                .append("  (R/R ").append(String.format(Locale.US, "%.2f", v.rr)).append(", fees included, break-even ").append(usd(v.breakEven)).append(")\n");
        } else if (v.spend > 0) {
            b.append("Tranche ").append(bdt(v.spend)).append(" (fees on both sides ~").append(bdt(v.spend * 0.003)).append(")\n");
        }
        for (String w : v.why) b.append("\u2022 ").append(w).append('\n');
        if (!v.limitIdea.isEmpty() && !v.cls.equals(ENTRY) && !v.cls.equals(EXIT) && !v.cls.equals(NO)) b.append(v.limitIdea).append('\n');
        return b.toString().trim();
    }
}
