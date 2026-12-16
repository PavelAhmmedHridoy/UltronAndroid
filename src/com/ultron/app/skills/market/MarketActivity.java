package com.ultron.app;

import android.widget.LinearLayout;

/** Market watch screen: switches, outlook per stock, auto-trade rules, auto log. */
public class MarketActivity extends PageActivity {
    private LinearLayout host;

    @Override
    protected String pageTitle() {
        return "Market watch";
    }

    @Override
    protected String pageSubtitle() {
        return "Trends, alerts and guarded auto-trade";
    }

    @Override
    protected void build(LinearLayout c) {
        host = c;
        draw();
    }

    @Override
    protected void onResume() {
        super.onResume();
        MarketService.ensure(this);
        if (host != null) draw();
    }

    void draw() {
        host.removeAllViews();
        MarketControls.switches(this, host);
        MarketView.outlook(this, host);
        MarketControls.rules(this, host);
        MarketView.log(this, host);
    }
}
