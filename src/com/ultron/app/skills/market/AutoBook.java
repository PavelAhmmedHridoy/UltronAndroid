package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** What the auto trader bought (it only ever manages these), today's result, and a short event log. */
final class AutoBook {
    private AutoBook() {
    }

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    static synchronized void rollDay(Context c) {
        if (today().equals(TradeConfig.p(c).getString("a_day", ""))) return;
        TradeConfig.p(c).edit().putString("a_day", today()).putString("a_pl", "0").putBoolean("a_halt", false)
            .putString("a_traded", "[]").apply();
    }

    static synchronized JSONObject positions(Context c) {
        try {
            return new JSONObject(TradeConfig.p(c).getString("a_pos", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void save(Context c, JSONObject o) {
        TradeConfig.p(c).edit().putString("a_pos", o.toString()).apply();
    }

    static synchronized void add(Context c, String sym, int qty, double entry) {
        try {
            JSONObject o = positions(c);
            o.put(sym, new JSONObject().put("qty", qty).put("entry", entry).put("fails", 0));
            save(c, o);
        } catch (Exception ignored) {
        }
    }

    static synchronized void remove(Context c, String sym) {
        JSONObject o = positions(c);
        o.remove(sym);
        save(c, o);
    }

    /** Returns the new failure count for a position that could not be sold. */
    static synchronized int fail(Context c, String sym) {
        try {
            JSONObject o = positions(c);
            JSONObject p = o.optJSONObject(sym);
            if (p == null) return 0;
            int f = p.optInt("fails") + 1;
            p.put("fails", f);
            save(c, o);
            return f;
        } catch (Exception e) {
            return 0;
        }
    }

    static double pl(Context c) {
        try {
            return Double.parseDouble(TradeConfig.p(c).getString("a_pl", "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    static synchronized void addPl(Context c, double v) {
        TradeConfig.p(c).edit().putString("a_pl", String.valueOf(pl(c) + v)).apply();
    }

    static boolean halted(Context c) {
        return TradeConfig.p(c).getBoolean("a_halt", false);
    }

    static void halt(Context c) {
        TradeConfig.p(c).edit().putBoolean("a_halt", true).apply();
    }

    static boolean tradedToday(Context c, String sym) {
        return TradeConfig.p(c).getString("a_traded", "[]").contains("\"" + sym + "\"");
    }

    static synchronized void markTraded(Context c, String sym) {
        try {
            JSONArray a = new JSONArray(TradeConfig.p(c).getString("a_traded", "[]"));
            a.put(sym);
            TradeConfig.p(c).edit().putString("a_traded", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static synchronized void log(Context c, String msg) {
        try {
            JSONArray a = new JSONArray(TradeConfig.p(c).getString("a_log", "[]"));
            String line = new SimpleDateFormat("d MMM HH:mm", Locale.US).format(new Date()) + "  " + msg;
            if (a.length() > 0 && a.getString(a.length() - 1).endsWith(msg)) return;
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, a.length() - 14); i < a.length(); i++) out.put(a.getString(i));
            out.put(line);
            TradeConfig.p(c).edit().putString("a_log", out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static List<String> logLines(Context c) {
        List<String> l = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(TradeConfig.p(c).getString("a_log", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) l.add(a.getString(i));
        } catch (Exception ignored) {
        }
        return l;
    }
}
