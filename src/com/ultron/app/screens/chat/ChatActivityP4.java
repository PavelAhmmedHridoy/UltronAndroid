package com.ultron.app;

import android.view.View;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;

abstract class ChatActivityP4 extends ChatActivityP3 {
    abstract void runAgent(String goal);

    void finishTyper() {
        if (typer != null) {
            handler.removeCallbacks(typer);
            typer = null;
            if (typerView != null && typerFull != null) typerView.setText(typerFull);
        }
    }

    // ---------- sending ----------

    void setBusy(boolean b) {
        busy = b;
        sendIcon.setType(b ? IconView.STOP : IconView.SEND);
        headerOrb.setThinking(b);
        updateSendState();
    }

    void rollbackLastUser() {
        if (history.length() > 0) {
            history.remove(history.length() - 1);
            Store.setHistory(this, history.toString());
        }
        if (lastUserRow != null) {
            messages.removeView(lastUserRow);
            lastUserRow = null;
        }
    }

    void restoreInput(String text) {
        input.setText(text);
        input.setSelection(input.getText().length());
    }

    void cancelRequest() {
        requestId++;
        hideTyping();
        setBusy(false);
        String t = lastUserText;
        rollbackLastUser();
        restoreInput(t);
        restoreSend();
        updateEmpty();
        voice.stopSpeaking();
        Ui.toast(this, "Stopped");
    }

    String friendly(Api.ApiException e) {
        String hint;
        if (e.code == 401 || e.code == 403) hint = "Your key was rejected. Open Settings and tap Test API.";
        else if (e.code == 429) hint = "Rate limit or free quota reached. Wait a bit or pick another model.";
        else if (e.code == 404) hint = "This model isn't available. Pick another one.";
        else if (e.code == 400) hint = "Bad request. Check your API key in Settings.";
        else hint = "";
        return "⚠ " + e.getMessage() + (hint.isEmpty() ? "" : "\n\n" + hint);
    }

    void send(String raw) {
        send(raw, false);
    }

    void send(String raw, boolean viaVoice) {
        String typed = raw.trim();
        if (busy) return;
        if (typed.isEmpty() && pending.isEmpty()) return;
        if (typed.isEmpty() && mode == MODE_TASK) {
            Ui.toast(this, "Say what the task is and when");
            return;
        }
        final String key = Store.key(this);
        if (key.isEmpty()) {
            Ui.toast(this, "Connect your API key first");
            openSettings();
            return;
        }
        final String text = typed.isEmpty() ? "Look at the attached and tell me what it is, with the key points." : typed;
        final int sendMode = mode;
        if (sendMode == MODE_AGENT) {
            runAgent(typed);
            return;
        }
        final ArrayList<Attach.Item> files = new ArrayList<Attach.Item>(pending);
        lastMode = sendMode;
        lastFiles = files;
        mode = MODE_AUTO;
        pending.clear();
        refreshChips();

        finishTyper();
        voice.stopSpeaking();
        voiceTurn = viaVoice;
        if (errorRow != null) {
            messages.removeView(errorRow);
            errorRow = null;
        }
        Ui.haptic(sendBtn, Store.haptics(this));
        input.setText("");

        long now = System.currentTimeMillis();
        String shown = files.isEmpty() ? text : text + "\n\n" + Attach.labels(files);
        putHistory("user", shown, now, Attach.context(files, Attach.MAX_CTX));
        lastUserRow = addMessage("user", shown, now, true, false);
        lastUserText = typed;
        updateEmpty();
        setBusy(true);
        showTyping();

        final int id = ++requestId;
        final JSONArray contents = buildContents();
        if (!files.isEmpty()) {
            try {
                contents.put(contents.length() - 1, Attach.message(shown, files));
            } catch (Exception e) {
                // keep the text-only version
            }
        }
        final String model = Store.model(this);
        final String base = viaVoice ? Persona.voiceSystem(this) : Persona.system(this);
        final String system = base + TaskAI.chatRules();
        final String askSystem = base + "\n\nThe user chose ASK NOW: this is an immediate question. Answer it right now. "
            + "Never create, offer or mention reminders, alarms or tasks unless they explicitly ask about them." + Lang.aiRule(this);
        final float temp = Store.temp(this);
        // Attachments mean a question about the files, so never auto-create a task from them.
        final int fm = (sendMode == MODE_AUTO && !files.isEmpty()) ? MODE_ASK : sendMode;

        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = null;
                String err = null;
                try {
                    if (fm == MODE_TASK) reply = makeTask(key, model, text);
                    else if (fm == MODE_ASK) reply = Api.generate(key, model, contents, askSystem, temp);
                    else reply = TaskAI.chat(ChatActivityP4.this, key, model, contents, system, temp, text);
                } catch (Api.ApiException e) {
                    err = friendly(e);
                } catch (Exception e) {
                    err = "⚠ Network error: " + e.getMessage();
                }
                final String r = reply;
                final String er = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (id != requestId) return;
                        hideTyping();
                        setBusy(false);
                        if (er == null) {
                            long t = System.currentTimeMillis();
                            putHistory("model", r, t);
                            addMessage("model", r, t, true, Store.typewriter(ChatActivityP4.this));
                            if (Store.voiceReply(ChatActivityP4.this) || voiceTurn) {
                                voice.speak(Voice.clean(r));
                            }
                        } else {
                            rollbackLastUser();
                            restoreInput(text);
                            restoreSend();
                            addErrorRow(er);
                            updateEmpty();
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- send modes and attachments ----------

    /** TASK mode: always saves one task or alarm and never chats. Runs on a background thread. */
    String makeTask(String key, String model, String text) throws Exception {
        String raw = Api.generate(key, model, Api.single(text), TaskAI.parserPrompt(), 0.2f);
        Task t = TaskAI.parse(raw);
        if (t == null) {
            throw new Api.ApiException(0, "I couldn't turn that into a task. Try: \"Remind me tomorrow at 8 am to call Sam\".");
        }
        TaskStore.add(this, t);
        if (t.remind) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    TaskAI.askPermission(ChatActivityP4.this);
                }
            });
        }
        String line = (t.remind ? "\u23F0 Alarm set: " : "\u2713 Task added: ") + t.title
            + " \u00B7 " + TaskStore.describe(t.due);
        if (!t.question.isEmpty()) line += "\nI will answer aloud at that time: " + t.question;
        return line;
    }

    void restoreSend() {
        mode = lastMode;
        pending.clear();
        if (lastFiles != null) pending.addAll(lastFiles);
        refreshChips();
    }

    void setMode(int m) {
        mode = m;
        if ((m == MODE_TASK || m == MODE_AGENT) && !pending.isEmpty()) {
            pending.clear();
            Ui.toast(this, "Files removed. Tasks don't use attachments.");
        }
        refreshChips();
    }

    int inlineBytes() {
        int n = 0;
        for (Attach.Item it : pending) n += it.bytes;
        return n;
    }

    void addChip(String label, int color, final Runnable onRemove) {
        TextView t = Ui.text(this, label + "  \u00D7", 12.5f, color);
        t.setTypeface(Theme.medium());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setMaxWidth(dp(230));
        t.setBackground(Theme.rect(this, Theme.SURFACE2, 20, color, 1f));
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRemove.run();
            }
        });
        chipBar.addView(t, Ui.lp(-2, -2, 0, 0, dp(8), 0));
    }
}
