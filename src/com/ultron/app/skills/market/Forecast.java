package com.ultron.app;

import java.util.Arrays;

/**
 * Trend outlook from price rules (moving averages, RSI, momentum) plus a volatility range for the next 5 days.
 * This is NOT a prediction. The hit rate shows how often the same rule was right on this stock's past year.
 */
final class Forecast {
    static final class Outlook {
        String dir = "SIDEWAYS";
        String conf = "LOW";
        int score;
        double price, rsi, ch1, ch5, lo, hi;
        int hit = -1;
        int n;
    }

    private Forecast() {
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static int score(double[] c) {
        int n = c.length;
        if (n < 51) return 0;
        double p = c[n - 1];
        double sc = (p > Indicators.sma(c, 20) ? 25 : -25) + (Indicators.sma(c, 20) > Indicators.sma(c, 50) ? 25 : -25);
        sc += clamp(Indicators.pct(c, 5) * 5, -25, 25);
        double r = Indicators.rsi(c, 14);
        if (r > 70) sc -= 15;
        else if (r < 30) sc += 15;
        sc += clamp(Indicators.pct(c, 20) * 1.5, -10, 10);
        return (int) Math.round(clamp(sc, -100, 100));
    }

    static String dir(int s) {
        return s >= 30 ? "UP" : (s <= -30 ? "DOWN" : "SIDEWAYS");
    }

    static String conf(int s) {
        int a = Math.abs(s);
        return a >= 60 ? "HIGH" : (a >= 30 ? "MEDIUM" : "LOW");
    }

    static Outlook of(MarketData.Snap s) {
        double[] c = s.closes;
        Outlook o = new Outlook();
        o.price = s.price;
        o.score = score(c);
        o.dir = dir(o.score);
        o.conf = conf(o.score);
        o.rsi = Indicators.rsi(c, 14);
        o.ch1 = Indicators.pct(c, 1);
        o.ch5 = Indicators.pct(c, 5);
        double sigma = dailySigma(c, 30) * Math.sqrt(5);
        o.lo = s.price * (1 - sigma);
        o.hi = s.price * (1 + sigma);
        int hits = 0, tot = 0;
        for (int i = 50; i + 5 < c.length; i++) {
            String d = dir(score(Arrays.copyOf(c, i + 1)));
            if ("SIDEWAYS".equals(d)) continue;
            tot++;
            double f = c[i + 5] / c[i] - 1;
            if (("UP".equals(d) && f > 0) || ("DOWN".equals(d) && f < 0)) hits++;
        }
        o.n = tot;
        o.hit = tot == 0 ? -1 : (int) Math.round(100.0 * hits / tot);
        return o;
    }

    private static double dailySigma(double[] c, int days) {
        int from = Math.max(1, c.length - days);
        int cnt = c.length - from;
        if (cnt < 2) return 0;
        double sum = 0;
        for (int i = from; i < c.length; i++) sum += c[i] / c[i - 1] - 1;
        double mean = sum / cnt, var = 0;
        for (int i = from; i < c.length; i++) {
            double d = c[i] / c[i - 1] - 1 - mean;
            var += d * d;
        }
        return Math.sqrt(var / (cnt - 1));
    }
}
