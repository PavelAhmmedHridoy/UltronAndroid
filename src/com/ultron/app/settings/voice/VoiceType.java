package com.ultron.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** "Voice type" part of the Voice settings card: Ultron / Male / Female / Child, and a list of installed voices. */
final class VoiceType {
    private VoiceType() {
    }

    static void add(final Activity a, LinearLayout card, final Voice voice) {
        card.addView(Ui.title(a, "Voice type", 15, Theme.TEXT2));
        final LinearLayout row = new LinearLayout(a);
        card.addView(row, Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));
        final TextView info = Ui.text(a, "", 12, Theme.MUTED);
        card.addView(info, Ui.lp(-1, -2, Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4), 0));
        fill(a, row, info, voice);
        Button pick = Ui.button(a, "Choose the voice for this type", Ui.GHOST, 14f);
        card.addView(pick, Ui.lp(-1, Ui.dp(a, 44), 0, Ui.dp(a, 10), 0, 0));
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                choose(a, voice, row, info);
            }
        });
        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));
    }

    private static void fill(final Activity a, final LinearLayout row, final TextView info, final Voice voice) {
        row.removeAllViews();
        int cur = VoiceStyle.preset(a);
        for (int i = 0; i < VoiceStyle.LABELS.length; i++) {
            final int k = i;
            Button b = Ui.button(a, VoiceStyle.LABELS[i], cur == i ? Ui.PRIMARY : Ui.GHOST, 13f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f);
            lp.setMargins(i == 0 ? 0 : Ui.dp(a, 6), 0, 0, 0);
            row.addView(b, lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    VoiceStyle.setPreset(a, k);
                    fill(a, row, info, voice);
                    voice.speak("This is the " + VoiceStyle.LABELS[k] + " voice.");
                }
            });
        }
        String n = VoiceStyle.voiceName(a);
        String t = n.isEmpty() ? "Voice: automatic." : "Voice: " + n;
        boolean ready = voice.tts != null && "ready".equals(voice.ttsStatus());
        if (cur != 0 && n.isEmpty() && ready && VoiceStyle.pick(a, voice.tts) == null) {
            t += " No separate " + VoiceStyle.LABELS[cur].toLowerCase() + " voice was found, so the pitch is shifted instead."
                + " Tap the button below and try the voices one by one, or install more in Android Settings >"
                + " Text-to-speech > Google > Install voice data.";
        } else if (cur == 3) {
            t += " Phones rarely have real child voices, so Child is a higher, lighter voice.";
        }
        info.setText(t);
    }

    private static void choose(final Activity a, final Voice voice, final LinearLayout row, final TextView info) {
        if (voice.tts == null || !"ready".equals(voice.ttsStatus())) {
            Ui.toast(a, "The voice engine is not ready yet");
            return;
        }
        final List<android.speech.tts.Voice> l = VoiceStyle.installed(voice.tts);
        if (l.isEmpty()) {
            Ui.toast(a, "No extra voices found. Add some in Android Settings > Text-to-speech");
            return;
        }
        String[] items = new String[l.size() + 1];
        items[0] = "Automatic";
        int checked = 0;
        for (int i = 0; i < l.size(); i++) {
            items[i + 1] = VoiceStyle.label(l.get(i));
            if (l.get(i).getName().equals(VoiceStyle.voiceName(a))) checked = i + 1;
        }
        new AlertDialog.Builder(a).setTitle("Voice for " + VoiceStyle.LABELS[VoiceStyle.preset(a)] + " (tap to hear)")
            .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    VoiceStyle.setVoiceName(a, which == 0 ? "" : l.get(which - 1).getName());
                    voice.speak("Hello. This is how I sound now.");
                }
            }).setPositiveButton("Done", null).setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface d) {
                    fill(a, row, info, voice);
                }
            }).show();
    }
}
