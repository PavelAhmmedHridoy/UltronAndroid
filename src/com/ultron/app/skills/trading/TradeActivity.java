package com.ultron.app;

import android.widget.LinearLayout;

/** Trading dashboard: account, analyse, pending approvals, history. Ultron proposes, you approve. */
public class TradeActivity extends PageActivity {
    private LinearLayout host;
    String lastResult = "";

    @Override
    protected String pageTitle() {
        return "Trading";
    }

    @Override
    protected String pageSubtitle() {
        return "Ultron analyses. You approve.";
    }

    @Override
    protected void build(LinearLayout c) {
        host = c;
        draw();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (host != null) draw();
    }

    void draw() {
        host.removeAllViews();
        TradeCards.status(this, host);
        MarketLink.add(this, host);
        TradeCards.analyze(this, host);
        TradeCards.pending(this, host);
        TradeCards.history(this, host);
    }
}
