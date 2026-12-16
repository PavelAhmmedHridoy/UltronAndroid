package com.ultron.app;

import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;

public class ChatActivity extends ChatActivityP4 {
    void refreshChips() {
        chipBar.removeAllViews();
        Runnable clearMode = new Runnable() {
            @Override
            public void run() {
                mode = MODE_AUTO;
                refreshChips();
            }
        };
        if (mode == MODE_ASK) addChip("Ask now", Theme.CYAN, clearMode);
        if (mode == MODE_TASK) addChip("Task / alarm", Theme.AMBER, clearMode);
        if (mode == MODE_AGENT) addChip("Agent", Theme.GREEN, clearMode);
        for (final Attach.Item it : pending) {
            addChip(Attach.label(it), Theme.TEXT2, new Runnable() {
                @Override
                public void run() {
                    pending.remove(it);
                    refreshChips();
                }
            });
        }
        chipScroll.setVisibility(chipBar.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        input.setHint(mode == MODE_TASK ? "Remind me tomorrow at 8 am to\u2026"
            : (mode == MODE_AGENT ? "Describe what to build\u2026" : mode == MODE_ASK ? "Ask Ultron right now\u2026" : "Message Ultron\u2026"));
        updateSendState();
    }

    LinearLayout optionRow(final Dialog[] dlg, int icon, String title, String sub,
                                   boolean active, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackground(Theme.rect(this, active ? Theme.ACCENT_BG : Theme.SURFACE2, 16,
            active ? Theme.CYAN : Theme.BORDER_SOFT, active ? 1.5f : 1f));
        IconView ic = new IconView(this);
        ic.setType(icon);
        ic.setColor(active ? Theme.CYAN : Theme.TEXT2);
        row.addView(ic, Ui.lp(dp(22), dp(22), 0, 0, dp(14), 0));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(this, title, 15, Theme.TEXT));
        col.addView(Ui.text(this, sub, 12, Theme.MUTED));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        if (active) {
            IconView chk = new IconView(this);
            chk.setType(IconView.CHECK);
            chk.setColor(Theme.CYAN);
            row.addView(chk, Ui.lp(dp(22), dp(22)));
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (dlg[0] != null) dlg[0].dismiss();
                action.run();
            }
        });
        return row;
    }

    void openMore() {
        Ui.haptic(input, Store.haptics(this));
        final Dialog[] dlg = new Dialog[1];
        LinearLayout c = Sheet.container(this);
        c.addView(Ui.title(this, "Send as", 20, Theme.TEXT));
        c.addView(Ui.text(this, "Tell Ultron what your next message is.", 13, Theme.MUTED),
            Ui.lp(-1, -2, 0, dp(4), 0, dp(14)));
        c.addView(optionRow(dlg, IconView.SPARK, "Auto", "Ultron decides. Fine for everyday chat.",
            mode == MODE_AUTO, new Runnable() {
                @Override
                public void run() {
                    setMode(MODE_AUTO);
                }
            }), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        c.addView(optionRow(dlg, IconView.CHAT, "Ask now", "Immediate question. Answered right now, nothing is scheduled.",
            mode == MODE_ASK, new Runnable() {
                @Override
                public void run() {
                    setMode(MODE_ASK);
                }
            }), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        c.addView(optionRow(dlg, IconView.BOLT, "Task / alarm", "Reminder or to-do. Say when, e.g. tomorrow 8 am.",
            mode == MODE_TASK, new Runnable() {
                @Override
                public void run() {
                    setMode(MODE_TASK);
                }
            }), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        c.addView(optionRow(dlg, IconView.CHIP, "Agent",
            OrgEngine.running ? "Company is working. Tap to open."
                : "Your manager. Gives work to HR, team leaders and workers.",
            mode == MODE_AGENT, new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(ChatActivity.this, AgentChatActivity.class));
                }
            }), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        c.addView(Ui.label(this, "Attach"), Ui.lp(-1, -2, 0, dp(12), 0, dp(10)));
        c.addView(optionRow(dlg, IconView.COPY, "Files", "Photos, PDFs, text and code files.",
            false, new Runnable() {
                @Override
                public void run() {
                    pickFiles();
                }
            }), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        c.addView(optionRow(dlg, IconView.DASH, "Folder", "Reads every text file inside a folder.",
            false, new Runnable() {
                @Override
                public void run() {
                    pickFolder();
                }
            }), Ui.lp(-1, -2, 0, 0, 0, 0));
        dlg[0] = Sheet.show(this, c);
    }

    void runAgent(String goal) {
        if (goal.isEmpty()) {
            Ui.toast(this, "Describe what the agent should build");
            return;
        }
        if (CodeAgentService.running) {
            Ui.toast(this, "The agent is already working. Open + > Agent to watch it.");
            return;
        }
        if (Store.geminiKey(this).isEmpty()) {
            Ui.toast(this, "Add your Gemini API key in Settings first");
            openSettings();
            return;
        }
        mode = MODE_AUTO;
        refreshChips();
        input.setText("");
        long now = System.currentTimeMillis();
        putHistory("user", goal, now);
        addMessage("user", goal, now, true, false);
        String r = "Agent started. It plans, writes the files, runs and tests the page, and fixes its own bugs. "
            + "Watch it live on the Agent screen. Open + > Agent any time to come back.";
        putHistory("model", r, now + 1);
        addMessage("model", r, now + 1, true, false);
        updateEmpty();
        CodeAgentService.start(this, goal);
        startActivity(new Intent(this, CodeAgentActivity.class));
    }

    void pickFiles() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, REQ_FILES);
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(this, "No file picker found on this phone");
        }
    }

    void pickFolder() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(this, "No folder picker found on this phone");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if ((req != REQ_FILES && req != REQ_FOLDER) || res != RESULT_OK || data == null) return;
        final ArrayList<Uri> uris = new ArrayList<Uri>();
        ClipData cd = data.getClipData();
        if (req == REQ_FILES && cd != null) {
            for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        final boolean folder = req == REQ_FOLDER;
        Ui.toast(this, folder ? "Reading folder\u2026" : "Reading\u2026");
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Attach.Item> got = new ArrayList<Attach.Item>();
                for (Uri u : uris) got.add(folder ? Attach.readFolder(app, u) : Attach.readFile(app, u));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        addPending(got);
                    }
                });
            }
        }).start();
    }

    void addPending(ArrayList<Attach.Item> got) {
        String problem = "";
        String note = "";
        int added = 0;
        for (Attach.Item it : got) {
            if (!it.ok()) {
                if (problem.isEmpty()) problem = it.name + ": " + it.problem;
            } else if (pending.size() >= 8) {
                if (problem.isEmpty()) problem = "Up to 8 attachments per message";
            } else if (!it.b64.isEmpty() && inlineBytes() + it.bytes > 14 * 1024 * 1024) {
                if (problem.isEmpty()) problem = "Too many large images or PDFs (14 MB max per message)";
            } else {
                pending.add(it);
                added++;
                if (it.folder && it.skipped > 0 && note.isEmpty()) {
                    note = it.skipped + " files left out (binary, large or over the limit)";
                }
            }
        }
        if (added > 0 && (mode == MODE_TASK || mode == MODE_AGENT)) mode = MODE_ASK;
        refreshChips();
        if (!problem.isEmpty()) Ui.toast(this, problem);
        else if (!note.isEmpty()) Ui.toast(this, note);
    }
}
