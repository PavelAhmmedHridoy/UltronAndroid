package com.ultron.app;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small helpers to read mail headers: unfolding, =?UTF-8?B?...?= words, "Name <a@b>". */
final class EmailMime {
    private static final Pattern WORD = Pattern.compile("=\\?([^?\\s]+)\\?([bBqQ])\\?([^?\\s]*)\\?=");

    private EmailMime() {
    }

    /** Value of one header from a raw header block (continuation lines joined). "" if missing. */
    static String header(String block, String name) {
        String want = name.toLowerCase();
        String cur = null;
        StringBuilder val = new StringBuilder();
        for (String line : block.split("\r?\n")) {
            if (line.startsWith(" ") || line.startsWith("\t")) {
                if (cur != null && cur.equals(want)) val.append(' ').append(line.trim());
                continue;
            }
            if (cur != null && cur.equals(want)) break;
            int i = line.indexOf(':');
            cur = i > 0 ? line.substring(0, i).trim().toLowerCase() : null;
            if (cur != null && cur.equals(want)) val.append(line.substring(i + 1).trim());
        }
        return val.toString();
    }

    static String decode(String s) {
        String t = s.replaceAll("(\\?=)\\s+(=\\?)", "$1$2");
        Matcher m = WORD.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String rep;
            try {
                String cs = m.group(1);
                int star = cs.indexOf('*');
                if (star > 0) cs = cs.substring(0, star);
                Charset set;
                try {
                    set = Charset.forName(cs);
                } catch (Exception e) {
                    set = Charset.forName("UTF-8");
                }
                byte[] raw = m.group(2).equalsIgnoreCase("B")
                    ? Base64.decode(m.group(3), Base64.DEFAULT) : q(m.group(3));
                rep = new String(raw, set);
            } catch (Exception e) {
                rep = m.group();
            }
            m.appendReplacement(out, Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static byte[] q(String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '_') {
                o.write(' ');
            } else if (ch == '=' && i + 2 < s.length() && Character.digit(s.charAt(i + 1), 16) >= 0
                && Character.digit(s.charAt(i + 2), 16) >= 0) {
                o.write(Character.digit(s.charAt(i + 1), 16) * 16 + Character.digit(s.charAt(i + 2), 16));
                i += 2;
            } else {
                o.write(ch);
            }
        }
        return o.toByteArray();
    }

    /** "Ann Lee" <ann@x.com>  ->  Ann Lee ;  <ann@x.com>  ->  ann@x.com */
    static String person(String from) {
        String f = decode(from).trim();
        int lt = f.indexOf('<');
        if (lt < 0) return f;
        String name = f.substring(0, lt).trim();
        if (name.startsWith("\"") && name.endsWith("\"") && name.length() > 1) name = name.substring(1, name.length() - 1).trim();
        if (!name.isEmpty()) return name;
        int gt = f.indexOf('>', lt);
        return gt > lt ? f.substring(lt + 1, gt).trim() : f;
    }

    /** One line, no control characters, shortened. Used for everything shown or sent to the AI. */
    static String clean(String s, int max) {
        String t = s.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        return t.length() > max ? t.substring(0, max - 1).trim() + "\u2026" : t;
    }
}
