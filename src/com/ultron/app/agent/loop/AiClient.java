package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

/**
 * Child component: asks the AI for the agent loop.
 * - Fast: for Gemini "flash" models the hidden thinking phase is switched off (it is what made every step slow).
 *   If the model refuses that setting, it is dropped automatically and remembered.
 * - Safe: a busy, rate-limited or empty answer is retried with a growing pause instead of ending the job.
 */
final class AiClient {
    private static final long[] WAIT_MS = {3000, 6000, 12000, 20000, 30000};
    private static volatile boolean thinkOff = true;

    private AiClient() {
    }

    static String ask(Context ctx, String prompt, String system, AgentLoop.Host host) throws Exception {
        String last = "";
        for (int attempt = 0; attempt <= WAIT_MS.length; attempt++) {
            if (host.halted()) throw new InterruptedException("stopped");
            boolean lastTry = attempt == WAIT_MS.length;
            try {
                String r = generate(ctx, prompt, system);
                if (r.length() > 0) return r;
                if (lastTry) return r;
                host.note("AI sent an empty reply, retrying " + (attempt + 1) + "/" + WAIT_MS.length);
                pause(1500, host);
            } catch (Api.ApiException e) {
                if (!retryable(e.code) || lastTry) throw e;
                host.note("AI is busy (" + e.code + "), retrying " + (attempt + 1) + "/" + WAIT_MS.length);
                pause(WAIT_MS[attempt], host);
            } catch (IOException e) {
                if (lastTry) throw e;
                host.note("No connection to the AI, retrying " + (attempt + 1) + "/" + WAIT_MS.length);
                pause(WAIT_MS[attempt], host);
            }
        }
        return last;
    }

    private static String generate(Context ctx, String prompt, String system) throws Exception {
        String model = Store.model(ctx);
        boolean off = thinkOff && model.toLowerCase(Locale.ROOT).contains("flash");
        try {
            return call(ctx, model, prompt, system, off);
        } catch (Api.ApiException e) {
            if (off && e.code == 400) {
                thinkOff = false; // this model does not accept the setting: never send it again
                return call(ctx, model, prompt, system, false);
            }
            throw e;
        }
    }

    private static String call(Context ctx, String model, String prompt, String system, boolean off) throws Exception {
        JSONObject gen = new JSONObject().put("temperature", 0.2);
        if (off) {
            gen.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
            gen.put("maxOutputTokens", 600);
        }
        JSONObject body = new JSONObject();
        body.put("contents", Api.single(prompt));
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", Profile.addTo(ctx, system)))));
        body.put("generationConfig", gen);
        String resp = Api.call("POST", "models/" + model + ":generateContent", Store.key(ctx), body.toString());
        JSONArray cands = new JSONObject(resp).optJSONArray("candidates");
        if (cands == null || cands.length() == 0) return "";
        JSONObject content = cands.getJSONObject(0).optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        if (parts == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
        return sb.toString().trim();
    }

    private static boolean retryable(int code) {
        return code == 429 || code == 500 || code == 502 || code == 503 || code == 504;
    }

    /** Sleeps in small slices so the Stop button still works while waiting. */
    private static void pause(long ms, AgentLoop.Host host) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (host.halted()) throw new InterruptedException("stopped");
            Thread.sleep(250);
        }
    }
}
