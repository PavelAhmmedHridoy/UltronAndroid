package com.ultron.app;

import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

public class DataSettingsActivity extends PageActivity {
    private TextView info;

    @Override
    protected String pageTitle() {
        return "Data";
    }

    @Override
    protected String pageSubtitle() {
        return "Chat history and saved model tests";
    }

    @Override
    protected void build(LinearLayout c) {
        c.addView(Ui.label(this, "Storage"), Ui.lp(-2, -2, dp(4), 0, 0, dp(8)));
        LinearLayout card = Ui.card(this);
        c.addView(card, Ui.lp(-1, -2));

        info = Ui.text(this, "", 13.5f, Theme.TEXT2);
        info.setLineSpacing(0, 1.25f);
        card.addView(info);

        Button clear = Ui.button(this, "Clear chat history", Ui.DANGER, 14.5f);
        card.addView(clear, Ui.lp(-1, dp(48), 0, dp(16), 0, 0));
        Button reset = Ui.button(this, "Reset saved model tests", Ui.GHOST, 14.5f);
        card.addView(reset, Ui.lp(-1, dp(48), 0, dp(10), 0, 0));

        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sheet.confirm(DataSettingsActivity.this, "Clear chat history?",
                    "All saved messages will be deleted.", "Clear", true, new Runnable() {
                        @Override
                        public void run() {
                            Store.setHistory(DataSettingsActivity.this, "[]");
                            refreshInfo();
                            Ui.toast(DataSettingsActivity.this, "Chat history cleared");
                        }
                    });
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.setModels(DataSettingsActivity.this, "[]");
                refreshInfo();
                Ui.toast(DataSettingsActivity.this, "Model tests reset");
            }
        });
        refreshInfo();
    }

    private void refreshInfo() {
        int msgs = 0;
        try {
            msgs = new JSONArray(Store.history(this)).length();
        } catch (JSONException e) {
            msgs = 0;
        }
        int models = ModelStore.load(this).size();
        info.setText("Chat history: " + msgs + (msgs == 1 ? " message" : " messages")
            + "\nSaved model tests: " + models);
    }
}
