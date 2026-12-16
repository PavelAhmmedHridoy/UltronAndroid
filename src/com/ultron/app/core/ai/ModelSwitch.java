package com.ultron.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * When the selected model hits its limit (429 / 503 / 402):
 * 1. try the other models of the same provider that were tested as working (Settings > Models);
 * 2. when none is left, move to the next configured AI provider and try its tested models;
 * 3. keep going round the providers once. The one that answers stays selected.
 * If nothing works, the original provider and model are restored and the original error is thrown.
 */
final class ModelSwitch {
    private static final long COOLDOWN_MS = 30L * 60L * 1000L; // a model marked busy is tried again after 30 min

    private ModelSwitch() {
    }

    abstract static class Attempt {
        abstract String run(String model) throws Exception;
    }

    static boolean enabled(Context c) {
        return Store.p(c).getBoolean("auto_switch", true);
    }

    static void setEnabled(Context c, boolean v) {
        Store.p(c).edit().putBoolean("auto_switch", v).apply();
    }

    static boolean limited(int code) {
        return code == 429 || code == 503 || code == 402;
    }

    static String recover(Api.ApiException first, String current, Attempt at) throws Exception {
        Context c = Providers.appCtx();
        if (c == null || !enabled(c) || !limited(first.code)) throw first;
        String origProv = Providers.activeId(c);
        ArrayList<String> provsTried = new ArrayList<String>();
        String prov = origProv;
        String cur = current;
        try {
            while (true) {
                provsTried.add(prov);
                String r = tryProvider(c, prov, cur, at, current);
                if (r != null) return r;
                String nxt = Providers.step(c, 1, new ArrayList<String>());
                if (nxt == null || provsTried.contains(nxt)) break;
                Providers.activate(c, nxt);
                prov = nxt;
                cur = "";
            }
        } catch (Exception e) {
            restore(c, origProv, current);
            throw e;
        }
        restore(c, origProv, current);
        throw first;
    }

    private static void restore(Context c, String prov, String model) {
        Providers.activate(c, prov);
        Providers.setModel(c, prov, model);
    }

    /** Tries the tested models of the active provider. Returns the reply, or null when none worked. */
    private static String tryProvider(Context c, String prov, String cur, Attempt at, String firstModel) throws Exception {
        ArrayList<ModelStore.Item> items = ModelStore.load(c);
        if (!cur.isEmpty()) {
            mark(c, items, cur, ModelStore.BUSY, "\u26A0 Busy", "\u26A0 Limit reached while in use. Switched automatically.");
        }
        ArrayList<String> tried = new ArrayList<String>();
        if (!cur.isEmpty()) tried.add(cur);
        while (true) {
            String next = null;
            long now = System.currentTimeMillis();
            for (ModelStore.Item it : items) {
                if (tried.contains(it.name)) continue;
                if (it.state == ModelStore.GOOD || (it.state == ModelStore.BUSY && now - it.at > COOLDOWN_MS)) {
                    next = it.name;
                    break;
                }
            }
            if (next == null) return null;
            tried.add(next);
            Providers.setModel(c, prov, next);
            try {
                String r = at.run(next);
                toast(c, "Limit reached on " + firstModel + ". Now using " + Providers.label(prov) + " / " + next);
                return r;
            } catch (Api.ApiException e) {
                if (limited(e.code)) {
                    mark(c, items, next, ModelStore.BUSY, "\u26A0 Busy", "\u26A0 Limit reached while in use.");
                } else if (e.code == 404) {
                    mark(c, items, next, ModelStore.BAD, "\u2717 Unavailable", "\u2717 Model not found.");
                } else if (e.code == 401 || e.code == 403) {
                    return null; // this provider's key is rejected, go to the next provider
                }
            }
        }
    }

    private static void mark(Context c, ArrayList<ModelStore.Item> items, String name, int state, String label, String out) {
        for (ModelStore.Item it : items) {
            if (it.name.equals(name)) {
                it.state = state;
                it.label = label;
                it.output = out;
                it.at = System.currentTimeMillis();
            }
        }
        ModelStore.save(c, items);
    }

    private static void toast(final Context c, final String s) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(c, s, Toast.LENGTH_LONG).show();
            }
        });
    }
}
