package com.ultron.app;

import java.util.ArrayList;
import java.util.Locale;

final class ModelFinder {
    private static final String[] OLD = {"davinci", "babbage", "guard", "sora", "deep-research"};

    private ModelFinder() {
    }

    /** Model ids from an OpenAI-compatible /models call. Falls back to the current model if listing is unavailable. */
    static ArrayList<String> openAi(String base, String key, String current) throws Exception {
        ArrayList<String> out = new ArrayList<String>();
        Exception fail = null;
        try {
            for (String id : OpenAiBridge.listModels(base, key)) {
                String l = id.toLowerCase(Locale.ROOT);
                boolean bad = false;
                for (String s : OLD) {
                    if (l.contains(s)) bad = true;
                }
                if (!bad && !out.contains(id)) out.add(id);
            }
        } catch (Exception e) {
            fail = e;
        }
        if (fail instanceof Api.ApiException) {
            int c = ((Api.ApiException) fail).code;
            if (c == 401 || c == 403) throw fail;
        }
        if (out.isEmpty()) {
            if (current != null && !current.trim().isEmpty()) out.add(current.trim());
            else if (fail != null) throw fail;
        }
        return out;
    }
}
