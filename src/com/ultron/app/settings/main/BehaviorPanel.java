package com.ultron.app;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

final class BehaviorPanel {

    BehaviorPanel(final Activity a, LinearLayout parent) {
        final int p4 = Ui.dp(a, 4);
        parent.addView(Ui.label(a, "Behavior"), Ui.lp(-2, -2, p4, Ui.dp(a, 22), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2));

        // personality
        card.addView(Ui.title(a, "Personality", 17, Theme.TEXT));
        card.addView(Ui.text(a, "Leave empty to use the default Ultron mentality, or write your own.", 12.5f, Theme.MUTED),
            Ui.lp(-2, -2, 0, Ui.dp(a, 4), 0, 0));

        final EditText et = Ui.field(a, "Empty = default Ultron personality", false);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setMinLines(3);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        et.setText(Store.system(a));
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void onTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                Store.setSystem(a, e.toString());
            }
        });

        final String[][] presets = {
            {"Ultron", ""},
            {"Concise", "Answer briefly and directly. No filler."},
            {"Friendly", "Be warm, friendly and encouraging. Use simple language."},
            {"Expert coder", "You are a senior software engineer. Give correct, clean code with short explanations."},
            {"Creative", "Be imaginative and vivid. Offer original ideas and unusual angles."}
        };
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout pr = new LinearLayout(a);
        for (final String[] pset : presets) {
            TextView chip = Ui.text(a, pset[0], 13, Theme.TEXT2);
            chip.setTypeface(Theme.medium());
            chip.setBackgroundResource(R.drawable.chip);
            chip.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    et.setText(pset[1]);
                }
            });
            pr.addView(chip, Ui.lp(-2, -2, 0, 0, Ui.dp(a, 8), 0));
        }
        hs.addView(pr);
        card.addView(hs, Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
        card.addView(et, Ui.lp(-1, -2, 0, Ui.dp(a, 10), 0, 0));

        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));

        // creativity
        LinearLayout cr = new LinearLayout(a);
        cr.setGravity(Gravity.CENTER_VERTICAL);
        cr.addView(Ui.title(a, "Creativity", 15, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = Ui.title(a, "", 13, Theme.CYAN);
        cr.addView(val);
        card.addView(cr);
        final SliderView slider = new SliderView(a);
        slider.setValue(Store.temp(a));
        val.setText(describe(Store.temp(a)));
        slider.setOnValue(new SliderView.OnValue() {
            @Override
            public void onValue(float v, boolean fromUser) {
                val.setText(describe(v));
                Store.setTemp(a, v);
                if (fromUser) Ui.haptic(slider, Store.haptics(a));
            }
        });
        card.addView(slider, Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        LinearLayout ends = new LinearLayout(a);
        ends.addView(Ui.text(a, "Precise", 11.5f, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        ends.addView(Ui.text(a, "Creative", 11.5f, Theme.MUTED));
        card.addView(ends, Ui.lp(-1, -2, Ui.dp(a, 6), 0, Ui.dp(a, 6), 0));

        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 18), 0, Ui.dp(a, 18)));

        // toggles
        card.addView(Ui.toggleRow(a, "Typewriter effect", "Reveal replies as they arrive",
            Store.typewriter(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    Store.setTypewriter(a, on);
                }
            }));
        card.addView(Ui.divider(a), Ui.lp(-1, Ui.dp(a, 1), 0, Ui.dp(a, 16), 0, Ui.dp(a, 16)));
        card.addView(Ui.toggleRow(a, "Haptic feedback", "Subtle vibration on send and copy",
            Store.haptics(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    Store.setHaptics(a, on);
                }
            }));
    }

    private static String describe(float v) {
        String mood = v < 0.5f ? "Precise" : (v < 1.2f ? "Balanced" : "Creative");
        return String.format(Locale.US, "%.1f · %s", v, mood);
    }
}
