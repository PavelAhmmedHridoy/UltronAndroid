package com.ultron.app;

import android.app.Activity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;

abstract class ModelsPanelP1 {
    abstract void render();

    static final class Row {
        ModelStore.Item item;
        boolean testing;
        LinearLayout root;
        TextView pill;
        TextView out;
        Button bTest;
        Button bSelect;
        Button bAgain;
    }

    Activity a;

    Runnable onChange;

    TextView activeLbl;

    TextView summary;

    Button findBtn;

    Button allBtn;

    LinearLayout list;

    ArrayList<Row> rows = new ArrayList<Row>();

    boolean busy = false;

    int dp(float v) {
        return Ui.dp(a, v);
    }

    void reload() {
        rows.clear();
        for (ModelStore.Item it : ModelStore.load(a)) {
            Row r = new Row();
            r.item = it;
            rows.add(r);
        }
        render();
    }

    void persist() {
        ArrayList<ModelStore.Item> items = new ArrayList<ModelStore.Item>();
        for (Row r : rows) items.add(r.item);
        ModelStore.save(a, items);
    }

    void setBusy(boolean b) {
        busy = b;
        findBtn.setAlpha(b ? 0.5f : 1f);
        findBtn.setEnabled(!b);
    }

    void updateSummary() {
        activeLbl.setText("Active   " + Providers.model(a, Providers.activeId(a)));
        if (!Providers.configured(a, Providers.activeId(a))) {
            summary.setText("Save an API key above to find models.");
            return;
        }
        int tested = 0;
        int usable = 0;
        for (Row r : rows) {
            if (r.item.state != ModelStore.NONE) tested++;
            if (r.item.usable()) usable++;
        }
        if (rows.isEmpty()) {
            summary.setText("No saved models for this key yet. Tap Find models.");
        } else {
            summary.setText(rows.size() + " models · " + tested + " tested · " + usable + " usable");
        }
        int untested = rows.size() - tested;
        allBtn.setText(untested > 0 ? "Test all untested (" + untested + ")" : "All models tested ✓");
        allBtn.setAlpha(untested > 0 ? 1f : 0.5f);
    }

    // ---------- find ----------

    static int rank(String n) {
        if (n.contains("flash-lite")) return 0;
        if (n.contains("flash")) return 1;
        return 2;
    }

    void findModels() {
        if (busy) return;
        final String pid = Providers.activeId(a); final String key = Providers.key(a, pid);
        if (!Providers.configured(a, pid)) {
            Ui.toast(a, "Save an API key first");
            return;
        }
        setBusy(true);
        summary.setText("Fetching model list …");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<String[]> cands = new ArrayList<String[]>();
                String[] skip = {"tts", "image", "embed", "live", "audio", "robotics", "computer", "vision", "imagen", "veo", "aqa", "whisper", "dall-e", "moderation", "transcribe", "rerank", "realtime"};
                try {
                    if (!Providers.GEMINI.equals(pid)) {
                        for (String id : ModelFinder.openAi(Providers.url(a, pid), key, Providers.model(a, pid))) {
                            boolean bad = false;
                            for (String s : skip) {
                                if (id.toLowerCase(Locale.ROOT).contains(s)) bad = true;
                            }
                            if (!bad) cands.add(new String[]{id, id});
                        }
                    } else {
                    JSONArray all = Api.listModels(key);
                    for (int i = 0; i < all.length(); i++) {
                        JSONObject m = all.optJSONObject(i);
                        if (m == null) continue;
                        String name = m.optString("name").replace("models/", "");
                        if (!name.startsWith("gemini")) continue;
                        JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                        boolean canChat = false;
                        if (methods != null) {
                            for (int j = 0; j < methods.length(); j++) {
                                if ("generateContent".equals(methods.optString(j))) canChat = true;
                            }
                        }
                        if (!canChat) continue;
                        boolean bad = false;
                        for (String s : skip) {
                            if (name.contains(s)) bad = true;
                        }
                        if (bad) continue;
                        cands.add(new String[]{name, m.optString("displayName", name)});
                    }
                    }
                } catch (final Exception e) {
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            summary.setText("✗ " + e.getMessage());
                            setBusy(false);
                        }
                    });
                    return;
                }
                Collections.sort(cands, new Comparator<String[]>() {
                    @Override
                    public int compare(String[] x, String[] y) {
                        int d = rank(x[0]) - rank(y[0]);
                        return d != 0 ? d : x[0].compareTo(y[0]);
                    }
                });
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ArrayList<Row> fresh = new ArrayList<Row>();
                        for (String[] c : cands) {
                            Row found = null;
                            for (Row old : rows) {
                                if (old.item.name.equals(c[0])) found = old;
                            }
                            if (found == null) {
                                found = new Row();
                                found.item = new ModelStore.Item();
                                found.item.name = c[0];
                            }
                            found.item.display = c[1];
                            fresh.add(found);
                        }
                        rows.clear();
                        rows.addAll(fresh);
                        render();
                        persist();
                        setBusy(false);
                        if (rows.isEmpty()) summary.setText("No chat models found for this key.");
                    }
                });
            }
        }).start();
    }

    // ---------- probing ----------

    static String shorten(String m) {
        if (m == null) return "";
        return m.length() > 160 ? m.substring(0, 160) + "…" : m;
    }
}
