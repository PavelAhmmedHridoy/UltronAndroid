package com.ultron.app;

import android.widget.LinearLayout;

public class ApiSettingsActivity extends PageActivity {
    private ApiKeysPanel panel;

    @Override
    protected String pageTitle() {
        return "API & Connection";
    }

    @Override
    protected String pageSubtitle() {
        return "Add, test and select API keys for each provider";
    }

    @Override
    protected void build(LinearLayout c) {
        panel = new ApiKeysPanel(this, c, new Runnable() {
            @Override
            public void run() {
            }
        });
        ModelSwitchCard.add(this, c);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        if (panel != null) panel.refresh();
    }
}
