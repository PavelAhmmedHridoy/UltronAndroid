package com.ultron.app;

import android.widget.LinearLayout;

public class LanguageSettingsActivity extends PageActivity {
    @Override
    protected String pageTitle() {
        return Lang.t(this, "Language");
    }

    @Override
    protected String pageSubtitle() {
        return Lang.t(this, "App and AI language");
    }

    @Override
    protected void build(LinearLayout c) {
        new LanguagePanel(this, c);
    }
}
