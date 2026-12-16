package com.ultron.app;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

final class Md {
    private static final String FENCE = "\u0060\u0060\u0060";
    private static final char TICK = '\u0060';
    private static final int FLAG = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

    static CharSequence format(String text) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        String[] lines = text.split("\n", -1);
        boolean inCode = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith(FENCE)) {
                inCode = !inCode;
                continue;
            }
            int start = out.length();
            if (inCode) {
                out.append(line);
                out.setSpan(new TypefaceSpan("monospace"), start, out.length(), FLAG);
                out.setSpan(new ForegroundColorSpan(0xFF9FE8F5), start, out.length(), FLAG);
                out.setSpan(new BackgroundColorSpan(0x26FFFFFF), start, out.length(), FLAG);
            } else {
                String l = line;
                boolean heading = false;
                boolean quote = false;
                int h = 0;
                while (h < l.length() && l.charAt(h) == '#') h++;
                if (h > 0 && h <= 6 && l.length() > h && l.charAt(h) == ' ') {
                    l = l.substring(h + 1);
                    heading = true;
                } else if (l.startsWith("> ")) {
                    l = "▎ " + l.substring(2);
                    quote = true;
                } else if (l.matches("^\\s*[*\\-] .*")) {
                    l = "•  " + l.replaceFirst("^\\s*[*\\-] ", "");
                }
                inline(out, l);
                if (heading) {
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), FLAG);
                    out.setSpan(new RelativeSizeSpan(1.15f), start, out.length(), FLAG);
                }
                if (quote) {
                    out.setSpan(new StyleSpan(Typeface.ITALIC), start, out.length(), FLAG);
                    out.setSpan(new ForegroundColorSpan(Theme.MUTED), start, out.length(), FLAG);
                }
            }
            out.append("\n");
        }
        while (out.length() > 0 && out.charAt(out.length() - 1) == '\n') {
            out.delete(out.length() - 1, out.length());
        }
        return out;
    }

    private static void inline(SpannableStringBuilder out, String l) {
        int i = 0;
        while (i < l.length()) {
            if (l.startsWith("**", i)) {
                int e = l.indexOf("**", i + 2);
                if (e > i + 2) {
                    int s = out.length();
                    out.append(l.substring(i + 2, e));
                    out.setSpan(new StyleSpan(Typeface.BOLD), s, out.length(), FLAG);
                    i = e + 2;
                    continue;
                }
            }
            if (l.charAt(i) == TICK) {
                int e = l.indexOf(TICK, i + 1);
                if (e > i + 1) {
                    int s = out.length();
                    out.append(l.substring(i + 1, e));
                    out.setSpan(new TypefaceSpan("monospace"), s, out.length(), FLAG);
                    out.setSpan(new ForegroundColorSpan(0xFF9FE8F5), s, out.length(), FLAG);
                    out.setSpan(new BackgroundColorSpan(0x26FFFFFF), s, out.length(), FLAG);
                    i = e + 1;
                    continue;
                }
            }
            out.append(l.charAt(i));
            i++;
        }
    }
}
