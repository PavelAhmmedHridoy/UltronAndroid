package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;

/**
 * API & Connection: one tab per provider. Each provider keeps any number of saved API configurations that can
 * be added (+), tested, selected, edited and deleted. Adding never overwrites an existing key.
 */

abstract class ApiKeysPanelP1 {
    abstract void addEntryRow( Providers.Preset p, Providers.Entry e, boolean inUse);
    abstract void openForm( Providers.Entry editing);

    static final int NONE = 0, GOOD = 1, TESTING = 2, BAD = 3;

    Activity a;

    Runnable onChange;

    LinearLayout tabs;

    LinearLayout body;

    HashMap<String, Integer> state = new HashMap<String, Integer>();

    String tab;

    String lastText;

    int lastFg;

    int lastBg;

    // add / edit form
    String formProv;

    TextView dropdown;

    LinearLayout optionsBox;

    LinearLayout fieldsBox;

    TextView formErr;

    EditText nameIn;

    EditText keyIn;

    EditText urlIn;

    boolean show;

    int dp(float v) {
        return Ui.dp(a, v);
    }

    void refresh() {
        renderTabs();
        renderBody();
    }

    // ------------------------------------------------------------------ tabs

    void renderTabs() {
        tabs.removeAllViews();
        String active = Providers.activeId(a);
        for (final Providers.Preset p : Providers.ALL) {
            boolean sel = p.id.equals(tab);
            String mark = p.id.equals(active) ? "\u2605  " : (Providers.configured(a, p.id) ? "\u25CF  " : "");
            TextView t = Ui.title(a, mark + p.label, 13, sel ? Theme.CYAN : Theme.TEXT2);
            t.setPadding(dp(14), dp(9), dp(14), dp(9));
            t.setBackground(Theme.rect(a, sel ? Theme.ACCENT_BG : Theme.SURFACE2, 20,
                sel ? Theme.CYAN : Theme.BORDER_SOFT, sel ? 1.5f : 1f));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tab = p.id;
                    lastText = null;
                    renderTabs();
                    renderBody();
                }
            });
            tabs.addView(t, Ui.lp(-2, -2, 0, 0, dp(8), 0));
        }
    }

    // ------------------------------------------------------------------ provider card

    void renderBody() {
        body.removeAllViews();
        final Providers.Preset p = Providers.preset(tab);
        boolean isActiveProv = p.id.equals(Providers.activeId(a));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(a, p.label, 17, Theme.TEXT));
        if (isActiveProv) {
            TextView tag = new TextView(a);
            Ui.stylePill(tag, "Active provider", Theme.GREEN, Theme.GREEN_BG);
            head.addView(tag, Ui.lp(-2, -2, dp(10), 0, 0, 0));
        }
        head.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        IconView plus = new IconView(a);
        plus.setType(IconView.PLUS);
        plus.setColor(Theme.CYAN);
        plus.setBackgroundResource(R.drawable.icon_btn);
        plus.setPadding(dp(11), dp(11), dp(11), dp(11));
        head.addView(plus, Ui.lp(dp(40), dp(40)));
        body.addView(head);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openForm(null);
            }
        });
        body.addView(Ui.text(a, p.hint, 12.5f, Theme.MUTED), Ui.lp(-1, -2, 0, dp(6), 0, 0));

        Providers.Entry act = Providers.activeEntry(a, p.id);
        java.util.ArrayList<Providers.Entry> list = Providers.entries(a, p.id);
        if (list.isEmpty()) {
            body.addView(Ui.text(a, "Nothing saved yet. Tap + to add "
                + (p.needsKey ? "an API key." : "a server."), 13, Theme.TEXT2), Ui.lp(-1, -2, 0, dp(14), 0, 0));
        }
        for (Providers.Entry e : list) {
            addEntryRow(p, e, act != null && act.id.equals(e.id));
        }

        if (!isActiveProv && Providers.configured(a, p.id)) {
            Button use = Ui.button(a, "Use " + p.label + " as the active provider", Ui.PRIMARY, 14);
            body.addView(use, Ui.lp(-1, dp(46), 0, dp(14), 0, 0));
            use.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Providers.activate(a, p.id);
                    Ui.toast(a, "Now using " + p.label);
                    refresh();
                    onChange.run();
                }
            });
        }

        TextView result = new TextView(a);
        result.setTextIsSelectable(true);
        if (lastText == null) {
            result.setVisibility(View.GONE);
        } else {
            result.setText(lastText);
            result.setTextSize(13);
            result.setTextColor(lastFg);
            result.setBackground(Theme.rect(a, lastBg, 14, 0, 0));
            result.setPadding(dp(14), dp(12), dp(14), dp(12));
        }
        body.addView(result, Ui.lp(-1, -2, 0, dp(12), 0, 0));
    }

    void applyPill(TextView pill, String entryId, boolean inUse) {
        Integer s = state.get(entryId);
        int st = s == null ? NONE : s;
        if (st == TESTING) Ui.stylePill(pill, "\u2026 testing", Theme.MUTED, Theme.GRAY_BG);
        else if (st == GOOD) Ui.stylePill(pill, inUse ? "\u2713 In use" : "\u2713 Works", Theme.GREEN, Theme.GREEN_BG);
        else if (st == BAD) Ui.stylePill(pill, "\u2717 Failed", Theme.RED, Theme.RED_BG);
        else if (inUse) Ui.stylePill(pill, "\u2605 In use", Theme.CYAN, 0x3322D3EE);
        else Ui.stylePill(pill, "Not tested", Theme.MUTED, Theme.GRAY_BG);
    }
}
