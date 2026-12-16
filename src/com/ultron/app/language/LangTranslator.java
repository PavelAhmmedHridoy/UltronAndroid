package com.ultron.app;

import android.app.Activity;

import org.json.JSONArray;

import java.util.HashMap;

/** Translates the fixed app texts into any language with the user's own AI key, then saves them. */
final class LangTranslator {
    interface Progress {
        /** Called on the main thread. finished is true on the last call; error is null on success. */
        void on(int done, int total, boolean finished, String error);
    }

    private static final int BATCH = 36;
    private static volatile boolean busy = false;

    static boolean busy() {
        return busy;
    }

    static void run(final Activity a, final String code, final Progress p) {
        final Lang.Item item = Lang.find(code);
        if (item == null || code.equals("en") || busy) return;
        if (Store.key(a).isEmpty()) {
            p.on(0, 0, true, Lang.t(a, "Connect your API key first so Ultron can translate the app."));
            return;
        }
        busy = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                work(a, code, item, p);
            }
        }).start();
    }

    private static void post(final Activity a, final Progress p, final int d, final int t,
                             final boolean fin, final String err) {
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                p.on(d, t, fin, err);
            }
        });
    }

    private static void work(Activity a, String code, Lang.Item item, Progress p) {
        String[] all = LangUiStrings.ALL;
        HashMap<String, String> map = new HashMap<String, String>();
        String error = null;
        try {
            for (int from = 0; from < all.length; from += BATCH) {
                int to = Math.min(all.length, from + BATCH);
                String[] part = new String[to - from];
                System.arraycopy(all, from, part, 0, part.length);
                String[] out = translate(a, item, part);
                for (int i = 0; i < part.length; i++) map.put(part[i], out[i]);
                post(a, p, to, all.length, false, null);
            }
        } catch (Exception e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        }
        boolean ok = error == null;
        if (!map.isEmpty()) LangStrings.save(a, code, map, ok);
        busy = false;
        post(a, p, map.size(), all.length, true, ok ? null : error);
    }

    /** One batch, tried twice, because the AI sometimes returns the wrong number of lines. */
    private static String[] translate(Activity a, Lang.Item item, String[] part) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String prompt = "Translate these user-interface texts of a phone app from English into "
                    + item.english + " (" + item.nativeName + "). Keep them short and natural for buttons "
                    + "and menus. Keep the product name Ultron, numbers and symbols such as \u00B7 \u25CF "
                    + "\u2026 & unchanged, and keep leading and trailing spaces. Return ONLY a JSON array of "
                    + "strings with exactly " + part.length + " items in the same order. No markdown.\n\n"
                    + new JSONArray(java.util.Arrays.asList(part)).toString();
                String raw = Api.generate(Store.key(a), Store.model(a), Api.single(prompt), null, 0.2f);
                return parse(raw, part.length);
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new Exception("Translation failed") : last;
    }

    private static String[] parse(String raw, int n) throws Exception {
        int s = raw.indexOf('[');
        int e = raw.lastIndexOf(']');
        if (s < 0 || e <= s) throw new Exception("The AI did not return a list.");
        JSONArray arr = new JSONArray(raw.substring(s, e + 1));
        if (arr.length() != n) throw new Exception("The AI returned the wrong number of lines.");
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = arr.getString(i);
        return out;
    }
}
