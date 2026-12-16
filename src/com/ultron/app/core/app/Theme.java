package com.ultron.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

final class Theme {
    static final int BG_BAR = 0xFF15161A;
    static int SURFACE = 0xFF1D1F24;
    static final int SURFACE2 = 0xFF262930;
    static final int BORDER = 0xFF343842;
    static final int BORDER_SOFT = 0xFF2A2D35;
    static final int TEXT = 0xFFF4F2EE;
    static final int TEXT2 = 0xFFD6D3CD;
    static final int MUTED = 0xFF9C9A94;
    static int CYAN = 0xFF8EDBCB;
    static final int VIOLET = 0xFFA89BF5;
    static final int BLUE = 0xFF7FA8F0;
    static final int GREEN = 0xFF7BE0A8;
    static final int GREEN_BG = 0x267BE0A8;
    static final int RED = 0xFFF28B82;
    static final int RED_BG = 0x26F28B82;
    static final int AMBER = 0xFFF4C269;
    static final int AMBER_BG = 0x26F4C269;
    static final int GRAY_BG = 0xFF262930;
    static int ACCENT_BG = 0x268EDBCB;

    // ---- customisable colors (Settings > Theme). Saved as RGB in prefs "ultron_theme". ----
    static int BG = 0xFF101114;
    static int SLEEP = 0x6F86B8, LISTEN = 0x22FF7A, THINK = 0xFFC21A, TALK = 0xFF2A2A;
    static final String[] KEYS = {"accent", "bg", "card", "sleep", "listen", "think", "talk"};
    static final int[] DEFAULTS = {0x8EDBCB, 0x101114, 0x1D1F24, 0x6F86B8, 0x22FF7A, 0xFFC21A, 0xFF2A2A};

    static android.content.SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_theme", Context.MODE_PRIVATE);
    }

    static int get(Context c, int i) {
        return prefs(c).getInt(KEYS[i], DEFAULTS[i]) & 0xFFFFFF;
    }

    static void set(Context c, int i, int rgb) {
        prefs(c).edit().putInt(KEYS[i], rgb & 0xFFFFFF).apply();
        load(c);
    }

    static void reset(Context c) {
        prefs(c).edit().clear().apply();
        load(c);
    }

    static void load(Context c) {
        int a = get(c, 0);
        CYAN = 0xFF000000 | a;
        ACCENT_BG = 0x26000000 | a;
        BG = 0xFF000000 | get(c, 1);
        SURFACE = 0xFF000000 | get(c, 2);
        SLEEP = get(c, 3);
        LISTEN = get(c, 4);
        THINK = get(c, 5);
        TALK = get(c, 6);
    }

    static GradientDrawable card(Context c) {
        return rect(c, SURFACE, 24, BORDER_SOFT, 1);
    }

    static GradientDrawable window() {
        int top = 0xFF000000;
        for (int sh = 16; sh >= 0; sh -= 8) {
            top |= Math.min(255, ((BG >> sh) & 255) + 7) << sh;
        }
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, BG});
    }

    /** Paints the window background and bars with the chosen background color. */
    static void paint(android.app.Activity a) {
        try {
            a.getWindow().setBackgroundDrawable(window());
            a.getWindow().setStatusBarColor(BG);
            a.getWindow().setNavigationBarColor(BG);
        } catch (Exception e) {
            // keep the default look
        }
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rect(Context c, int fill, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    static GradientDrawable oval(int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        return g;
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }
}
