package com.ultron.app;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

abstract class ModelsPanelP2 extends ModelsPanelP1 {
    abstract void apply(Row r);

    void probe(final ArrayList<Row> list) {
        if (list.isEmpty()) return;
        if (busy) {
            Ui.toast(a, "Another test is running");
            return;
        }
        final String pid = Providers.activeId(a); final String key = Providers.key(a, pid);
        if (!Providers.configured(a, pid)) {
            Ui.toast(a, "Save an API key first");
            return;
        }
        setBusy(true);
        final int n = list.size();
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < n; i++) {
                    final Row r = list.get(i);
                    final int idx = i;
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            r.testing = true;
                            apply(r);
                            if (n > 1) summary.setText("Testing " + (idx + 1) + " of " + n + " …");
                        }
                    });
                    ModelStore.Item it = r.item;
                    long t0 = System.currentTimeMillis();
                    try {
                        String reply = Providers.GEMINI.equals(pid) ? Api.generateGemini(key, it.name, Api.single("Say hi in three words.")) : OpenAiBridge.ping(Providers.url(a, pid), key, it.name);
                        long ms = System.currentTimeMillis() - t0;
                        it.state = ModelStore.GOOD;
                        it.label = "✓ " + (Providers.GEMINI.equals(pid) ? "Free" : "Works");
                        it.output = "✓ Works with your key\nReply: " + reply + "\nTime: " + ms + " ms";
                        it.at = System.currentTimeMillis();
                    } catch (Api.ApiException e) {
                        String m = e.getMessage();
                        if (e.code == 429 && !m.contains("limit: 0") && !m.contains("insufficient_quota")) {
                            it.state = ModelStore.BUSY;
                            it.label = "⚠ Busy";
                            it.output = "⚠ Free quota exists but is rate-limited right now.\n" + shorten(m);
                        } else if (e.code == 429) {
                            it.state = ModelStore.BAD;
                            it.label = "✗ Not free";
                            it.output = "✗ No free-tier quota for this model.\n" + shorten(m);
                        } else if (e.code == 404) {
                            it.state = ModelStore.BAD;
                            it.label = "✗ Unavailable";
                            it.output = "✗ " + shorten(m);
                        } else if (e.code == 401 || e.code == 403) {
                            it.state = ModelStore.BAD;
                            it.label = "✗ No access";
                            it.output = "✗ " + shorten(m);
                        } else {
                            it.state = ModelStore.BAD;
                            it.label = "✗ Error " + e.code;
                            it.output = "✗ " + shorten(m);
                        }
                        it.at = System.currentTimeMillis();
                    } catch (Exception e) {
                        it.state = ModelStore.NONE;
                        it.label = "";
                        it.output = "✗ Network error: " + e.getMessage() + "\nNot saved. Try again.";
                        it.at = 0;
                    }
                    final boolean gotGood = it.state == ModelStore.GOOD;
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            r.testing = false;
                            apply(r);
                            persist();
                            if (gotGood) { if (Providers.GEMINI.equals(pid)) Store.setVerified(a); else Providers.markVerified(a, pid); }
                        }
                    });
                    if (i < n - 1) {
                        try {
                            Thread.sleep(400);
                        } catch (InterruptedException ie) {
                            // ignore
                        }
                    }
                }
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        updateSummary();
                        onChange.run();
                    }
                });
            }
        }).start();
    }

    // ---------- UI ----------

    void render() {
        list.removeAllViews();
        for (Row r : rows) build(r);
        updateSummary();
    }

    void build(final Row r) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.title(a, r.item.name, 15, Theme.TEXT));
        left.addView(Ui.text(a, r.item.display.isEmpty() ? r.item.name : r.item.display, 12, Theme.MUTED));
        TextView pill = new TextView(a);
        top.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(pill, Ui.lp(-2, -2));
        root.addView(top);

        LinearLayout btns = new LinearLayout(a);
        Button bTest = Ui.button(a, "Test", Ui.GHOST, 12.5f);
        Button bSelect = Ui.button(a, "Select", Ui.PRIMARY, 12.5f);
        Button bAgain = Ui.button(a, "Test again", Ui.GHOST, 12.5f);
        btns.addView(bTest, Ui.lpw(dp(40), 0));
        btns.addView(bSelect, Ui.lpw(dp(40), dp(6)));
        btns.addView(bAgain, Ui.lpw(dp(40), dp(6)));
        root.addView(btns, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        TextView out = new TextView(a);
        root.addView(out, Ui.lp(-1, -2, 0, dp(10), 0, 0));

        list.addView(root, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        r.root = root;
        r.pill = pill;
        r.out = out;
        r.bTest = bTest;
        r.bSelect = bSelect;
        r.bAgain = bAgain;

        bTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (r.item.state != ModelStore.NONE) {
                    Ui.toast(a, "Already tested. Tap Test again to re-run.");
                    return;
                }
                ArrayList<Row> one = new ArrayList<Row>();
                one.add(r);
                probe(one);
            }
        });
        bAgain.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ArrayList<Row> one = new ArrayList<Row>();
                one.add(r);
                probe(one);
            }
        });
        bSelect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (r.item.state == ModelStore.NONE) {
                    Ui.toast(a, "Test it first");
                } else if (!r.item.usable()) {
                    Ui.toast(a, "That model didn't pass the test");
                } else {
                    Providers.setModel(a, Providers.activeId(a), r.item.name);
                    for (Row x : rows) apply(x);
                    updateSummary();
                    onChange.run();
                    Ui.toast(a, "Using " + r.item.name);
                }
            }
        });
        apply(r);
    }
}
