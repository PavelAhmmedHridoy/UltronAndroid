package com.ultron.app;

import android.app.Activity;
import android.widget.LinearLayout;

/** The "Auto-switch model" toggle in Settings > API & Connection. */
final class ModelSwitchCard {
    private ModelSwitchCard() {
    }

    static void add(final Activity a, LinearLayout body) {
        LinearLayout card = Ui.card(a);
        body.addView(card, Ui.lp(-1, -2, 0, Ui.dp(a, 14), 0, 0));
        card.addView(Ui.toggleRow(a, "Auto-switch model",
            "When a model hits its limit, Ultron tries your other tested models, then the next AI provider and its tested models, and keeps going.",
            ModelSwitch.enabled(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    ModelSwitch.setEnabled(a, on);
                }
            }));
    }
}
