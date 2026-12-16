package com.ultron.app;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * API & Connection: one tab per provider. Each provider keeps any number of saved API configurations that can
 * be added (+), tested, selected, edited and deleted. Adding never overwrites an existing key.
 */

abstract class ApiKeysPanelP2 extends ApiKeysPanelP1 {
    void addEntryRow(final Providers.Preset p, final Providers.Entry e, final boolean inUse) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(Theme.rect(a, inUse ? Theme.ACCENT_BG : Theme.SURFACE2, 14,
            inUse ? Theme.CYAN : Theme.BORDER_SOFT, inUse ? 1.5f : 1f));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(a, e.name, 14, Theme.TEXT));
        String sub = Providers.mask(e.key);
        if (!e.url.trim().isEmpty()) sub += "  \u00B7  " + e.url.trim();
        TextView subTv = Ui.text(a, sub, 12, Theme.MUTED);
        subTv.setSingleLine(true);
        col.addView(subTv, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        top.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pill = new TextView(a);
        applyPill(pill, e.id, inUse);
        top.addView(pill, Ui.lp(-2, -2, dp(8), 0, 0, 0));
        row.addView(top);

        LinearLayout btns = new LinearLayout(a);
        Button use = Ui.button(a, inUse ? "In use" : "Use", Ui.GHOST, 12.5f);
        Button test = Ui.button(a, "Test", Ui.GHOST, 12.5f);
        Button edit = Ui.button(a, "Edit", Ui.GHOST, 12.5f);
        Button del = Ui.button(a, "Delete", Ui.DANGER, 12.5f);
        use.setAlpha(inUse ? 0.5f : 1f);
        btns.addView(use, Ui.lpw(dp(36), 0));
        btns.addView(test, Ui.lpw(dp(36), dp(6)));
        btns.addView(edit, Ui.lpw(dp(36), dp(6)));
        btns.addView(del, Ui.lpw(dp(36), dp(6)));
        row.addView(btns, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        body.addView(row, Ui.lp(-1, -2, 0, dp(10), 0, 0));

        use.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (inUse) {
                    Ui.toast(a, "Already the key in use");
                    return;
                }
                Providers.setActiveEntry(a, p.id, e.id);
                Ui.toast(a, e.name + " selected");
                refresh();
                onChange.run();
            }
        });
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                test(p, e);
            }
        });
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openForm(e);
            }
        });
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sheet.confirm(a, "Delete this key?", e.name + " will be removed from this device.",
                    "Delete", true, new Runnable() {
                        @Override
                        public void run() {
                            String before = Providers.activeId(a);
                            Providers.deleteEntry(a, p.id, e.id);
                            state.remove(e.id);
                            lastText = null;
                            if (!before.equals(Providers.activeId(a))) {
                                Ui.toast(a, p.label + " has nothing left. Back to Gemini.");
                            }
                            refresh();
                            onChange.run();
                        }
                    });
            }
        });
    }

    // ------------------------------------------------------------------ test

    void test(final Providers.Preset p, final Providers.Entry e) {
        final String model = Providers.model(a, p.id);
        final boolean gemini = Providers.GEMINI.equals(p.id);
        if (!gemini && model.trim().isEmpty()) {
            lastText = "Choose a model for " + p.label + " in Models first, then test again.";
            lastFg = Theme.AMBER;
            lastBg = Theme.AMBER_BG;
            renderBody();
            return;
        }
        final String url = e.url.trim().isEmpty() ? p.baseUrl : e.url.trim();
        state.put(e.id, TESTING);
        lastText = "Testing " + e.name + " with " + model + " \u2026";
        lastFg = Theme.MUTED;
        lastBg = Theme.GRAY_BG;
        renderBody();
        new Thread(new Runnable() {
            @Override
            public void run() {
                long t0 = System.currentTimeMillis();
                String text;
                int fg;
                int bg;
                boolean ok = false;
                try {
                    String r = gemini
                        ? Api.generateGemini(e.key, model, Api.single("Reply with exactly one word: OK"))
                        : OpenAiBridge.ping(url, e.key, model);
                    long ms = System.currentTimeMillis() - t0;
                    text = "\u2713 " + e.name + " works\nModel: " + model + "\nTime: " + ms + " ms\nReply: " + r;
                    fg = Theme.GREEN;
                    bg = Theme.GREEN_BG;
                    ok = true;
                } catch (Api.ApiException ex) {
                    text = "\u2717 " + ex.getMessage() + "\n\n" + Providers.hint(ex.code);
                    fg = Theme.RED;
                    bg = Theme.RED_BG;
                } catch (Exception ex) {
                    text = "\u2717 Could not reach " + (p.id.equals("ollama") ? "the Ollama server" : p.label)
                        + ": " + ex.getMessage()
                        + (p.id.equals("ollama") ? "\n\nTip: make sure ollama serve is running and the address is right." : "");
                    fg = Theme.RED;
                    bg = Theme.RED_BG;
                }
                final String t = text;
                final int f = fg;
                final int b = bg;
                final boolean good = ok;
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (a.isFinishing()) return;
                        state.put(e.id, good ? GOOD : BAD);
                        Providers.Entry act = Providers.activeEntry(a, p.id);
                        if (good && act != null && act.id.equals(e.id)) {
                            if (gemini) Store.setVerified(a);
                            else Providers.markVerified(a, p.id);
                        }
                        if (tab.equals(p.id)) {
                            lastText = t;
                            lastFg = f;
                            lastBg = b;
                            renderBody();
                        }
                        onChange.run();
                    }
                });
            }
        }).start();
    }
}
