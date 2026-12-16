package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Open positions, closed trades (never deleted, losses included) and the decision log. Ultron never places orders: you record what you did. */
final class PlanLedger {
    private PlanLedger() {
    }

    private static JSONArray arr(Context c, String k) {
        try {
            return new JSONArray(PlanConfig.str(c, k, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void save(Context c, String k, JSONArray a) {
        PlanConfig.p(c).edit().putString(k, a.toString()).apply();
    }

    static synchronized JSONArray open(Context c) {
        return arr(c, "pos");
    }

    static synchronized JSONArray closed(Context c) {
        return arr(c, "closed");
    }

    static synchronized JSONArray log(Context c) {
        return arr(c, "log");
    }

    static synchronized void log(Context c, String kind, String sym, String text) {
        try {
            JSONArray a = arr(c, "log");
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("k", kind);
            o.put("s", sym);
            o.put("x", text);
            a.put(o);
            if (a.length() > 600) {
                JSONArray b = new JSONArray();
                for (int i = a.length() - 600; i < a.length(); i++) b.put(a.get(i));
                a = b;
            }
            save(c, "log", a);
        } catch (Exception ignored) {
        }
    }

    static List<PlanEngine.Open> opensFor(Context c, String sym) {
        List<PlanEngine.Open> out = new ArrayList<PlanEngine.Open>();
        JSONArray a = open(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !sym.equals(o.optString("sym"))) continue;
            PlanEngine.Open p = new PlanEngine.Open();
            p.term = PlanEngine.TERMS[o.optInt("ti")];
            p.entry = o.optDouble("entry");
            p.stop = o.optDouble("stop");
            p.tp1 = o.optDouble("tp1");
            out.add(p);
        }
        return out;
    }

    static double used(Context c, boolean crypto, int ti, int li) {
        double s = 0;
        JSONArray a = open(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optBoolean("crypto") == crypto && o.optInt("ti") == ti && o.optInt("li") == li) s += o.optDouble("bdt");
        }
        return s;
    }

    static double deployed(Context c) {
        double s = 0;
        JSONArray a = open(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) s += o.optDouble("bdt");
        }
        return s;
    }

    /** Hard rules, checked in code. Returns null if the buy may be recorded, else why not. */
    static String gate(Context c, boolean crypto, int ti, int li, double bdt, boolean fresh, String typed) {
        if (bdt <= 0) return "Enter the amount you spent.";
        if (!fresh) return "The analysis is older than 15 minutes. Tap Analyse now and check it is still an ENTRY CANDIDATE.";
        double left = PlanConfig.layer(c, crypto, ti, li) - used(c, crypto, ti, li);
        if (bdt > left + 0.005) return PlanConfig.LAYER[li] + " capital left in this bucket is " + PlanEngine.bdt(Math.max(0, left)) + ".";
        if (li >= 1) {
            double pl = PlanConfig.layer(c, crypto, ti, 0) - used(c, crypto, ti, 0);
            if (pl > 1) return "Primary capital still has " + PlanEngine.bdt(pl) + " free. Backup and reserve are never used to average down.";
        }
        if (li == 2 && !"RESERVE".equals(typed.trim())) return "Using the final reserve needs you to type RESERVE.";
        return null;
    }

    static void add(Context c, String sym, boolean crypto, int ti, int li, double entry, double bdt, double stop, double tp1, double tp2) {
        try {
            JSONArray a = open(c);
            JSONObject o = new JSONObject();
            o.put("id", System.currentTimeMillis());
            o.put("sym", sym);
            o.put("crypto", crypto);
            o.put("ti", ti);
            o.put("li", li);
            o.put("entry", entry);
            o.put("bdt", bdt);
            o.put("stop", stop);
            o.put("tp1", tp1);
            o.put("tp2", tp2);
            a.put(o);
            save(c, "pos", a);
            log(c, "ENTRY", sym, PlanConfig.TERM_NAME[ti] + " buy " + PlanEngine.bdt(bdt) + " at " + PlanEngine.usd(entry) + " from "
                + PlanConfig.LAYER[li] + " capital. Stop " + PlanEngine.usd(stop) + ", target " + (tp1 > 0 ? PlanEngine.usd(tp1) : "none") + ".");
        } catch (Exception ignored) {
        }
    }

    static double unrealised(Context c, JSONObject o, double price) {
        return price <= 0 ? 0 : PlanEngine.net(o.optDouble("bdt"), o.optDouble("entry"), price, PlanConfig.fee(c));
    }

    /** Moves the position to the closed list with its real net result (fees on both sides). Losses are recorded exactly like wins. */
    static synchronized String close(Context c, long id, double exit) {
        try {
            JSONArray a = open(c), keep = new JSONArray();
            JSONObject hit = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optLong("id") == id) hit = o;
                else keep.put(o);
            }
            if (hit == null || exit <= 0) return "Position not found.";
            double pl = PlanEngine.net(hit.optDouble("bdt"), hit.optDouble("entry"), exit, PlanConfig.fee(c));
            hit.put("exit", exit);
            hit.put("pl", pl);
            hit.put("t2", System.currentTimeMillis());
            JSONArray cl = closed(c);
            cl.put(hit);
            save(c, "closed", cl);
            save(c, "pos", keep);
            String r = (pl >= 0 ? "PROFIT " : "LOSS ") + PlanEngine.bdt(Math.abs(pl)) + " after fees";
            log(c, "EXIT", hit.optString("sym"), PlanConfig.TERM_NAME[hit.optInt("ti")] + " sold at " + PlanEngine.usd(exit) + ". " + r + ".");
            return r;
        } catch (Exception e) {
            return "Could not close: " + e.getMessage();
        }
    }

    /** {net, trades, wins, losses, worst} over every closed trade. */
    static double[] stats(Context c) {
        double net = 0, w = 0, l = 0, worst = 0;
        JSONArray a = closed(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            double pl = o.optDouble("pl");
            net += pl;
            if (pl >= 0) w++;
            else l++;
            worst = Math.min(worst, pl);
        }
        return new double[]{net, a.length(), w, l, worst};
    }

    static String when(long t) {
        return new java.text.SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(new java.util.Date(t));
    }
}
