package com.ultron.app;

import android.content.Context;

import java.util.ArrayList;
import java.util.Locale;

/** Language settings: the app (screen) language and the language the AI replies and speaks in. */
final class Lang {
    /** App language: follow the phone. */
    static final String SYSTEM = "system";
    /** AI language: reply in whatever language the user writes (the old behaviour). */
    static final String AUTO = "auto";
    /** AI language: same as the app language. */
    static final String SAME = "ui";

    static final class Item {
        final String code;
        final String english;
        final String nativeName;

        Item(String code, String english, String nativeName) {
            this.code = code;
            this.english = english;
            this.nativeName = nativeName;
        }

        String label() {
            return english.equals(nativeName) ? english : english + " \u00B7 " + nativeName;
        }
    }

    private static ArrayList<Item> items;

    static synchronized ArrayList<Item> all() {
        if (items == null) {
            ArrayList<Item> l = new ArrayList<Item>();
            add(l, LangData.ROWS);
            add(l, LangDataP1.ROWS);
            items = l;
        }
        return items;
    }

    private static void add(ArrayList<Item> l, String[] rows) {
        for (String r : rows) {
            String[] p = r.split("\\|");
            if (p.length == 3) l.add(new Item(p[0], p[1], p[2]));
        }
    }

    static Item find(String code) {
        if (code == null) return null;
        for (Item i : all()) {
            if (i.code.equalsIgnoreCase(code)) return i;
        }
        return null;
    }

    /** Best list entry for a phone locale: exact tag first, then the bare language. */
    static Item match(Locale loc) {
        String tag = loc.toLanguageTag();
        Item i = find(tag);
        if (i != null) return i;
        String base = tag.split("-")[0];
        if (base.equals("zh")) {
            boolean trad = tag.contains("Hant") || tag.contains("TW") || tag.contains("HK") || tag.contains("MO");
            return find(trad ? "zh-TW" : "zh-CN");
        }
        return find(base);
    }

    static String uiCode(Context c) {
        return Store.p(c).getString("lang_ui", SYSTEM);
    }

    static void setUi(Context c, String code) {
        Store.p(c).edit().putString("lang_ui", code).apply();
    }

    static String aiCode(Context c) {
        return Store.p(c).getString("lang_ai", AUTO);
    }

    static void setAi(Context c, String code) {
        Store.p(c).edit().putString("lang_ai", code).apply();
    }

    /** The code the screens are shown in: always a real code from the list ("en" if unknown). */
    static String resolvedUi(Context c) {
        String code = uiCode(c);
        if (!SYSTEM.equals(code)) return code;
        Item m = match(Locale.getDefault());
        return m == null ? "en" : m.code;
    }

    /** The code the AI must answer in, or "" when it should follow whatever the user writes. */
    static String aiTarget(Context c) {
        String a = aiCode(c);
        if (AUTO.equals(a)) return "";
        if (SAME.equals(a)) return resolvedUi(c);
        return a;
    }

    /** Extra system-prompt text that makes the AI answer in the chosen language. */
    static String aiRule(Context c) {
        Item i = find(aiTarget(c));
        if (i == null) return "";
        return "\n\nLANGUAGE (overrides any earlier instruction about reply language): Always reply in " + i.english + " (" + i.nativeName + "), even when the user "
            + "writes in another language, unless they clearly ask you to use a different one. Keep code, "
            + "file names, URLs and brand names unchanged. Every sentence of your reply must be in that language.";
    }

    /** Language for speaking replies aloud and for listening to the user. */
    static Locale speechLocale(Context c) {
        String code = aiTarget(c);
        if (code.isEmpty()) code = uiCode(c);
        if (code.isEmpty() || SYSTEM.equals(code)) return Locale.getDefault();
        return Locale.forLanguageTag(code);
    }

    /** Short name for the current app language, e.g. "Follow phone (English)". */
    static String uiName(Context c) {
        Item i = find(resolvedUi(c));
        String n = i == null ? "English" : i.label();
        return SYSTEM.equals(uiCode(c)) ? LangStrings.t(c, "Follow phone") + " (" + n + ")" : n;
    }

    /** Short name for the current AI language. */
    static String aiName(Context c) {
        String a = aiCode(c);
        if (AUTO.equals(a)) return LangStrings.t(c, "Match what I write");
        if (SAME.equals(a)) return LangStrings.t(c, "Same as app") + " (" + uiName(c) + ")";
        Item i = find(a);
        return i == null ? a : i.label();
    }

    /** Translates one fixed English UI string into the app language. */
    static String t(Context c, String english) {
        return LangStrings.t(c, english);
    }
}
