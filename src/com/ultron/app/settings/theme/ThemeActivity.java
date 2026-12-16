package com.ultron.app;

import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.EditText;

public class ThemeActivity extends PageActivity {
    static final int[] ACCENT = {0x8EDBCB, 0x7FA8F0, 0xA89BF5, 0xF28B82, 0xF4C269, 0x7BE0A8, 0xFF5FA2, 0x00E5FF, 0xFFFFFF};
    static final int[] BG = {0x101114, 0x000000, 0x0B1020, 0x120B1E, 0x0E1A14, 0x1A1010, 0x1B1D22};
    static final int[] CARD = {0x1D1F24, 0x14151A, 0x242830, 0x1A2233, 0x241A33, 0x1A2E24, 0x33201A};
    static final int[] GLOW = {0x6F86B8, 0x22FF7A, 0xFFC21A, 0xFF2A2A, 0x00E5FF, 0xA89BF5, 0xFF5FA2, 0xFFFFFF, 0x8EDBCB};

    @Override protected String pageTitle() { return "Theme"; }
    @Override protected String pageSubtitle() { return "Colors and Ultron head glow"; }

    @Override
    protected void build(LinearLayout c) {
        c.addView(Ui.label(this, "Colors"), Ui.lp(-2, -2, dp(4), 0, 0, dp(10)));
        addColor(c, 0, "Accent", "Highlights, icons and pills", ACCENT);
        addColor(c, 1, "Background", "App background", BG);
        addColor(c, 2, "Cards", "Cards and rows", CARD);
        c.addView(Ui.label(this, "Ultron head (GIF)"), Ui.lp(-2, -2, dp(4), dp(12), 0, dp(10)));
        addColor(c, 3, "Sleep", "Waiting, idle", GLOW);
        addColor(c, 4, "Listening", "When you speak to Ultron", GLOW);
        addColor(c, 5, "Thinking", "While Ultron works on an answer", GLOW);
        addColor(c, 6, "Talking", "While Ultron speaks", GLOW);
        Button reset = Ui.button(this, "Reset to default", Ui.GHOST, 14);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Theme.reset(ThemeActivity.this);
                refreshPage();
            }
        });
        c.addView(reset, Ui.lp(-1, dp(48), 0, dp(8), 0, 0));
    }

    void refreshPage() {
        Theme.paint(this);
        content.removeAllViews();
        build(content);
    }

    void apply(int idx, int rgb) {
        Theme.set(this, idx, rgb);
        refreshPage();
    }

    void addColor(LinearLayout parent, final int idx, String title, String sub, int[] presets) {
        LinearLayout card = Ui.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(Theme.oval(0xFF000000 | Theme.get(this, idx)));
        head.addView(dot, Ui.lp(dp(22), dp(22)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(this, title, 16, Theme.TEXT));
        col.addView(Ui.text(this, sub, 12.5f, Theme.MUTED), Ui.lp(-2, -2, 0, dp(2), 0, 0));
        head.addView(col, Ui.lp(-2, -2, dp(12), 0, 0, 0));
        card.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        int cur = Theme.get(this, idx);
        for (final int p : presets) {
            View s = new View(this);
            boolean on = p == cur;
            s.setBackground(Theme.rect(this, 0xFF000000 | p, 18, on ? 0xFFFFFFFF : Theme.BORDER, on ? 2.5f : 1));
            s.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { apply(idx, p); }
            });
            row.addView(s, Ui.lp(dp(36), dp(36), 0, 0, dp(10), 0));
        }
        hs.addView(row);
        card.addView(hs, Ui.lp(-1, -2, 0, dp(14), 0, 0));

        LinearLayout hex = new LinearLayout(this);
        hex.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final EditText f = Ui.field(this, "#RRGGBB", false);
        f.setSingleLine(true);
        hex.addView(f, new LinearLayout.LayoutParams(0, dp(46), 1f));
        Button set = Ui.button(this, "Set", Ui.PRIMARY, 14);
        set.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String h = f.getText().toString().trim().replace("#", "");
                try {
                    if (h.length() != 6) throw new NumberFormatException();
                    apply(idx, Integer.parseInt(h, 16));
                } catch (NumberFormatException e) {
                    Ui.toast(ThemeActivity.this, "Use 6 hex digits, like 22FF7A");
                }
            }
        });
        hex.addView(set, Ui.lp(dp(72), dp(46), dp(10), 0, 0, 0));
        card.addView(hex, Ui.lp(-1, -2, 0, dp(12), 0, 0));
        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
    }
}
