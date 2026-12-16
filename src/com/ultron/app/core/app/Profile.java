package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** The owner's name (set on the Dashboard profile card). Added to every Ultron prompt so all agents know it. */
final class Profile {
    private static final String MARK = "OWNER NAME:";

    private Profile() {
    }

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_profile", Context.MODE_PRIVATE);
    }

    static String name(Context c) {
        if (c == null) return "";
        return p(c).getString("name", "").trim();
    }

    static void setName(Context c, String n) {
        String s = n == null ? "" : n.replace('\n', ' ').trim();
        if (s.length() > 40) s = s.substring(0, 40);
        p(c).edit().putString("name", s).apply();
    }

    static String initial(Context c) {
        String n = name(c);
        return n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase();
    }

    /** Prompt text. Empty until a name is saved. */
    static String block(Context c) {
        String n = name(c);
        if (n.isEmpty()) return "";
        return "\n\n" + MARK + " The person you serve is called " + n + ". Use the name naturally now and then "
            + "(not in every reply). If they ask their name or who they are, answer " + n
            + ". Never invent a different name for them.";
    }

    /** For agents that build their own system prompt; skips it if Persona already added the name. */
    static String addTo(Context c, String system) {
        if (system == null || system.contains(MARK)) return system;
        return system + block(c);
    }
}
