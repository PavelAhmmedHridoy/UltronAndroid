package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class SuggestionRow {
    interface OnPick {
        void onPick(String text);
    }

    private final View root;

    private SuggestionRow(View root) {
        this.root = root;
    }

    static SuggestionRow attach(Activity a, int scrollId, final OnPick cb) {
        HorizontalScrollView sv = (HorizontalScrollView) a.findViewById(scrollId);
        LinearLayout row = (LinearLayout) sv.getChildAt(0);
        row.removeAllViews();
        for (final String s : Mood.suggestions()) {
            TextView chip = Ui.text(a, s, 13.5f, Theme.TEXT2);
            chip.setBackgroundResource(R.drawable.chip);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 16), Ui.dp(a, 10));
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cb.onPick(s);
                }
            });
            row.addView(chip, Ui.lp(-2, -2, 0, 0, Ui.dp(a, 8), 0));
        }
        return new SuggestionRow(sv);
    }

    void show(boolean on) {
        int v = on ? View.VISIBLE : View.INVISIBLE;
        if (root.getVisibility() == v) return;
        root.setVisibility(v);
        if (on) root.animate().alpha(1f).setDuration(200).start();
        else root.setAlpha(0f);
    }
}
