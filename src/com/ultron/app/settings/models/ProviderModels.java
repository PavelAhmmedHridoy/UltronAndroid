package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Models page: the "<  >" bar that moves the active provider back and forth. Providers without a configuration
 * are skipped with a message. The models list below it is the same panel for every provider.
 */
final class ProviderModels {
    private final Activity a;
    private final Runnable onSwitch;
    private final TextView nameTv;
    private final TextView subTv;
    private final TextView pill;

    ProviderModels(Activity act, LinearLayout parent, Runnable change) {
        a = act;
        onSwitch = change;

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Theme.card(bar.getContext()));
        bar.setPadding(dp(10), dp(10), dp(10), dp(10));
        bar.addView(arrow(false), Ui.lp(dp(44), dp(44)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        nameTv = Ui.title(a, "", 17, Theme.TEXT);
        nameTv.setGravity(Gravity.CENTER);
        subTv = Ui.text(a, "", 12, Theme.MUTED);
        subTv.setGravity(Gravity.CENTER);
        pill = new TextView(a);
        col.addView(nameTv, Ui.lp(-2, -2));
        col.addView(subTv, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        col.addView(pill, Ui.lp(-2, -2, 0, dp(8), 0, 0));
        bar.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(arrow(true), Ui.lp(dp(44), dp(44)));
        parent.addView(bar, Ui.lp(-1, -2));
        refresh();
    }

    private int dp(float v) {
        return Ui.dp(a, v);
    }

    private View arrow(boolean right) {
        IconView v = new IconView(a);
        v.setType(IconView.CHEVRON);
        v.setColor(Theme.TEXT2);
        v.setBackgroundResource(R.drawable.icon_btn);
        v.setPadding(dp(11), dp(11), dp(11), dp(11));
        v.setRotation(right ? -90f : 90f);
        final int dir = right ? 1 : -1;
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                switchBy(dir);
            }
        });
        return v;
    }

    private void switchBy(int dir) {
        ArrayList<String> skipped = new ArrayList<String>();
        String to = Providers.step(a, dir, skipped);
        if (to == null) {
            Ui.toast(a, "No other provider is set up. Add an API key in API & Connection.");
            return;
        }
        Providers.activate(a, to);
        if (skipped.isEmpty()) {
            Ui.toast(a, "Now using " + Providers.label(to));
        } else {
            StringBuilder sb = new StringBuilder();
            for (String s : skipped) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(s);
            }
            Ui.toast(a, "Skipped " + sb + " (not set up). Now " + Providers.label(to));
        }
        refresh();
        onSwitch.run();
    }

    /** Re-reads the active provider (call from onResume). */
    void refresh() {
        String id = Providers.activeId(a);
        String model = Providers.model(a, id);
        nameTv.setText(Providers.label(id));
        subTv.setText(model.isEmpty() ? "No model chosen" : "Active model  \u00B7  " + model);
        if (!Providers.configured(a, id)) {
            Ui.stylePill(pill, "\u25CF  Needs an API key", Theme.RED, Theme.RED_BG);
        } else if (model.isEmpty()) {
            Ui.stylePill(pill, "\u25CF  Choose a model", Theme.AMBER, Theme.AMBER_BG);
        } else {
            Ui.stylePill(pill, "\u25CF  Ready", Theme.GREEN, Theme.GREEN_BG);
        }
    }
}
