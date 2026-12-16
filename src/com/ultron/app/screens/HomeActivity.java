package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class HomeActivity extends HomeActivityP1 {
    void beginListening() {
        if (Store.key(this).isEmpty()) {
            loop = false;
            setMode(UltronHeadView.IDLE);
            status.setText("Connect your API key in Settings first.");
            Ui.toast(this, "Connect your API key first");
            return;
        }
        if (!voice.hasPermission()) {
            voice.requestPermission();
            return;
        }
        voice.listen();
    }

    // ---------- history (shared with the Chat tab) ----------

    JSONArray loadHistory() {
        try {
            return new JSONArray(Store.history(this));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    void putHistory(String role, String text) {
        JSONArray h = loadHistory();
        try {
            h.put(new JSONObject().put("role", role).put("text", text).put("t", System.currentTimeMillis()));
        } catch (JSONException e) {
            // ignore
        }
        Store.setHistory(this, h.toString());
    }

    void dropLastUser() {
        JSONArray h = loadHistory();
        if (h.length() > 0) {
            h.remove(h.length() - 1);
            Store.setHistory(this, h.toString());
        }
    }

    JSONArray buildContents() {
        JSONArray h = loadHistory();
        JSONArray out = new JSONArray();
        int start = Math.max(0, h.length() - MAX_CONTEXT);
        for (int i = start; i < h.length(); i++) {
            JSONObject m = h.optJSONObject(i);
            if (m == null) continue;
            String role = m.optString("role");
            if (out.length() == 0 && !"user".equals(role)) continue;
            out.put(Api.msg(role, m.optString("text")));
        }
        return out;
    }

    // ---------- asking ----------

    void cancelRequest() {
        requestId++;
        busy = false;
        loop = false;
        dropLastUser();
        txAi.setText("");
        setMode(UltronHeadView.IDLE);
    }

    String friendly(Api.ApiException e) {
        if (e.code == 401 || e.code == 403) return "Your key was rejected. Check it in Settings.";
        if (e.code == 429) return "Rate limit reached. Wait a moment, or pick another model.";
        if (e.code == 404) return "This model isn't available. Pick another one in Settings.";
        return e.getMessage();
    }

    void ask(final String text) {
        final String key = Store.key(this);
        busy = true;
        txUser.setText("“" + text + "”");
        txAi.setText("");
        setMode(UltronHeadView.THINK);
        putHistory("user", text);

        final int id = ++requestId;
        final JSONArray contents = buildContents();
        final String model = Store.model(this);
        final String system = Persona.voiceSystem(this);
        final float temp = Store.temp(this);

        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = null;
                String err = null;
                try {
                    reply = AgentService.generate(HomeActivity.this, key, model, contents, system + AgentService.chatRules() + Lang.aiRule(HomeActivity.this), temp);
                } catch (Api.ApiException e) {
                    err = friendly(e);
                } catch (Exception e) {
                    err = "Network error: " + e.getMessage();
                }
                final String r = reply;
                final String er = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (id != requestId) return;
                        busy = false;
                        if (er != null) {
                            dropLastUser();
                            loop = false;
                            setMode(UltronHeadView.IDLE);
                            status.setText(er);
                            return;
                        }
                        if (r != null && r.startsWith("(No reply")) {
                            dropLastUser();
                            loop = false;
                            setMode(UltronHeadView.IDLE);
                            status.setText("I got an empty answer. Try again, or pick another model.");
                            return;
                        }
                        putHistory("model", r);
                        if (paused) {
                            setMode(UltronHeadView.IDLE);
                            return;
                        }
                        txAi.setText(Voice.clean(r));
                        voice.speak(Voice.clean(r));
                    }
                });
            }
        }).start();
    }
}
