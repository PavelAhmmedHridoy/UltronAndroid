package com.ultron.app;

import android.app.Activity;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Analyses the watchlists, caches the result, logs every change of decision and sends alerts. Runs on demand and inside MarketCycle. */
final class PlanWatch {
    private static final long GAP = 10 * 60 * 1000L;

    private PlanWatch() {
    }

    static boolean due(Context c, long gap) {
        return System.currentTimeMillis() - PlanConfig.p(c).getLong("last_run", 0) > gap;
    }

    static long lastRun(Context c) {
        return PlanConfig.p(c).getLong("last_run", 0);
    }

    static String lastError(Context c) {
        return PlanConfig.str(c, "last_err", "");
    }

    static JSONObject cached(Context c, String sym) {
        try {
            String s = PlanConfig.str(c, "cache_" + sym, "");
            return s.isEmpty() ? null : new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    static double price(Context c, String sym) {
        JSONObject o = cached(c, sym);
        return o == null ? 0 : o.optDouble("price");
    }

    static String ago(long t) {
        if (t == 0) return "never";
        long m = (System.currentTimeMillis() - t) / 60000;
        return m < 1 ? "just now" : (m < 60 ? m + " min ago" : (m / 60) + " h ago");
    }

    static void refreshAsync(final Activity a, final boolean force, final Runnable done) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    tick(a.getApplicationContext(), force);
                } catch (Throwable ignored) {
                }
                if (done != null) a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!a.isFinishing() && !a.isDestroyed()) done.run();
                    }
                });
            }
        }).start();
    }

    static synchronized String tick(Context c, boolean force) {
        if (!force && !due(c, GAP)) return "Analysed recently.";
        PlanConfig.p(c).edit().putLong("last_run", System.currentTimeMillis()).apply();
        int ok = 0, bad = 0;
        String err = "";
        PlanScan.refresh(c);
        for (String s : PlanScan.all(c)) {
            try {
                analyse(c, s, true);
                ok++;
                Thread.sleep(300);
            } catch (Exception e) {
                bad++;
                err = s + ": " + e.getMessage();
            }
        }
        for (String s : PlanConfig.stocks(c)) {
            try {
                analyse(c, s, false);
                ok++;
                Thread.sleep(500);
            } catch (Exception e) {
                bad++;
                err = s + ": " + e.getMessage();
            }
        }
        try { PlanAuto.step(c); } catch (Throwable t) { PlanLedger.log(c, "ERROR", "", "Auto: " + t.getMessage()); }
        PlanConfig.put(c, "last_err", err);
        return ok + " analysed" + (bad > 0 ? ", " + bad + " failed (" + err + ")" : "");
    }

    private static void alert(Context c, String sym, int ti, String title, String text) {
        WorkerNotify.post(c, 7800 + Math.abs((sym + ti).hashCode() % 90), title, text);
    }

    private static void analyse(Context c, String sym, boolean crypto) throws Exception {
        PlanEngine.Data d = PlanData.load(c, sym, crypto);
        PlanEngine.Params p = new PlanEngine.Params();
        p.fee = PlanConfig.fee(c);
        p.minNetPct = PlanConfig.minNet(c);
        p.btcTarget = PlanConfig.btcTarget(c);
        p.riskBdt = PlanConfig.risk(c) * PlanConfig.assetAmount(c, crypto);
        for (int i = 0; i < 3; i++) p.avail[i] = Math.max(0, PlanConfig.layer(c, crypto, i, 0) - PlanLedger.used(c, crypto, i, 0));
        PlanEngine.Verdict[] v = PlanEngine.analyze(d, p, PlanLedger.opensFor(c, sym));

        JSONObject e = new JSONObject();
        e.put("t", System.currentTimeMillis());
        e.put("price", d.price);
        e.put("fx", d.fx);
        e.put("crypto", crypto);
        e.put("trend", PlanEngine.trendLine(d));
        e.put("outlook", PlanEngine.outlook(d));
        JSONArray terms = new JSONArray();
        for (int i = 0; i < 3; i++) {
            JSONObject o = new JSONObject();
            o.put("cls", v[i].cls);
            o.put("text", PlanEngine.text(v[i], d.fx));
            o.put("entry", v[i].entry);
            o.put("stop", v[i].stop);
            o.put("tp1", v[i].tp1);
            o.put("tp2", v[i].tp2);
            o.put("spend", v[i].spend);
            terms.put(o);
            String key = "cls_" + sym + "_" + i;
            String prev = PlanConfig.str(c, key, "");
            if (!prev.equals(v[i].cls)) {
                String why = v[i].why.isEmpty() ? "" : v[i].why.get(0);
                PlanLedger.log(c, "DECISION", sym, PlanConfig.TERM_NAME[i] + ": " + (prev.isEmpty() ? "first look" : prev) + " \u2192 " + v[i].cls + ". " + why);
                if (v[i].cls.equals(PlanEngine.ENTRY) || v[i].cls.equals(PlanEngine.EXIT)) {
                    alert(c, sym, i, sym + " " + PlanConfig.TERM_NAME[i].toLowerCase(Locale.US) + ": " + v[i].cls, why + " Open Trading plan for the numbers. Nothing was bought or sold.");
                }
                PlanConfig.put(c, key, v[i].cls);
            }
        }
        e.put("v", terms);
        if (crypto && sym.startsWith("BTC")) guardBtc(c, d, e, p.btcTarget);
        PlanConfig.put(c, "cache_" + sym, e.toString());
    }

    /** Long-term BTC rule: at the target Ultron asks for approval; in a real downturn it asks you to review. It never sells. */
    private static void guardBtc(Context c, PlanEngine.Data d, JSONObject e, double target) throws Exception {
        long now = System.currentTimeMillis();
        if (d.price >= target && now - PlanConfig.p(c).getLong("g_target", 0) > 12 * 3600000L) {
            PlanConfig.p(c).edit().putLong("g_target", now).apply();
            String t = "BTC reached " + PlanEngine.usd(target) + ". Your approval is needed before any sale. Ultron will NOT sell on its own.";
            WorkerNotify.post(c, 7990, "BTC target reached", t);
            PlanLedger.log(c, "ALERT", "BTCUSDT", t);
        }
        String em = PlanEngine.emergency(d);
        e.put("emerg", em == null ? "" : em);
        if (em != null && now - PlanConfig.p(c).getLong("g_emerg", 0) > 24 * 3600000L) {
            PlanConfig.p(c).edit().putLong("g_emerg", now).apply();
            WorkerNotify.post(c, 7991, "BTC emergency review", em);
            PlanLedger.log(c, "ALERT", "BTCUSDT", "EMERGENCY REVIEW: " + em);
        }
    }
}
