package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/** The button on the Trading screen that opens Market watch. */
final class MarketLink {
    private MarketLink() {
    }

    static void add(final Activity a, LinearLayout p) {
        Button b = Ui.button(a, "Market watch, outlook and auto-trade", Ui.GHOST, 14.5f);
        p.addView(b, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 12), 0, 0));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(a, MarketActivity.class));
            }
        });
    }
}
