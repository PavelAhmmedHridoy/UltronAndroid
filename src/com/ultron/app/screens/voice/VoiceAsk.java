package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;

/** One AI call for the background voice: retries once, and says the real reason when it fails. */
final class VoiceAsk {
    private VoiceAsk() {
    }

    /** Returns the reply, or a short sentence starting with "!" explaining what went wrong. */
    static String run(Context c, String key, String model, JSONArray contents, String system, float temp) {
        String why = "I could not get an answer.";
        for (int i = 0; i < 2; i++) {
            try {
                String r = AgentService.generate(c, key, model, contents, system, temp);
                if (r != null && r.trim().length() > 0 && !r.startsWith("(No reply")) return r;
                why = "The model gave an empty answer.";
            } catch (Api.ApiException e) {
                if (e.code == 401 || e.code == 403) return "!Your key was rejected. Check it in settings.";
                if (e.code == 404) return "!This model is not available. Pick another one in settings.";
                why = e.code == 429 ? "Rate limit reached. Wait a moment, then ask again." : String.valueOf(e.getMessage());
            } catch (Exception e) {
                why = "Network problem. " + e.getMessage();
            }
            try {
                Thread.sleep(2500);
            } catch (InterruptedException x) {
                break;
            }
        }
        return "!" + why;
    }
}
