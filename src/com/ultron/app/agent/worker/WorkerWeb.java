package com.ultron.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** Child component: downloads a web page and turns it into plain text for the AI. */
final class WorkerWeb {
    static final class Page {
        String text = "";
        String hash = "";
    }

    private static final int MAX_BYTES = 300000;
    private static final int MAX_CHARS = 9000;

    private WorkerWeb() {
    }

    static Page fetch(String address) throws Exception {
        String u = address.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
        InputStream in = null;
        try {
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setInstanceFollowRedirects(true);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) UltronWorker/1.0");
            con.setRequestProperty("Accept", "text/html,text/plain,application/json;q=0.9,*/*;q=0.5");
            int code = con.getResponseCode();
            if (code == 408 || code == 429 || code >= 500) throw new IOException("Site busy (HTTP " + code + ")");
            if (code >= 400) throw new IllegalStateException("HTTP " + code + ": check the web address");
            in = con.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while (bo.size() < MAX_BYTES && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
            Page p = new Page();
            String t = strip(new String(bo.toByteArray(), "UTF-8"));
            p.text = t.length() > MAX_CHARS ? t.substring(0, MAX_CHARS) : t;
            p.hash = sha1(p.text);
            return p;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
                // nothing to do
            }
            con.disconnect();
        }
    }

    static String strip(String html) {
        String s = html.replaceAll("(?is)<(script|style|noscript|svg)[^>]*>.*?</\\1>", " ");
        s = s.replaceAll("(?s)<!--.*?-->", " ");
        s = s.replaceAll("(?s)<[^>]+>", " ");
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String sha1(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
