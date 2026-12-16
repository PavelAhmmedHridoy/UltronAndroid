package com.ultron.app;

import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class VoiceSettingsActivity extends PageActivity {
    private Voice voice;
    private TextView lines;
    private TextView heard;
    private Button testBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected String pageTitle() {
        return "Voice";
    }

    @Override
    protected String pageSubtitle() {
        return "Test the mic, then tune how Ultron sounds";
    }

    @Override
    protected void build(LinearLayout c) {
        voice = new Voice(this, new Voice.Listener() {
            @Override
            void onState(int s) {
                updateButton();
            }

            @Override
            void onPartial(String text) {
                showHeard("Hearing…  " + text, Theme.MUTED, Theme.GRAY_BG);
            }

            @Override
            void onFinal(String text) {
                showHeard("✓ I heard:  “" + text + "”", Theme.GREEN, Theme.GREEN_BG);
                refreshDiag();
            }

            @Override
            void onError(String message) {
                showHeard("✗ " + message, Theme.RED, Theme.RED_BG);
                refreshDiag();
            }
        });

        c.addView(Ui.label(this, "Voice check"), Ui.lp(-2, -2, dp(4), 0, 0, dp(8)));
        LinearLayout card = Ui.card(this);
        c.addView(card, Ui.lp(-1, -2));

        lines = Ui.text(this, "", 13.5f, Theme.TEXT2);
        lines.setLineSpacing(0, 1.25f);
        card.addView(lines);

        testBtn = Ui.button(this, "Test microphone", Ui.PRIMARY, 14.5f);
        card.addView(testBtn, Ui.lp(-1, dp(48), 0, dp(14), 0, 0));
        heard = new TextView(this);
        heard.setVisibility(View.GONE);
        card.addView(heard, Ui.lp(-1, -2, 0, dp(12), 0, 0));
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onTest();
            }
        });

        new VoicePanel(this, c, voice);

        refreshDiag();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refreshDiag();
            }
        }, 1200);
    }

    private void onTest() {
        if (voice.state() == Voice.LISTENING) {
            voice.stopListening();
            return;
        }
        if (voice.state() == Voice.SPEAKING) {
            voice.stopSpeaking();
            return;
        }
        if (!voice.hasPermission()) {
            voice.requestPermission();
            return;
        }
        showHeard("Listening…  say something", Theme.CYAN, Theme.ACCENT_BG);
        voice.listen();
    }

    private void updateButton() {
        if (voice == null || testBtn == null) return;
        int s = voice.state();
        testBtn.setText(s == Voice.LISTENING ? "Listening…  tap to stop"
            : (s == Voice.SPEAKING ? "Speaking…  tap to stop" : "Test microphone"));
    }

    private void showHeard(String s, int fg, int bg) {
        heard.setVisibility(View.VISIBLE);
        heard.setText(s);
        heard.setTextSize(13.5f);
        heard.setTextColor(fg);
        heard.setBackground(Theme.rect(this, bg, 14, 0, 0));
        heard.setPadding(dp(14), dp(12), dp(14), dp(12));
    }

    private void refreshDiag() {
        if (voice == null || lines == null) return;
        boolean perm = voice.hasPermission();
        boolean rec = voice.recognitionAvailable();
        String tts = voice.ttsStatus();
        String ttsMark = "ready".equals(tts) ? "✓" : ("loading".equals(tts) ? "…" : "✗");
        String ttsText = "ready".equals(tts) ? "ready"
            : ("loading".equals(tts) ? "starting up" : "no text-to-speech engine found");
        lines.setText((perm ? "✓" : "✗") + "  Microphone permission: "
            + (perm ? "allowed" : "not allowed (tap Test to grant)") + "\n"
            + (rec ? "✓" : "✗") + "  Speech recognition: "
            + (rec ? "available" : "missing (install or enable the Google app)") + "\n"
            + ttsMark + "  Voice output: " + ttsText);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != Voice.REQ_MIC) return;
        refreshDiag();
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            onTest();
        } else {
            Ui.toast(this, "Microphone permission denied");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        refreshDiag();
    }

    @Override
    protected void onPause() {
        if (voice != null) {
            voice.cancelListening();
            voice.stopSpeaking();
        }
        super.onPause();
        VoiceHub.hold(false);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (voice != null) voice.destroy();
        super.onDestroy();
    }
}
