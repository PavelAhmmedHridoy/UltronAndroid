package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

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

abstract class ProvidersP1 {
    static final String GEMINI = "gemini";

    static final class Preset {
        final String id;
        final String label;
        final String baseUrl;
        final String model;
        final boolean needsKey;
        final boolean editableUrl;
        final String hint;

        Preset(String id, String label, String baseUrl, String model, boolean needsKey,
               boolean editableUrl, String hint) {
            this.id = id;
            this.label = label;
            this.baseUrl = baseUrl;
            this.model = model;
            this.needsKey = needsKey;
            this.editableUrl = editableUrl;
            this.hint = hint;
        }
    }

    /** One saved API configuration (a key, and a server address where the provider needs one). */
    static final class Entry {
        String id = "";
        String name = "";
        String key = "";
        String url = "";
    }

    static final Preset[] ALL = {
        new Preset("gemini", "Gemini", "", Store.DEFAULT_MODEL, true, false,
            "Free key at aistudio.google.com/apikey"),
        new Preset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", true, false,
            "Key from platform.openai.com/api-keys"),
        new Preset("kimi", "Kimi", "https://api.moonshot.ai/v1", "kimi-k2.6", true, true,
            "Key from platform.moonshot.ai. China account? use https://api.moonshot.cn/v1"),
        new Preset("ollama", "Ollama", "http://localhost:11434/v1", "llama3.2", false, true,
            "Server address. On this phone run ollama serve in Termux. A key is only for Ollama Cloud "
                + "(https://ollama.com/v1)"),
        new Preset("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", true, false,
            "Key from console.groq.com/keys"),
        new Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", true, false,
            "Key from openrouter.ai/keys"),
        new Preset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", true, false,
            "Key from platform.deepseek.com"),
        new Preset("custom", "Custom", "", "", false, true,
            "Any OpenAI-compatible server: base address and an optional key"),
    };

    static volatile Context app;

    static Context appCtx() {
        return app;
    }

    /** Called from Store so code without a Context (Api) can still find the settings. */
    static void attach(Context c) {
        if (app == null && c != null) app = c.getApplicationContext();
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("ultron", Context.MODE_PRIVATE);
    }

    static Preset preset(String id) {
        for (Preset p : ALL) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    static String label(String id) {
        Preset p = preset(id);
        return p == null ? id : p.label;
    }

    static String mask(String k) {
        if (k == null || k.isEmpty()) return "no key";
        if (k.length() <= 10) return "\u2022\u2022\u2022\u2022\u2022\u2022";
        return k.substring(0, 4) + "\u2022\u2022\u2022\u2022\u2022\u2022" + k.substring(k.length() - 4);
    }

    static String hint(int code) {
        if (code == 401 || code == 403) return "Tip: the key was rejected, or it has no access to this model.";
        if (code == 404) return "Tip: model or server address not found. Check the model in Models.";
        if (code == 429) return "Tip: rate limit reached, or no credit on this account.";
        if (code == 400) return "Tip: check the key, the model name and the server address.";
        return "";
    }

    // ------------------------------------------------------------------ saved configurations

    static String newId() {
        return Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
    }

    /** A key or address saved before multi-key support existed (Gemini's single key, or the first version of this screen). */
    static Entry legacy(Context c, String prov) {
        Preset p = preset(prov);
        if (p == null) return null;
        Entry e = new Entry();
        e.id = newId();
        if (GEMINI.equals(prov)) {
            e.key = Store.geminiKey(c);
            if (e.key.isEmpty()) return null;
        } else {
            e.key = sp(c).getString("prov_" + prov + "_key", "");
            e.url = sp(c).getString("prov_" + prov + "_url", "");
            if (e.key.isEmpty() && (e.url.isEmpty() || e.url.equals(p.baseUrl))) return null;
        }
        e.name = p.label + " key 1";
        return e;
    }

    static void saveEntries(Context c, String prov, ArrayList<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) {
            try {
                arr.put(new JSONObject().put("i", e.id).put("n", e.name).put("k", e.key).put("u", e.url));
            } catch (JSONException ex) {
                // skip
            }
        }
        sp(c).edit().putString("prov_" + prov + "_keys", arr.toString())
            .putBoolean("prov_" + prov + "_seeded", true).apply();
    }

    static ArrayList<Entry> entries(Context c, String prov) {
        ArrayList<Entry> out = new ArrayList<Entry>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("prov_" + prov + "_keys", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Entry e = new Entry();
                e.id = o.optString("i", "");
                e.name = o.optString("n", "");
                e.key = o.optString("k", "");
                e.url = o.optString("u", "");
                if (!e.id.isEmpty()) out.add(e);
            }
        } catch (JSONException ex) {
            // treated as empty
        }
        if (out.isEmpty() && !sp(c).getBoolean("prov_" + prov + "_seeded", false)) {
            Entry e = legacy(c, prov);
            if (e != null) {
                out.add(e);
                saveEntries(c, prov, out);
                sp(c).edit().putString("prov_" + prov + "_active", e.id).apply();
            }
            sp(c).edit().putBoolean("prov_" + prov + "_seeded", true).apply();
        }
        return out;
    }

    static Entry activeEntry(Context c, String prov) {
        ArrayList<Entry> list = entries(c, prov);
        String id = sp(c).getString("prov_" + prov + "_active", "");
        for (Entry e : list) {
            if (e.id.equals(id)) return e;
        }
        return list.isEmpty() ? null : list.get(0);
    }

    /** Keeps Store's single Gemini key equal to the selected Gemini configuration. */
    static void syncGemini(Context c) {
        Entry e = activeEntry(c, GEMINI);
        String k = e == null ? "" : e.key;
        if (!k.equals(Store.geminiKey(c))) Store.setKey(c, k);
    }

    static void setActiveEntry(Context c, String prov, String entryId) {
        sp(c).edit().putString("prov_" + prov + "_active", entryId).apply();
        if (GEMINI.equals(prov)) syncGemini(c);
    }

    /** Adds a configuration without touching the others. The first one for a provider becomes its active one. */
    static Entry addEntry(Context c, String prov, String name, String key, String url) {
        ArrayList<Entry> list = entries(c, prov);
        Entry e = new Entry();
        e.id = newId();
        e.name = name.isEmpty() ? label(prov) + " key " + (list.size() + 1) : name;
        e.key = key;
        e.url = url;
        list.add(e);
        saveEntries(c, prov, list);
        if (list.size() == 1) sp(c).edit().putString("prov_" + prov + "_active", e.id).apply();
        if (GEMINI.equals(prov)) syncGemini(c);
        return e;
    }

    static void updateEntry(Context c, String prov, String id, String name, String key, String url) {
        ArrayList<Entry> list = entries(c, prov);
        for (Entry e : list) {
            if (e.id.equals(id)) {
                e.name = name.isEmpty() ? e.name : name;
                e.key = key;
                e.url = url;
            }
        }
        saveEntries(c, prov, list);
        if (GEMINI.equals(prov)) syncGemini(c);
    }

    static String url(Context c, String prov) {
        Preset p = preset(prov);
        Entry e = activeEntry(c, prov);
        String u = e == null ? "" : e.url.trim();
        return u.isEmpty() ? (p == null ? "" : p.baseUrl) : u;
    }

    /** Has a usable configuration (a key where one is needed, and an address). */
    static boolean configured(Context c, String prov) {
        Preset p = preset(prov);
        Entry e = p == null ? null : activeEntry(c, prov);
        if (e == null) return false;
        if (p.needsKey && e.key.trim().isEmpty()) return false;
        return GEMINI.equals(prov) || !url(c, prov).trim().isEmpty();
    }

    // ------------------------------------------------------------------ the active provider

    static String activeId(Context c) {
        String id = sp(c).getString("prov_active", GEMINI);
        return preset(id) == null ? GEMINI : id;
    }
}
