package com.ultron.app;

import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class ModelsSettingsActivity extends PageActivity {
    private ModelsPanel panel;
    private ProviderModels providers;
    private LinearLayout panelBox;
    private LinearLayout warn;
    private TextView warnText;
    private String shown = "";

    @Override
    protected String pageTitle() {
        return "Models";
    }

    @Override
    protected String pageSubtitle() {
        return "Switch provider with < >, then test and choose a model";
    }

    @Override
    protected void build(LinearLayout c) {
        providers = new ProviderModels(this, c, new Runnable() {
            @Override
            public void run() {
                rebuildPanel();
            }
        });

        warn = Ui.card(this);
        warn.addView(Ui.title(this, "Connect your key first", 16, Theme.TEXT));
        warnText = Ui.text(this, "", 12.5f, Theme.MUTED);
        warn.addView(warnText, Ui.lp(-1, -2, 0, dp(4), 0, 0));
        Button go = Ui.button(this, "Open API & Connection", Ui.PRIMARY, 14.5f);
        warn.addView(go, Ui.lp(-1, dp(46), 0, dp(14), 0, 0));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPage(ApiSettingsActivity.class);
            }
        });
        c.addView(warn, Ui.lp(-1, -2, 0, dp(14), 0, 0));

        panelBox = new LinearLayout(this);
        panelBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(panelBox, Ui.lp(-1, -2));
        rebuildPanel();
    }

    /** Builds the models panel for the active provider (same panel and look for every provider). */
    private void rebuildPanel() {
        panelBox.removeAllViews();
        panel = new ModelsPanel(this, panelBox, new Runnable() {
            @Override
            public void run() {
            }
        });
        shown = Providers.activeId(this);
        updateWarn();
    }

    private void updateWarn() {
        String id = Providers.activeId(this);
        warnText.setText("Models are listed from your " + Providers.label(id)
            + " account, so Ultron needs an API key.");
        warn.setVisibility(Providers.configured(this, id) ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        if (panelBox == null) return;
        if (!Providers.activeId(this).equals(shown)) rebuildPanel();
        else if (panel != null) panel.reload();
        updateWarn();
        if (providers != null) providers.refresh();
    }
}
