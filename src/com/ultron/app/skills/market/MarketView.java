package com.ultron.app;

import org.json.JSONObject;

import android.widget.Button;
import android.widget.LinearLayout;
import android.view.View;

import java.util.Iterator;
import java.util.List;

/** Read-only cards of the Market screen: outlook per stock and the auto log. */
final class MarketView {
    private MarketView() {
    }

    static void outlook(final MarketActivity a, LinearLayout p) {
        p.addView(Ui.label(a, "Outlook"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 18), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        JSONObject book = MarketBook.all(a);
        Iterator<String> it = book.keys();
        boolean any = false;
        while (it.hasNext()) {
            String k = it.next();
            JSONObject e = book.optJSONObject(k);
            if (e == null) continue;
            any = true;
            String d = e.optString("dir");
            int col = "UP".equals(d) ? Theme.GREEN : ("DOWN".equals(d) ? Theme.RED : Theme.MUTED);
            card.addView(Ui.title(a, MarketReport.head(k, e), 15, col));
            card.addView(Ui.text(a, MarketReport.detail(e), 12.5f, Theme.MUTED),
                Ui.lp(-1, -2, 0, Ui.dp(a, 2), 0, Ui.dp(a, 12)));
        }
        if (!any) card.addView(Ui.text(a, "No data yet. Tap Refresh now.", 13, Theme.MUTED));
        card.addView(Ui.text(a, "Outlook = trend rules plus a volatility range. It is not a prediction you can rely on, "
            + "and past accuracy does not guarantee future accuracy.", 11.5f, Theme.MUTED));
        Button go = Ui.button(a, "Refresh now", Ui.PRIMARY, 14.5f);
        card.addView(go, Ui.lp(-1, Ui.dp(a, 46), 0, Ui.dp(a, 12), 0, 0));
        p.addView(card, Ui.lp(-1, -2));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.toast(a, "Reading the market...");
                TradeCards.async(a, new TradeCards.Job() {
                    @Override
                    public String run() {
                        return MarketCycle.run(a, false);
                    }
                }, new TradeCards.Out() {
                    @Override
                    public void show(String s) {
                        a.draw();
                    }
                });
            }
        });
    }

    static void log(MarketActivity a, LinearLayout p) {
        AutoBook.rollDay(a);
        p.addView(Ui.label(a, "Auto-trade today"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 18), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        card.addView(Ui.title(a, "Result $" + TradeOrder.fmt(AutoBook.pl(a)) + " \u00B7 open positions "
            + AutoBook.positions(a).length() + (AutoBook.halted(a) ? " \u00B7 paused" : ""), 14, Theme.TEXT2));
        List<String> l = AutoBook.logLines(a);
        for (int i = 0; i < l.size() && i < 10; i++) {
            card.addView(Ui.text(a, l.get(i), 12, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        }
        if (l.isEmpty()) card.addView(Ui.text(a, "Nothing yet.", 12, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        p.addView(card, Ui.lp(-1, -2));
    }
}
