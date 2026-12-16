package com.ultron.app;

import android.widget.LinearLayout;

public class BehaviorSettingsActivity extends PageActivity {
    @Override
    protected String pageTitle() {
        return "Behavior";
    }

    @Override
    protected String pageSubtitle() {
        return "Personality, creativity and feedback";
    }

    @Override
    protected void build(LinearLayout c) {
        new BehaviorPanel(this, c);
    }
}
