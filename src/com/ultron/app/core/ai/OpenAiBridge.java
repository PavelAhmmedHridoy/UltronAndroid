package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;

/**
 * Lets the whole app keep speaking Gemini format (contents / parts / functionDeclarations) while the real
 * request goes to any OpenAI-compatible server: OpenAI, Kimi, Ollama, OpenRouter, Groq, DeepSeek ...
 * Request is translated on the way out, and the answer is translated back into Gemini's shape.
 */

final class OpenAiBridge extends OpenAiBridgeP1 {
    /** Joined text parts of a Gemini-shaped answer. */
    static String textOf(String geminiResp) throws JSONException {
        JSONArray cands = new JSONObject(geminiResp).optJSONArray("candidates");
        if (cands == null || cands.length() == 0) return "";
        JSONObject content = cands.getJSONObject(0).optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        if (parts == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p != null) sb.append(p.optString("text", ""));
        }
        return sb.toString().trim();
    }

    // ---------------------------------------------------------------- entry points used by Api

    /** Same contract as Api.generate: the reply text, or a "(No reply ...)" note. */
    static String generate(JSONArray contents, String system, float temp) throws Exception {
        JSONObject body = new JSONObject();
        body.put("contents", contents);
        if (system != null && !system.trim().isEmpty()) {
            body.put("systemInstruction", new JSONObject().put("parts",
                new JSONArray().put(new JSONObject().put("text", system.trim()))));
        }
        if (temp >= 0f) body.put("generationConfig", new JSONObject().put("temperature", (double) temp));
        String out = textOf(generateContent(body.toString()));
        return out.isEmpty() ? NONE : out;
    }

    /** One tiny request, for the Test button. Returns the model's reply. */
    static String ping(String base, String key, String model) throws Exception {
        JSONObject body = new JSONObject();
        body.put("contents", Api.single("Reply with exactly one word: OK"));
        String out = textOf(generateContentWith(base, key, model, body.toString()));
        return out.isEmpty() ? NONE : out;
    }

    /** Model ids the server offers (GET /models), sorted. */
    static ArrayList<String> listModels(String base, String key) throws Exception {
        String resp = send("GET", endpoint(base, "/models"), key, null);
        ArrayList<String> out = new ArrayList<String>();
        JSONObject j = new JSONObject(resp);
        JSONArray data = j.optJSONArray("data");
        if (data == null) data = j.optJSONArray("models");
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject m = data.optJSONObject(i);
                if (m == null) continue;
                String id = m.optString("id", m.optString("name", m.optString("model", "")));
                if (!id.isEmpty()) out.add(id);
            }
        }
        Collections.sort(out);
        return out;
    }

    OpenAiBridge() {
    }
}
