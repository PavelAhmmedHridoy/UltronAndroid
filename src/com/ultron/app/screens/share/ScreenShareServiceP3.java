package com.ultron.app;

import android.graphics.PixelFormat;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Screen share with Ultron. Captures the screen and floats an orb. Tap the orb for a chat panel: type, tap a
 * quick button, or use the mic. Ultron looks at the newest screenshot, replies in the panel and aloud.
 */

abstract class ScreenShareServiceP3 extends ScreenShareServiceP2 {
    abstract void closePanel();
    abstract void onMicTap();
    abstract void setPanelFocusable(boolean f);
    abstract void submit(String raw, String shown);

    // small answer card used when the chat panel is closed
    void buildCard() {
        card = new TextView(this);
        card.setTextSize(14.5f);
        card.setTextColor(Theme.TEXT);
        card.setLineSpacing(0, 1.15f);
        card.setMaxLines(14);
        card.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.setBackground(Theme.rect(this, 0xF20E1220, 16, Theme.BORDER, 1));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (state == 3 && tts != null) {
                    tts.stop();
                    setState(0);
                }
                if (state == 0) hideCard();
            }
        });
        cardLp = new WindowManager.LayoutParams(panelW, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        cardLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        cardLp.y = dp(28);
    }

    void showCard(String text) {
        if (card == null || wm == null || panelOpen) return;
        card.setText(text);
        try {
            if (!cardShown) {
                wm.addView(card, cardLp);
                cardShown = true;
            }
        } catch (Exception e) {
            // overlay not allowed
        }
    }

    void hideCard() {
        if (card != null && cardShown) {
            try {
                wm.removeView(card);
            } catch (Exception e) {
                // already gone
            }
            cardShown = false;
        }
    }

    void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Theme.rect(this, 0xF5090D1A, 24, Theme.BORDER, 1));

        // header
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(10), dp(6), dp(6));
        miniOrb = new OrbView(this);
        head.addView(miniOrb, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, "ULTRON", 13.5f, Theme.TEXT);
        name.setTypeface(Theme.medium());
        name.setLetterSpacing(0.2f);
        titleCol.addView(name);
        statusTxt = Ui.text(this, "\u25CF  Watching your screen", 11, Theme.GREEN);
        titleCol.addView(statusTxt);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMargins(dp(10), 0, 0, 0);
        head.addView(titleCol, tp);
        spkBtn = tbtn(muted ? "\uD83D\uDD07" : "\uD83D\uDD0A", Theme.TEXT2, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                muted = !muted;
                spkBtn.setText(muted ? "\uD83D\uDD07" : "\uD83D\uDD0A");
                if (muted && state == 3) {
                    if (tts != null) tts.stop();
                    setState(0);
                }
            }
        });
        head.addView(spkBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));
        head.addView(tbtn("\u25BE", Theme.TEXT2, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closePanel();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(40)));
        head.addView(tbtn("\u25A0", Theme.RED, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopSelf();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(40)));
        panel.addView(head, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(Ui.divider(this), new LinearLayout.LayoutParams(-1, 1));

        // messages
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        msgs = new LinearLayout(this);
        msgs.setOrientation(LinearLayout.VERTICAL);
        msgs.setPadding(dp(12), dp(4), dp(12), dp(10));
        scroll.addView(msgs, new FrameLayout.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, dp(210)));

        // quick buttons
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setPadding(dp(12), dp(2), dp(12), dp(8));
        for (final String[] c : CHIPS) {
            TextView chip = new TextView(this);
            chip.setText(c[0]);
            chip.setTextSize(12.5f);
            chip.setTextColor(Theme.TEXT2);
            chip.setBackgroundResource(R.drawable.chip);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    submit(c[1], c[0]);
                }
            });
            chipRow.addView(chip, Ui.lp(-2, -2, 0, 0, dp(8), 0));
        }
        hs.addView(chipRow);
        panel.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        // input row: text box, mic, send
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(2), dp(12), dp(12));
        input = new EditText(this);
        input.setHint("Message about your screen\u2026");
        input.setHintTextColor(Theme.MUTED);
        input.setTextColor(Theme.TEXT);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(Theme.rect(this, Theme.SURFACE2, 24, Theme.BORDER, 1));
        input.setPadding(dp(16), 0, dp(16), 0);
        input.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN
                    && (panelLp.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) {
                    setPanelFocusable(true);
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            input.requestFocus();
                            InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                            if (im != null) im.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                        }
                    }, 150);
                }
                return false;
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent ev) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit(input.getText().toString(), null);
                    return true;
                }
                return false;
            }
        });
        row.addView(input, new LinearLayout.LayoutParams(0, dp(46), 1f));

        FrameLayout mic = new FrameLayout(this);
        mic.setBackgroundResource(R.drawable.btn_mic);
        mic.setClickable(true);
        micBg = mic;
        micIcon = new IconView(this);
        micIcon.setType(IconView.MIC);
        micIcon.setColor(Theme.CYAN);
        mic.addView(micIcon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        mic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMicTap();
            }
        });
        row.addView(mic, Ui.lp(dp(46), dp(46), dp(8), 0, 0, 0));

        FrameLayout send = new FrameLayout(this);
        send.setBackgroundResource(R.drawable.btn_send);
        send.setClickable(true);
        IconView sendIcon = new IconView(this);
        sendIcon.setType(IconView.SEND);
        sendIcon.setColor(0xFFFFFFFF);
        send.addView(sendIcon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submit(input.getText().toString(), null);
            }
        });
        row.addView(send, Ui.lp(dp(46), dp(46), dp(8), 0, 0, 0));
        panel.addView(row, new LinearLayout.LayoutParams(-1, -2));

        panelLp = new WindowManager.LayoutParams(panelW, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        panelLp.y = dp(8);
        panelLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        wm.addView(panel, panelLp);
        panel.setVisibility(View.GONE);
    }
}
