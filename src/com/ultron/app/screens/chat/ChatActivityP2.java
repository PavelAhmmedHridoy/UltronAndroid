package com.ultron.app;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

abstract class ChatActivityP2 extends ChatActivityP1 {
    abstract View addMessage( String role, String text, long t, boolean animate, boolean typewriter);
    abstract void buildChips();
    abstract void cancelRequest();
    abstract void loadHistory();
    abstract void newChat();
    abstract void openMore();
    abstract void putHistory(String role, String text, long t);
    abstract void putHistory(String role, String text, long t, String ctx);
    abstract void refreshChips();
    abstract void send(String raw);
    abstract void send(String raw, boolean viaVoice);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        messages = findViewById(R.id.messages);
        scroll = findViewById(R.id.scroll);
        input = findViewById(R.id.input);
        sendBtn = findViewById(R.id.btn_send);
        sendIcon = findViewById(R.id.send_icon);
        headerOrb = findViewById(R.id.header_orb);
        modelLabel = findViewById(R.id.model_label);
        modelDot = findViewById(R.id.model_dot);
        empty = findViewById(R.id.empty);
        emptySub = findViewById(R.id.empty_sub);
        emptyBtn = findViewById(R.id.empty_btn);
        chips = findViewById(R.id.chips);
        micBg = findViewById(R.id.mic_bg);
        micIcon = findViewById(R.id.mic_icon);
        chipScroll = findViewById(R.id.chip_scroll);
        chipBar = findViewById(R.id.chip_bar);

        voice = new Voice(this, new Voice.Listener() {
            @Override
            void onState(int s) {
                boolean on = s != Voice.IDLE;
                micBg.setBackgroundResource(on ? R.drawable.btn_send : R.drawable.btn_mic);
                micIcon.setType(s == Voice.IDLE ? IconView.MIC : (s == Voice.LISTENING ? IconView.MIC : IconView.STOP));
                micIcon.setColor(on ? 0xFFFFFFFF : Theme.CYAN);
            }

            @Override
            void onPartial(String text) {
                input.setText(text);
                input.setSelection(input.getText().length());
            }

            @Override
            void onFinal(String text) {
                send(text, true);
            }

            @Override
            void onError(String message) {
                Ui.toast(ChatActivityP2.this, message);
            }
        });
        findViewById(R.id.btn_mic).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMic();
            }
        });

        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (busy) cancelRequest();
                else send(input.getText().toString());
            }
        });
        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings();
            }
        });
        emptyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings();
            }
        });
        findViewById(R.id.btn_new).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newChat();
            }
        });
        findViewById(R.id.model_pill).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sheet.models(ChatActivityP2.this, new Runnable() {
                    @Override
                    public void run() {
                        refreshHeader();
                    }
                });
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

        findViewById(R.id.btn_more).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMore();
            }
        });

        buildChips();
        loadHistory();
        agentListener = new AgentService.ResultListener() {
            @Override
            public void onResult(final String text) {
                ChatActivityP2.this.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        long t = System.currentTimeMillis();
                        if (!busy) putHistory("model", text, t);
                        addMessage("model", text, t, true, false);
                        updateEmpty();
                    }
                });
            }
        };
        AgentService.resultListener = agentListener;
        refreshChips();
        TabBar.attach(this, TabBar.CHAT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        refreshHeader();
        updateEmpty();
    }

    @Override
    protected void onPause() {
        voice.cancelListening();
        voice.stopSpeaking();
        super.onPause();
        VoiceHub.hold(false);
    }

    @Override
    protected void onDestroy() {
        if (AgentService.resultListener == agentListener) AgentService.resultListener = null;
        handler.removeCallbacksAndMessages(null);
        voice.destroy();
        super.onDestroy();
    }

    void onMic() {
        Ui.haptic(micBg, Store.haptics(this));
        if (voice.state() == Voice.SPEAKING) {
            voice.stopSpeaking();
            return;
        }
        if (voice.state() == Voice.LISTENING) {
            voice.stopListening();
            return;
        }
        if (busy) return;
        if (Store.key(this).isEmpty()) {
            Ui.toast(this, "Connect your API key first");
            openSettings();
            return;
        }
        if (!voice.hasPermission()) {
            voice.requestPermission();
            return;
        }
        voice.listen();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != Voice.REQ_MIC) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            voice.listen();
        } else {
            Ui.toast(this, "Microphone permission denied");
        }
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    void openSettings() {
        TabBar.go(this, TabBar.CHAT, TabBar.SETTINGS);
    }

    void refreshHeader() {
        modelLabel.setText(Store.model(this));
        boolean hasKey = !Store.key(this).isEmpty();
        modelDot.setBackground(Theme.oval(hasKey ? Theme.GREEN : Theme.AMBER));
    }

    void updateSendState() {
        boolean has = input.getText().toString().trim().length() > 0 || !pending.isEmpty();
        sendBtn.setAlpha(busy || has ? 1f : 0.45f);
    }

    void updateEmpty() {
        boolean noKey = Store.key(this).isEmpty();
        empty.setVisibility(history.length() == 0 ? View.VISIBLE : View.GONE);
        emptySub.setText(noKey ? "Connect your Gemini API key to unlock Ultron."
            : "Ask anything. I'll remember our conversation.");
        emptyBtn.setVisibility(noKey ? View.VISIBLE : View.GONE);
        chips.setVisibility(noKey ? View.GONE : View.VISIBLE);
    }
}
