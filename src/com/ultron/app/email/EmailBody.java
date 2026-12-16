package com.ultron.app;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a raw mail body (ISO-8859-1 text of the bytes) into readable plain text. Handles multipart, base64, quoted-printable, HTML. */
final class EmailBody {
    private static final int MAX = 6000;

    private EmailBody() {
    }

    static String plain(String contentType, String transferEncoding, String raw) {
        String t = best(contentType, transferEncoding, raw.replace("\r\n", "\n"), 0);
        t = t.replace("\r", "").replaceAll("[^\\P{Cntrl}\\n\\t]", "").replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
        if (t.isEmpty()) return "(no readable text in this mail)";
        return t.length() > MAX ? t.substring(0, MAX).trim() + "\n[...]" : t;
    }

    private static String best(String ct, String cte, String raw, int depth) {
        String l = ct.toLowerCase(Locale.ROOT);
        if (l.startsWith("multipart/")) {
            String b = param(ct, "boundary");
            if (depth > 4 || b.isEmpty()) return "";
            String[] parts = ("\n" + raw).split(Pattern.quote("\n--" + b));
            String html = "";
            for (int i = 1; i < parts.length; i++) {
                String p = parts[i];
                if (p.startsWith("--")) break;
                p = p.replaceFirst("^[ \\t]*\\n", "");
                String ph = "", pb;
                if (p.startsWith("\n")) {
                    pb = p.substring(1);
                } else {
                    int s = p.indexOf("\n\n");
                    if (s < 0) {
                        ph = p;
                        pb = "";
                    } else {
                        ph = p.substring(0, s);
                        pb = p.substring(s + 2);
                    }
                }
                String pct = EmailMime.header(ph, "Content-Type");
                if (pct.isEmpty()) pct = "text/plain";
                if (EmailMime.header(ph, "Content-Disposition").toLowerCase(Locale.ROOT).startsWith("attachment")) continue;
                String got = best(pct, EmailMime.header(ph, "Content-Transfer-Encoding"), pb, depth + 1);
                if (got.trim().isEmpty()) continue;
                if (pct.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                    if (html.isEmpty()) html = got;
                } else {
                    return got;
                }
            }
            return html;
        }
        if (!l.isEmpty() && !l.startsWith("text/")) return "";
        String text = decode(cte, raw, param(ct, "charset"));
        return l.startsWith("text/html") ? stripHtml(text) : text;
    }

    private static String param(String ct, String name) {
        Matcher m = Pattern.compile("(?i)\\b" + name + "\\s*=\\s*(?:\"([^\"]*)\"|([^;\\s]+))").matcher(ct);
        if (!m.find()) return "";
        return m.group(1) != null ? m.group(1) : m.group(2);
    }

    private static String decode(String cte, String raw, String charset) {
        try {
            byte[] b = raw.getBytes("ISO-8859-1");
            String e = cte.trim().toLowerCase(Locale.ROOT);
            if (e.equals("base64")) {
                String s = raw.replaceAll("[^A-Za-z0-9+/=]", "");
                s = s.substring(0, s.length() - s.length() % 4);
                b = Base64.decode(s, Base64.DEFAULT);
            } else if (e.equals("quoted-printable")) {
                b = qp(raw);
            }
            Charset cs;
            try {
                cs = Charset.forName(charset.isEmpty() ? "UTF-8" : charset);
            } catch (Exception x) {
                cs = Charset.forName("UTF-8");
            }
            return new String(b, cs);
        } catch (Exception x) {
            return "";
        }
    }

    private static byte[] qp(String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '=' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                i += 1; // soft line break
            } else if (ch == '=' && i + 2 < s.length() && Character.digit(s.charAt(i + 1), 16) >= 0
                && Character.digit(s.charAt(i + 2), 16) >= 0) {
                o.write(Character.digit(s.charAt(i + 1), 16) * 16 + Character.digit(s.charAt(i + 2), 16));
                i += 2;
            } else {
                o.write(ch & 0xFF);
            }
        }
        return o.toByteArray();
    }

    private static String stripHtml(String h) {
        String s = h.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
            .replaceAll("(?i)<br\\s*/?>|</p>|</div>|</tr>|</li>|</h[1-6]>", "\n")
            .replaceAll("(?s)<[^>]*>", "");
        return s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&amp;", "&");
    }
}
