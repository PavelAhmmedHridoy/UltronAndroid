package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

final class Api {

    /** Gemini-style call. If the model hits its limit, switches to another tested model (see ModelSwitch). */
    static String call(final String method, final String path, final String key, final String body) throws Exception {
        try {
            return callRaw(method, path, key, body);
        } catch (ApiException e) {
            int a = path.indexOf("models/");
            int b = path.lastIndexOf(":generateContent");
            if (!"POST".equals(method) || a < 0 || b < a) throw e;
            final String cur = Providers.custom() ? Providers.activeModel() : path.substring(a + 7, b);
            return ModelSwitch.recover(e, cur, new ModelSwitch.Attempt() {
                @Override
                String run(String m) throws Exception {
                    if (Providers.custom()) return OpenAiBridge.generateContent(body);
                    return callGemini(method, "models/" + m + ":generateContent", Providers.activeKey(), body);
                }
            });
        }
    }

    /** Uses the selected provider. If the model hits its limit, switches to another tested model. */
    static String generate(final String key, final String model, final JSONArray contents, final String system, final float temp) throws Exception {
        try {
            return generateRaw(key, model, contents, system, temp);
        } catch (ApiException e) {
            final String cur = Providers.custom() ? Providers.activeModel() : model;
            return ModelSwitch.recover(e, cur, new ModelSwitch.Attempt() {
                @Override
                String run(String m) throws Exception {
                    if (Providers.custom()) return OpenAiBridge.generate(contents, system, temp);
                    return generateGemini(Providers.activeKey(), m, contents, system, temp);
                }
            });
        }
    }
    static final String BASE = "https://generativelanguage.googleapis.com/v1beta/";

    static class ApiException extends Exception {
        final int code;

        ApiException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    static JSONObject msg(String role, String text) {
        try {
            JSONObject part = new JSONObject().put("text", text);
            return new JSONObject().put("role", role).put("parts", new JSONArray().put(part));
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
    }

    static JSONArray single(String text) {
        return new JSONArray().put(msg("user", text));
    }

    /** Routes Gemini-style generateContent calls to the selected provider; everything else goes to Gemini. */
    static String callRaw(String method, String path, String key, String body) throws Exception {
        if (Providers.custom() && "POST".equals(method) && path.endsWith(":generateContent")) {
            return OpenAiBridge.generateContent(body);
        }
        return callGemini(method, path, key, body);
    }

    static String callGemini(String method, String path, String key, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(BASE + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(90000);
        conn.setRequestProperty("x-goog-api-key", key);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        int code = conn.getResponseCode();
        InputStream is = code < 400 ? conn.getInputStream() : conn.getErrorStream();
        String resp = read(is);
        conn.disconnect();
        if (code >= 400) throw new ApiException(code, "HTTP " + code + " - " + errorMessage(resp));
        return resp;
    }

    static String read(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    static String errorMessage(String resp) {
        try {
            return new JSONObject(resp).getJSONObject("error").getString("message");
        } catch (Exception e) {
            String s = resp == null ? "" : resp.trim();
            return s.length() > 200 ? s.substring(0, 200) : s;
        }
    }

    static String generate(String key, String model, JSONArray contents) throws Exception {
        return generate(key, model, contents, null, -1f);
    }

    /** Uses the selected provider (Gemini by default). */
    static String generateRaw(String key, String model, JSONArray contents, String system, float temp) throws Exception {
        if (Providers.custom()) return OpenAiBridge.generate(contents, system, temp);
        return generateGemini(key, model, contents, system, temp);
    }

    /** Always Gemini (used by the Gemini key and model screens). */
    static String generateGemini(String key, String model, JSONArray contents) throws Exception {
        return generateGemini(key, model, contents, null, -1f);
    }

    static String generateGemini(String key, String model, JSONArray contents, String system, float temp) throws Exception {
        JSONObject body = new JSONObject();
        body.put("contents", contents);
        if (system != null && !system.trim().isEmpty()) {
            JSONObject part = new JSONObject().put("text", system.trim());
            body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(part)));
        }
        if (temp >= 0f) {
            body.put("generationConfig", new JSONObject().put("temperature", (double) temp));
        }
        String resp = callGemini("POST", "models/" + model + ":generateContent", key, body.toString());
        String none = "(No reply - the response was empty or blocked.)";
        JSONArray cands = new JSONObject(resp).optJSONArray("candidates");
        if (cands == null || cands.length() == 0) return none;
        JSONObject content = cands.getJSONObject(0).optJSONObject("content");
        if (content == null) return none;
        JSONArray parts = content.optJSONArray("parts");
        if (parts == null) return none;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
        String out = sb.toString().trim();
        return out.isEmpty() ? none : out;
    }

    static JSONArray listModels(String key) throws Exception {
        JSONArray all = new JSONArray();
        String token = "";
        for (int page = 0; page < 5; page++) {
            String path = "models?pageSize=200";
            if (!token.isEmpty()) path += "&pageToken=" + URLEncoder.encode(token, "UTF-8");
            JSONObject j = new JSONObject(call("GET", path, key, null));
            JSONArray m = j.optJSONArray("models");
            if (m != null) for (int i = 0; i < m.length(); i++) all.put(m.get(i));
            token = j.optString("nextPageToken", "");
            if (token.isEmpty()) break;
        }
        return all;
    }
}
