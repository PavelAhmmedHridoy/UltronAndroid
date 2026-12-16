package com.ultron.app;

/** Basic numbers computed on the phone, so the AI does not have to guess them. */
final class Indicators {
    private Indicators() {
    }

    static double sma(double[] c, int n) {
        if (c.length < n) return Double.NaN;
        double s = 0;
        for (int i = c.length - n; i < c.length; i++) s += c[i];
        return s / n;
    }

    static double rsi(double[] c, int n) {
        if (c.length <= n) return Double.NaN;
        double g = 0, l = 0;
        for (int i = c.length - n; i < c.length; i++) {
            double d = c[i] - c[i - 1];
            if (d > 0) g += d;
            else l -= d;
        }
        if (l == 0) return 100;
        return 100 - 100 / (1 + g / l);
    }

    static double pct(double[] c, int days) {
        if (c.length <= days) return Double.NaN;
        return (c[c.length - 1] / c[c.length - 1 - days] - 1) * 100;
    }
}
