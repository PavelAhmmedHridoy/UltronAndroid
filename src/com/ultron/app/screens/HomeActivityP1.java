package com.ultron.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

abstract class HomeActivityP1 extends HomeActivityP0 {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_home);

        head = (UltronHeadView) findViewById(R.id.head);
        status = (TextView) findViewById(R.id.status);
        txUser = (TextView) findViewById(R.id.tx_user);
        txAi = (TextView) findViewById(R.id.tx_ai);
        pill = (TextView) findViewById(R.id.pill);
        micBtn = (FrameLayout) findViewById(R.id.mic_btn);
        micIcon = (IconView) findViewById(R.id.mic_icon);

        voice = new Voice(this, new Voice.Listener() {
            @Override
            void onState(int s) {
                if (busy) return;
                if (s == Voice.LISTENING) setMode(UltronHeadView.LISTEN);
                else if (s == Voice.SPEAKING) setMode(UltronHeadView.SPEAK);
                else setMode(UltronHeadView.IDLE);
            }

            @Override
            void onPartial(String text) {
                txUser.setText("“" + text + "”");
            }

            @Override
            void onLevel(float level) {
                head.setLevel(level);
            }

            @Override
            void onFinal(String text) {
                ask(text);
            }

            @Override
            void onError(String message) {
                if (message != null && message.startsWith("I didn't catch") && loop && !paused) {
                    if (!busy) setMode(UltronHeadView.IDLE);
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (loop && !busy && !paused && voice.state() == Voice.IDLE) beginListening();
                        }
                    }, 700);
                    return;
                }
                loop = false;
                if (!busy) setMode(UltronHeadView.IDLE);
                status.setText(message);
            }

            @Override
            void onSpeakDone() {
                if (!busy) setMode(UltronHeadView.IDLE);
                if (loop && Store.handsFree(HomeActivityP1.this) && !paused) {
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (loop && !busy && !paused && voice.state() == Voice.IDLE) beginListening();
                        }
                    }, 450);
                }
            }
        });

        micBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMic();
            }
        });

        head.setAlpha(0f);
        head.animate().alpha(1f).setDuration(900).start();
        View welcome = findViewById(R.id.welcome);
        ((TextView) welcome).setText(Mood.greeting());
        micBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                int act = e.getActionMasked();
                if (act == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                } else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                }
                return false;
            }
        });
        welcome.setAlpha(0f);
        welcome.setTranslationY(Ui.dp(this, 12));
        welcome.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(700)
            .setInterpolator(new DecelerateInterpolator()).start();

        setMode(UltronHeadView.IDLE);
        TabBar.attach(this, TabBar.HOME);
        attachChips();
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        paused = false;
        if (BgPower.on(this)) AgentService.ensure(this); // keep Phone Control on if the user left it on
        AssistantService.ensure(this);
        WorkerService.ensure(this);
        LiveService.ensure(this);
        if (BgPower.on(this)) OrgService.ensure(this);
        if (Store.key(this).isEmpty()) {
            Ui.stylePill(pill, "Not connected", Theme.RED, Theme.RED_BG);
        } else if (Store.verified(this)) {
            Ui.stylePill(pill, "Online", Theme.GREEN, Theme.GREEN_BG);
        } else {
            Ui.stylePill(pill, "Key not tested", Theme.AMBER, Theme.AMBER_BG);
        }
    }

    @Override
    protected void onPause() {
        paused = true;
        if (WakeWord.enabled(this) || (loop && Store.handsFree(this))) VoiceHub.start(this);
        loop = false;
        handler.removeCallbacksAndMessages(null);
        voice.cancelListening();
        voice.stopSpeaking();
        if (!busy) setMode(UltronHeadView.IDLE);
        super.onPause();
        VoiceHub.hold(false);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        voice.destroy();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != Voice.REQ_MIC) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            beginListening();
        } else {
            status.setText("Microphone permission denied. Allow it in Android settings to talk to me.");
        }
    }

    void attachChips() {
        chipsRow = SuggestionRow.attach(this, R.id.chips, new SuggestionRow.OnPick() {
            @Override
            public void onPick(String text) {
                if (busy || voice.state() != Voice.IDLE) return;
                if (Store.key(HomeActivityP1.this).isEmpty()) {
                    Ui.toast(HomeActivityP1.this, "Connect your API key first");
                    return;
                }
                ask(text);
            }
        });
    }
}
