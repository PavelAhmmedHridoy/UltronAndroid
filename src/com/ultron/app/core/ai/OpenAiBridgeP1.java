package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.Locale;

/**
 * Lets the whole app keep speaking Gemini format (contents / parts / functionDeclarations) while the real
 * request goes to any OpenAI-compatible server: OpenAI, Kimi, Ollama, OpenRouter, Groq, DeepSeek ...
 * Request is translated on the way out, and the answer is translated back into Gemini's shape.
 */

abstract class OpenAiBridgeP1 {
    static final String NONE = "(No reply - the response was empty or blocked.)";

    static String systemText(JSONObject g) {
        JSONObject si = g.optJSONObject("systemInstruction");
        JSONArray parts = si == null ? null : si.optJSONArray("parts");
        if (parts == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p != null) sb.append(p.optString("text", ""));
        }
        return sb.toString().trim();
    }

    /** Gemini writes schema types in capitals (OBJECT, STRING); OpenAI wants lower case. */
    static Object lower(Object o) throws JSONException {
        if (o instanceof JSONObject) {
            JSONObject in = (JSONObject) o;
            JSONObject out = new JSONObject();
            Iterator<String> it = in.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = in.get(k);
                if ("type".equals(k) && v instanceof String) out.put(k, ((String) v).toLowerCase(Locale.ROOT));
                else out.put(k, lower(v));
            }
            return out;
        }
        if (o instanceof JSONArray) {
            JSONArray in = (JSONArray) o;
            JSONArray out = new JSONArray();
            for (int i = 0; i < in.length(); i++) out.put(lower(in.get(i)));
            return out;
        }
        return o;
    }

    // ---------------------------------------------------------------- Gemini request -> OpenAI request

    static JSONObject toOpenAi(JSONObject g, String model) throws JSONException {
        JSONObject r = new JSONObject();
        r.put("model", model);
        JSONArray msgs = new JSONArray();

        String sys = systemText(g);
        if (!sys.isEmpty()) msgs.put(new JSONObject().put("role", "system").put("content", sys));

        JSONArray contents = g.optJSONArray("contents");
        if (contents != null) {
            for (int i = 0; i < contents.length(); i++) {
                JSONObject c = contents.optJSONObject(i);
                if (c == null) continue;
                String role = "model".equals(c.optString("role", "user")) ? "assistant" : "user";
                StringBuilder text = new StringBuilder();
                JSONArray images = new JSONArray();
                JSONArray parts = c.optJSONArray("parts");
                if (parts != null) {
                    for (int k = 0; k < parts.length(); k++) {
                        JSONObject p = parts.optJSONObject(k);
                        if (p == null) continue;
                        String t = p.optString("text", "");
                        if (!t.isEmpty()) {
                            if (text.length() > 0) text.append('\n');
                            text.append(t);
                        }
                        JSONObject inl = p.optJSONObject("inline_data");
                        if (inl == null) inl = p.optJSONObject("inlineData");
                        if (inl != null) {
                            String mime = inl.optString("mime_type", inl.optString("mimeType", ""));
                            String data = inl.optString("data", "");
                            if (mime.startsWith("image/") && !data.isEmpty()) {
                                images.put(new JSONObject().put("type", "image_url").put("image_url",
                                    new JSONObject().put("url", "data:" + mime + ";base64," + data)));
                            } else {
                                if (text.length() > 0) text.append('\n');
                                text.append("[An attachment (").append(mime).append(") was not sent: ")
                                    .append("this provider only accepts images.]");
                            }
                        }
                    }
                }
                if (images.length() > 0 && "user".equals(role)) {
                    JSONArray arr = new JSONArray();
                    if (text.length() > 0) arr.put(new JSONObject().put("type", "text").put("text", text.toString()));
                    for (int k = 0; k < images.length(); k++) arr.put(images.get(k));
                    msgs.put(new JSONObject().put("role", role).put("content", arr));
                } else if (text.length() > 0) {
                    msgs.put(new JSONObject().put("role", role).put("content", text.toString()));
                }
            }
        }
        r.put("messages", msgs);

        JSONObject gen = g.optJSONObject("generationConfig");
        if (gen != null && gen.has("temperature")) r.put("temperature", gen.optDouble("temperature", 1.0));

        JSONArray tools = g.optJSONArray("tools");
        if (tools != null) {
            JSONArray out = new JSONArray();
            for (int i = 0; i < tools.length(); i++) {
                JSONObject t = tools.optJSONObject(i);
                JSONArray decls = t == null ? null : t.optJSONArray("functionDeclarations");
                if (decls == null) continue;
                for (int k = 0; k < decls.length(); k++) {
                    JSONObject d = decls.optJSONObject(k);
                    if (d == null) continue;
                    JSONObject fn = new JSONObject();
                    fn.put("name", d.optString("name", ""));
                    fn.put("description", d.optString("description", ""));
                    JSONObject params = d.optJSONObject("parameters");
                    fn.put("parameters", params == null
                        ? new JSONObject().put("type", "object").put("properties", new JSONObject())
                        : lower(params));
                    out.put(new JSONObject().put("type", "function").put("function", fn));
                }
            }
            if (out.length() > 0) r.put("tools", out);
        }
        return r;
    }

    // ---------------------------------------------------------------- OpenAI answer -> Gemini answer

    static String toGemini(JSONObject oa) throws JSONException {
        JSONArray parts = new JSONArray();
        JSONArray choices = oa.optJSONArray("choices");
        JSONObject msg = (choices == null || choices.length() == 0) ? null : choices.optJSONObject(0);
        msg = msg == null ? null : msg.optJSONObject("message");
        if (msg != null) {
            String text = "";
            Object content = msg.opt("content");
            if (content instanceof String) {
                text = (String) content;
            } else if (content instanceof JSONArray) {
                JSONArray ca = (JSONArray) content;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < ca.length(); i++) {
                    JSONObject p = ca.optJSONObject(i);
                    if (p != null) sb.append(p.optString("text", ""));
                }
                text = sb.toString();
            }
            text = text.replaceAll("(?s)<think>.*?</think>", "").trim();
            if (!text.isEmpty()) parts.put(new JSONObject().put("text", text));

            JSONArray calls = msg.optJSONArray("tool_calls");
            if (calls != null) {
                for (int i = 0; i < calls.length(); i++) {
                    JSONObject fn = calls.optJSONObject(i) == null ? null : calls.optJSONObject(i).optJSONObject("function");
                    if (fn == null) continue;
                    JSONObject args;
                    try {
                        String raw = fn.optString("arguments", "{}").trim();
                        args = new JSONObject(raw.isEmpty() ? "{}" : raw);
                    } catch (JSONException e) {
                        args = new JSONObject();
                    }
                    parts.put(new JSONObject().put("functionCall",
                        new JSONObject().put("name", fn.optString("name", "")).put("args", args)));
                }
            }
        }
        if (parts.length() == 0) return "{\"candidates\":[]}";
        JSONObject cand = new JSONObject().put("content", new JSONObject().put("role", "model").put("parts", parts));
        return new JSONObject().put("candidates", new JSONArray().put(cand)).toString();
    }

    // ---------------------------------------------------------------- HTTP

    static String endpoint(String base, String path) throws Api.ApiException {
        String u = base == null ? "" : base.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            throw new Api.ApiException(400, "The server address must start with http:// or https://");
        }
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u + path;
    }

    static String send(String method, String url, String key, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(180000);
        if (key != null && !key.trim().isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + key.trim());
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        int code = conn.getResponseCode();
        String resp = Api.read(code < 400 ? conn.getInputStream() : conn.getErrorStream());
        conn.disconnect();
        if (code >= 400) throw new Api.ApiException(code, "HTTP " + code + " - " + Api.errorMessage(resp));
        return resp;
    }

    static String post(String base, String key, String body) throws Exception {
        return send("POST", endpoint(base, "/chat/completions"), key, body);
    }

    // ---------------------------------------------------------------- used by the settings screen too

    static String generateContentWith(String base, String key, String model, String geminiBody) throws Exception {
        if (model == null || model.trim().isEmpty()) {
            throw new Api.ApiException(400, "No model chosen. Open Settings > AI Providers.");
        }
        JSONObject req = toOpenAi(new JSONObject(geminiBody), model.trim());
        String resp;
        try {
            resp = post(base, key, req.toString());
        } catch (Api.ApiException e) {
            String m = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
            if (e.code == 400 && req.has("temperature") && m.contains("temperature")) {
                req.remove("temperature"); // some models only accept their default temperature
                resp = post(base, key, req.toString());
            } else {
                throw e;
            }
        }
        return toGemini(new JSONObject(resp));
    }

    /** Same contract as Api.call(generateContent): takes a Gemini request body, returns a Gemini-shaped answer. */
    static String generateContent(String geminiBody) throws Exception {
        return generateContentWith(Providers.activeUrl(), Providers.activeKey(), Providers.activeModel(), geminiBody);
    }
}
