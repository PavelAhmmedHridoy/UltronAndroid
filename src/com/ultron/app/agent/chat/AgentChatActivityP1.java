package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * Chat with Ultron the manager. Same look as the normal chat, but this one is only for the agent:
 * it answers, sets reminders through Task AI, or hands big goals to the company (HR > leaders > workers).
 * A pinned card at the top shows the live progress of the project.
 */

abstract class AgentChatActivityP1 extends Activity {
    abstract void buildChips();
    abstract void newChat();
    abstract void refreshStatus();
    abstract void renderCard();
    abstract void setBusy(boolean b);
    abstract void syncChat();
    abstract void updateSendState();

    static final String[] SUGGESTIONS = {
        "This month we are going to create dark chocolate",
        "Remind me to check the factory report at 6 pm",
        "What is conching in chocolate making?"
    };

    LinearLayout messages;

    LinearLayout cardSlot;

    LinearLayout chips;

    ScrollView scroll;

    EditText input;

    View sendBtn;

    View empty;

    IconView sendIcon;

    OrbView headerOrb;

    TextView statusLine;

    TextView emptySub;

    Button emptyBtn;

    Handler handler = new Handler(Looper.getMainLooper());

    int shown = 0;

    boolean busy = false;

    AgentService.ResultListener phoneListener;

    View typingRow;

    String cardSig = "";

    boolean expanded = false;

    int openDept = -1;

    Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                syncChat();
                refreshStatus();
                String sig = AgentService.step + "|" + OrgStore.version() + "|" + OrgEngine.doing + "|" + OrgEngine.running + "|"
                    + expanded + "|" + openDept;
                if (!sig.equals(cardSig)) {
                    cardSig = sig;
                    renderCard();
                }
            } catch (Throwable t) {
                WorkerLog.err(AgentChatActivityP1.this, "agent chat tick", t);
            }
            handler.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_agent_chat);

        messages = findViewById(R.id.messages);
        cardSlot = findViewById(R.id.card_slot);
        chips = findViewById(R.id.chips);
        scroll = findViewById(R.id.scroll);
        input = findViewById(R.id.input);
        sendBtn = findViewById(R.id.btn_send);
        sendIcon = findViewById(R.id.send_icon);
        headerOrb = findViewById(R.id.header_orb);
        statusLine = findViewById(R.id.status_line);
        empty = findViewById(R.id.empty);
        emptySub = findViewById(R.id.empty_sub);
        emptyBtn = findViewById(R.id.empty_btn);

        headerOrb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AgentChatActivityP1.this, SettingsActivity.class));
            }
        });
        emptyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AgentChatActivityP1.this, SettingsActivity.class));
            }
        });
        findViewById(R.id.btn_new).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newChat();
            }
        });
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (busy) setBusy(false);
                else send(input.getText().toString());
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                updateSendState();
            }
        });
        buildChips();
        syncChat();
        refreshStatus();
        renderCard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        OrgService.ensure(this);
        phoneListener = new AgentService.ResultListener() {
            @Override
            public void onResult(String text) {
                OrgStore.post(AgentChatActivityP1.this, "model", text);
            }
        };
        AgentService.resultListener = phoneListener;
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        if (AgentService.resultListener == phoneListener) AgentService.resultListener = null;
        handler.removeCallbacks(tick);
        super.onPause();
        VoiceHub.hold(false);
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    // ---------- sending ----------

    void send(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty() || busy) return;
        input.setText("");
        OrgStore.post(this, "user", text);
        syncChat();
        String low = text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+$", "").trim();
        if (low.equals("pause") || low.equals("stop") || low.equals("pause the project") || low.equals("stop the project")) {
            doPause();
        } else if (low.equals("resume") || low.equals("continue")) {
            doResume();
        } else if (low.equals("status") || low.equals("report") || low.equals("progress")) {
            reply(OrgEngine.statusText(this));
        } else {
            setBusy(true);
            AgentControl.command(this, text, new AgentControl.Done() {
                @Override
                public void onDone(String route) {
                    setBusy(false);
                    syncChat();
                    refreshStatus();
                    renderCard();
                }
            });
        }
    }

    void reply(String text) {
        OrgStore.post(this, "model", text);
        syncChat();
    }

    void doPause() {
        if (!OrgStore.exists(this) || OrgStore.finished(this)) {
            reply("There is no running project to pause.");
            return;
        }
        OrgService.pause(this);
        reply("\u23F8 Pausing after the step in progress. Say \"resume\" when you want me to continue.");
        renderCard();
    }

    void doResume() {
        if (!OrgStore.exists(this) || OrgStore.finished(this)) {
            reply("There is no unfinished project to resume.");
            return;
        }
        OrgService.start(this);
        reply("\u25B6 Resuming where we stopped.");
        renderCard();
    }
}
