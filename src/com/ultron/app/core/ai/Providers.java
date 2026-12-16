package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Providers, their saved API configurations (any number per provider) and the one active provider.
 * Gemini keeps working exactly as before: its active key is mirrored into Store, so every existing Gemini
 * call site keeps reading Store.key() / Store.model(). Every other provider is OpenAI-compatible and is
 * reached through OpenAiBridge.
 */

final class Providers extends ProvidersP1 {
    static void setActive(Context c, String id) {
        sp(c).edit().putString("prov_active", id).apply();
    }

    /** Makes a provider the active one (and, for Gemini, makes sure Store holds the selected key). */
    static void activate(Context c, String id) {
        setActive(c, id);
        if (GEMINI.equals(id)) syncGemini(c);
    }

    static void deleteEntry(Context c, String prov, String id) {
        ArrayList<Entry> list = entries(c, prov);
        Entry active = activeEntry(c, prov);
        boolean wasActive = active != null && active.id.equals(id);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id.equals(id)) list.remove(i);
        }
        saveEntries(c, prov, list);
        if (wasActive) {
            sp(c).edit().putString("prov_" + prov + "_active", list.isEmpty() ? "" : list.get(0).id).apply();
        }
        if (GEMINI.equals(prov)) syncGemini(c);
        // the AI in use lost its last key: fall back to Gemini instead of leaving the app without an AI
        if (prov.equals(activeId(c)) && !configured(c, prov)) activate(c, GEMINI);
    }

    static String key(Context c, String prov) {
        Entry e = activeEntry(c, prov);
        return e == null ? "" : e.key;
    }

    // ------------------------------------------------------------------ models

    static String model(Context c, String prov) {
        if (GEMINI.equals(prov)) return Store.geminiModel(c);
        Preset p = preset(prov);
        return sp(c).getString("prov_" + prov + "_model", p == null ? "" : p.model);
    }

    static void setModel(Context c, String prov, String model) {
        if (GEMINI.equals(prov)) Store.setModel(c, model);
        else sp(c).edit().putString("prov_" + prov + "_model", model).apply();
    }

    static boolean ready(Context c, String prov) {
        return configured(c, prov) && !model(c, prov).trim().isEmpty();
    }

    static ArrayList<String> cachedModels(Context c, String prov) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("prov_" + prov + "_models", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String m = arr.optString(i, "");
                if (!m.isEmpty()) out.add(m);
            }
        } catch (JSONException e) {
            // empty
        }
        return out;
    }

    static void setCachedModels(Context c, String prov, ArrayList<String> list) {
        JSONArray arr = new JSONArray();
        for (String m : list) arr.put(m);
        sp(c).edit().putString("prov_" + prov + "_models", arr.toString()).apply();
    }

    /** 0 = not tested, 1 = works, 3 = failed. */
    static int modelState(Context c, String prov, String model) {
        try {
            return new JSONObject(sp(c).getString("prov_" + prov + "_tests", "{}")).optInt(model, 0);
        } catch (JSONException e) {
            return 0;
        }
    }

    static void setModelState(Context c, String prov, String model, int state) {
        try {
            JSONObject o = new JSONObject(sp(c).getString("prov_" + prov + "_tests", "{}"));
            o.put(model, state);
            sp(c).edit().putString("prov_" + prov + "_tests", o.toString()).apply();
        } catch (JSONException e) {
            // ignore
        }
    }

    /**
     * The next configured provider in the given direction (+1 forward, -1 back), wrapping around. Providers
     * without a configuration are skipped and their names are added to {@code skipped}. Null if none.
     */
    static String step(Context c, int dir, ArrayList<String> skipped) {
        int n = ALL.length;
        int cur = 0;
        String active = activeId(c);
        for (int i = 0; i < n; i++) {
            if (ALL[i].id.equals(active)) cur = i;
        }
        for (int k = 1; k < n; k++) {
            Preset p = ALL[((cur + dir * k) % n + n) % n];
            if (configured(c, p.id)) return p.id;
            skipped.add(p.label);
        }
        return null;
    }

    /** True when a non-Gemini provider is selected (for code that has no Context). */
    static boolean custom() {
        Context c = app;
        return c != null && custom(c);
    }

    static boolean custom(Context c) {
        return !GEMINI.equals(activeId(c));
    }

    /** What Store.key() returns while a non-Gemini provider is active: non-empty only when it is usable. */
    static String gatingKey(Context c) {
        String id = activeId(c);
        if (!ready(c, id)) return "";
        String k = key(c, id);
        return k.isEmpty() ? "-" : k;
    }

    static String sig(Context c, String id) {
        return Integer.toHexString((url(c, id) + "|" + model(c, id) + "|" + key(c, id)).hashCode());
    }

    static boolean verified(Context c) {
        String id = activeId(c);
        return ready(c, id) && sig(c, id).equals(sp(c).getString("prov_" + id + "_ok", ""));
    }

    static void markVerified(Context c, String id) {
        sp(c).edit().putString("prov_" + id + "_ok", sig(c, id)).apply();
    }

    // ---- values of the active provider, for Api / OpenAiBridge (no Context needed) ----
    static String activeUrl() {
        Context c = app;
        return c == null ? "" : url(c, activeId(c));
    }

    static String activeKey() {
        Context c = app;
        return c == null ? "" : key(c, activeId(c));
    }

    static String activeModel() {
        Context c = app;
        return c == null ? "" : model(c, activeId(c));
    }

    /** Saved model test results (the Models page list) of the active provider. Gemini keeps using Store. */
    static String itemsJson(Context c) {
        String id = activeId(c);
        if (GEMINI.equals(id)) return Store.models(c);
        return sp(c).getString("prov_" + id + "_items", "[]");
    }

    static void setItemsJson(Context c, String json) {
        String id = activeId(c);
        if (GEMINI.equals(id)) Store.setModels(c, json);
        else sp(c).edit().putString("prov_" + id + "_items", json).apply();
    }

    static String activeLabel() {
        Context c = app;
        return c == null ? "" : label(activeId(c));
    }

    Providers() {
    }
}
