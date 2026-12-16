package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Order list saved on the phone (last 100). */
final class TradeStore {
    private static final int MAX = 100;

    private TradeStore() {
    }

    static synchronized List<TradeOrder> all(Context c) {
        List<TradeOrder> out = new ArrayList<TradeOrder>();
        try {
            JSONArray a = new JSONArray(TradeConfig.p(c).getString("orders", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(TradeOrder.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void save(Context c, List<TradeOrder> l) {
        JSONArray a = new JSONArray();
        for (int i = Math.max(0, l.size() - MAX); i < l.size(); i++) {
            try {
                a.put(l.get(i).toJson());
            } catch (Exception ignored) {
            }
        }
        TradeConfig.p(c).edit().putString("orders", a.toString()).apply();
    }

    static synchronized TradeOrder add(Context c, TradeOrder o) {
        List<TradeOrder> l = all(c);
        long id = 1;
        for (TradeOrder x : l) if (x.id >= id) id = x.id + 1;
        o.id = id;
        o.time = System.currentTimeMillis();
        l.add(o);
        save(c, l);
        return o;
    }

    static synchronized void update(Context c, TradeOrder o) {
        List<TradeOrder> l = all(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id == o.id) l.set(i, o);
        save(c, l);
    }

    static TradeOrder find(Context c, long id) {
        for (TradeOrder o : all(c)) if (o.id == id) return o;
        return null;
    }

    static List<TradeOrder> pending(Context c) {
        List<TradeOrder> out = new ArrayList<TradeOrder>();
        for (TradeOrder o : all(c)) if (TradeOrder.PENDING.equals(o.status)) out.add(o);
        return out;
    }

    /** Orders that reached the broker today (used by the daily limit). */
    static int executedToday(Context c) {
        Calendar d = Calendar.getInstance();
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        long start = d.getTimeInMillis();
        int n = 0;
        for (TradeOrder o : all(c)) {
            boolean done = TradeOrder.FILLED.equals(o.status) || TradeOrder.SENT.equals(o.status);
            if (done && o.time >= start) n++;
        }
        return n;
    }
}
