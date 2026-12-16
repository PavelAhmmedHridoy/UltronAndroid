package com.ultron.app;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Screen share with Ultron. Captures the screen and floats an orb. Tap the orb for a chat panel: type, tap a
 * quick button, or use the mic. Ultron looks at the newest screenshot, replies in the panel and aloud.
 */

abstract class ScreenShareServiceP4 extends ScreenShareServiceP3 {
    void setPanelFocusable(boolean f) {
        if (panelLp == null || panel == null) return;
        if (f) panelLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else panelLp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        try {
            wm.updateViewLayout(panel, panelLp);
        } catch (Exception e) {
            // window gone
        }
    }

    void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null && input != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
        setPanelFocusable(false);
    }

    void openPanel() {
        hideCard();
        panelOpen = true;
        panel.setVisibility(View.VISIBLE);
        bubble.setVisibility(View.GONE);
        scrollDown();
    }

    void closePanel() {
        hideKeyboard();
        panelOpen = false;
        panel.setVisibility(View.GONE);
        bubble.setVisibility(View.VISIBLE);
    }

    TextView addMsg(boolean user, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14.5f);
        tv.setLineSpacing(0, 1.12f);
        tv.setTextColor(user ? 0xFFFFFFFF : Theme.TEXT);
        tv.setBackgroundResource(user ? R.drawable.bubble_user : R.drawable.bubble_bot);
        tv.setPadding(dp(14), dp(9), dp(14), dp(9));
        tv.setMaxWidth((int) (panelW * 0.84f));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(user ? Gravity.END : Gravity.START);
        row.addView(tv, new LinearLayout.LayoutParams(-2, -2));
        msgs.addView(row, Ui.lp(-1, -2, 0, dp(8), 0, 0));
        scrollDown();
        if (!user && !panelOpen && !"\u2026".equals(text)) showCard(text);
        return tv;
    }

    void scrollDown() {
        if (scroll == null) return;
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    void setState(int s) {
        state = s;
        boolean busy = s == 1 || s == 2;
        if (orb != null) orb.setThinking(busy);
        main.removeCallbacks(autoHide);
        if (s == 0 && !panelOpen) main.postDelayed(autoHide, 12000);
        if (miniOrb != null) miniOrb.setThinking(busy);
        if (statusTxt != null) {
            String[] t = {"\u25CF  Watching your screen", "\u25CF  Listening\u2026",
                "\u25CF  Looking at your screen\u2026", "\u25CF  Speaking \u00B7 tap the mic to stop"};
            int[] col = {Theme.GREEN, Theme.CYAN, Theme.AMBER, 0xFFA78BFA};
            statusTxt.setText(t[s]);
            statusTxt.setTextColor(col[s]);
        }
        if (micIcon != null && micBg != null) {
            boolean on = s == 1 || s == 3;
            micBg.setBackgroundResource(on ? R.drawable.btn_send : R.drawable.btn_mic);
            micIcon.setType(on ? IconView.STOP : IconView.MIC);
            micIcon.setColor(on ? 0xFFFFFFFF : Theme.CYAN);
        }
    }

    // ---------- talk ----------

    void onMicTap() {
        if (state == 1) {
            if (sr != null) sr.stopListening();
        } else if (state == 3) {
            if (tts != null) tts.stop();
            setState(0);
        } else if (state == 0) {
            listen();
        }
    }

    void killSr() {
        if (sr != null) {
            final SpeechRecognizer old = sr;
            sr = null;
            main.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        old.destroy();
                    } catch (Exception e) {
                        // ignore
                    }
                }
            });
        }
    }

    void listen() {
        hideKeyboard();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.RECORD_AUDIO")
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            addMsg(false, "Microphone permission is missing. Open Ultron > Screen share and start again.");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            addMsg(false, "Speech recognition isn't available. Install or enable the Google app, or just type.");
            return;
        }
        if (tts != null) tts.stop();
        killSr();
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
            }

            @Override
            public void onBeginningOfSpeech() {
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
            }

            @Override
            public void onError(int code) {
                if (state != 1) return;
                setState(0);
                killSr();
                input.setText("");
                addMsg(false, code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ? "I didn't catch that. Tap the mic and try again."
                    : "Speech error (" + code + "). Tap the mic and try again, or type.");
            }

            @Override
            public void onResults(Bundle results) {
                if (state != 1) return;
                ArrayList<String> list = results == null ? null
                    : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String text = (list == null || list.isEmpty()) ? "" : list.get(0).trim();
                killSr();
                setState(0);
                input.setText("");
                if (text.isEmpty()) addMsg(false, "I didn't catch that. Tap the mic and try again.");
                else submit(text, null);
            }

            @Override
            public void onPartialResults(Bundle partial) {
                ArrayList<String> list = partial == null ? null
                    : partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (state == 1 && list != null && !list.isEmpty()) {
                    input.setText(list.get(0));
                    input.setSelection(input.getText().length());
                    showCard("\uD83C\uDF99 " + list.get(0));
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        i.putExtra("android.speech.extra.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 1800L);
        setState(1);
        showCard("\uD83C\uDF99 Listening\u2026 tap the orb when you finish.");
        try {
            sr.startListening(i);
        } catch (Exception e) {
            setState(0);
            addMsg(false, "Couldn't start listening: " + e.getMessage());
        }
    }
}
