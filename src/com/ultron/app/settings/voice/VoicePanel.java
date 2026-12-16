package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Settings card for Ultron's voice: spoken replies, hands-free mode, depth and speed. */
final class VoicePanel {

    VoicePanel(final Activity a, LinearLayout parent, final Voice voice) {
        parent.addView(Ui.label(a, "Voice"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 22), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2));

        card.addView(Ui.toggleRow(a, "Speak replies aloud", "Ultron answers in voice in Chat too",
            Store.voiceReply(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    Store.setVoiceReply(a, on);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 16), 0, Ui.dp(a, 16)));
        card.addView(Ui.toggleRow(a, "Hands-free conversation", "Keep listening after each spoken reply",
            Store.handsFree(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    Store.setHandsFree(a, on);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));

        card.addView(Ui.toggleRow(a, "Wake word: Hey Ultron", "Keeps listening; Ultron answers only when it hears its name",
            WakeWord.enabled(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    WakeWord.set(a, on);
                    if (!on) {
                        VoiceHub.stop(a);
                    } else if (voice.hasPermission()) {
                        VoiceHub.start(a);
                        WakeWord.allowBackground(a);
                    } else {
                        voice.requestPermission();
                    }
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));

        VoiceType.add(a, card, voice);
        // depth (pitch)
        LinearLayout pr = new LinearLayout(a);
        pr.setGravity(Gravity.CENTER_VERTICAL);
        pr.addView(Ui.title(a, "Voice depth", 15, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView pv = Ui.title(a, "", 13, Theme.CYAN);
        pr.addView(pv);
        card.addView(pr);
        final SliderView ps = new SliderView(a);
        ps.setValue(Store.pitch(a));
        pv.setText(pitchText(Store.pitch(a)));
        ps.setOnValue(new SliderView.OnValue() {
            @Override
            public void onValue(float v, boolean fromUser) {
                pv.setText(pitchText(v));
                Store.setPitch(a, v);
            }
        });
        card.addView(ps, Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        LinearLayout pe = new LinearLayout(a);
        pe.addView(Ui.text(a, "Deeper", 11.5f, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        pe.addView(Ui.text(a, "Higher", 11.5f, Theme.MUTED));
        card.addView(pe, Ui.lp(-1, -2, Ui.dp(a, 6), 0, Ui.dp(a, 6), 0));

        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));

        // speed
        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.addView(Ui.title(a, "Speaking speed", 15, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView sv = Ui.title(a, "", 13, Theme.CYAN);
        sr.addView(sv);
        card.addView(sr);
        final SliderView ss = new SliderView(a);
        ss.setValue(Store.rate(a));
        sv.setText(rateText(Store.rate(a)));
        ss.setOnValue(new SliderView.OnValue() {
            @Override
            public void onValue(float v, boolean fromUser) {
                sv.setText(rateText(v));
                Store.setRate(a, v);
            }
        });
        card.addView(ss, Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        LinearLayout se = new LinearLayout(a);
        se.addView(Ui.text(a, "Slower", 11.5f, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        se.addView(Ui.text(a, "Faster", 11.5f, Theme.MUTED));
        card.addView(se, Ui.lp(-1, -2, Ui.dp(a, 6), 0, Ui.dp(a, 6), 0));

        Button test = Ui.button(a, "Test voice", Ui.GHOST, 14.5f);
        card.addView(test, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 20), 0, 0));
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                voice.speak("Greetings. I am Ultron. Speak, and I will answer.");
            }
        });
    }

    private static String pitchText(float v) {
        String s = v < 0.6f ? "Abyssal" : (v < 0.9f ? "Deep" : (v < 1.2f ? "Normal" : "High"));
        return String.format(Locale.US, "%.1f · %s", v, s);
    }

    private static String rateText(float v) {
        String s = v < 0.7f ? "Slow" : (v < 1.0f ? "Measured" : (v < 1.4f ? "Normal" : "Fast"));
        return String.format(Locale.US, "%.1f · %s", v, s);
    }
}
