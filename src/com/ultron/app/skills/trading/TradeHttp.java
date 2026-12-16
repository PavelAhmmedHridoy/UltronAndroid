package com.ultron.app;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Small HTTP helper for market data and broker calls. */
final class TradeHttp {
    private TradeHttp() {
    }

    static String send(String method, String url, String body, String[][] headers) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Ultron");
        if (headers != null) for (String[] h : headers) conn.setRequestProperty(h[0], h[1]);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        int code = conn.getResponseCode();
        InputStream is = code < 400 ? conn.getInputStream() : conn.getErrorStream();
        String resp = is == null ? "" : Api.read(is);
        conn.disconnect();
        if (code >= 400) {
            throw new Exception("HTTP " + code + " - " + resp.substring(0, Math.min(200, resp.length())));
        }
        return resp;
    }
}
