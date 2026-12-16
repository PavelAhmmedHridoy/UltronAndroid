package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Dashboard card: capital plan, BTC progress to the long-term target, and the current decision per coin. */
final class PlanCard {
    private PlanCard() {
    }

    static int color(String cls) {
        if (PlanEngine.ENTRY.equals(cls)) return Theme.GREEN;
        if (PlanEngine.EXIT.equals(cls)) return Theme.RED;
        if (PlanEngine.WATCH.equals(cls)) return Theme.AMBER;
        return Theme.MUTED;
    }

    static int bg(String cls) {
        if (PlanEngine.ENTRY.equals(cls)) return Theme.GREEN_BG;
        if (PlanEngine.EXIT.equals(cls)) return Theme.RED_BG;
        if (PlanEngine.WATCH.equals(cls)) return Theme.AMBER_BG;
        return Theme.GRAY_BG;
    }

    static final class Bar extends View {
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG), front = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float frac;

        Bar(Context c, float frac, int color) {
            super(c);
            this.frac = Math.max(0f, Math.min(1f, frac));
            back.setColor(Theme.BORDER_SOFT);
            front.setColor(color);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), r = h / 2;
            cv.drawRoundRect(new RectF(0, 0, w, h), r, r, back);
            if (frac > 0) cv.drawRoundRect(new RectF(0, 0, Math.max(h, w * frac), h), r, r, front);
        }
    }

    static void attach(final Activity a, LinearLayout parent, final Runnable changed) {
        if (PlanWatch.due(a, 15 * 60 * 1000L)) PlanWatch.refreshAsync(a, false, changed);

        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 12)));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(a, PlanActivity.class));
                a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
            }
        });

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(a, "TRADING PLAN  \u00B7  CAPITAL FIRST", 11, Theme.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pill = new TextView(a);
        Ui.stylePill(pill, "Open", Theme.CYAN, Theme.ACCENT_BG);
        head.addView(pill, Ui.lp(-2, -2));
        card.addView(head, Ui.lp(-1, -2));

        double cap = PlanConfig.capital(a);
        double dep = PlanLedger.deployed(a);
        card.addView(Ui.title(a, PlanEngine.bdt(cap), 22, Theme.TEXT), Ui.lp(-2, -2, 0, Ui.dp(a, 10), 0, 0));
        card.addView(Ui.text(a, "Crypto " + PlanEngine.bdt(PlanConfig.assetAmount(a, true)) + "  \u00B7  Stocks "
            + PlanEngine.bdt(PlanConfig.assetAmount(a, false)) + "  \u00B7  In use " + String.format(Locale.US, "%.0f", cap == 0 ? 0 : dep / cap * 100) + "%",
            12.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 2), 0, 0));

        card.addView(Ui.text(a, PlanHome.summary(a), 12.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));
        double target = PlanConfig.btcTarget(a);
        double btc = PlanWatch.price(a, "BTCUSDT");
        if (btc > 0) {
            card.addView(Ui.text(a, "BTC " + PlanEngine.usd(btc) + " \u2192 " + PlanEngine.usd(target) + "  ("
                + String.format(Locale.US, "%.1f", btc / target * 100) + "%)", 13, Theme.TEXT), Ui.lp(-1, -2, 0, Ui.dp(a, 14), 0, 0));
            card.addView(new Bar(a, (float) (btc / target), btc >= target ? Theme.AMBER : Theme.CYAN), Ui.lp(-1, Ui.dp(a, 8), 0, Ui.dp(a, 6), 0, 0));
            if (btc >= target) card.addView(Ui.text(a, "Target reached. Waiting for YOUR approval. Ultron will not sell.", 12.5f, Theme.AMBER), Ui.lp(-1, -2, 0, Ui.dp(a, 6), 0, 0));
        }

        boolean any = false;
        for (String s : PlanConfig.coins(a)) {
            JSONObject o = PlanWatch.cached(a, s);
            if (o == null) continue;
            JSONArray v = o.optJSONArray("v");
            if (v == null || v.length() < 3) continue;
            any = true;
            String line = (PlanHome.held(a, s) ? "BOUGHT  " : "") + s.replace("USDT", "") + "   Short " + PlanHome.word(v.optJSONObject(0).optString("cls")) + "  |  Mid " + PlanHome.word(v.optJSONObject(1).optString("cls")) + "  |  Long " + PlanHome.word(v.optJSONObject(2).optString("cls"));
            card.addView(Ui.text(a, line, 11.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, any ? 8 : 12), 0, 0));
        }
        String foot = any ? "Analysed " + PlanWatch.ago(PlanWatch.lastRun(a)) : "Analysing the market...";
        String err = PlanWatch.lastError(a);
        card.addView(Ui.text(a, foot + (err.isEmpty() ? "" : "  \u00B7  " + err), 11.5f, err.isEmpty() ? Theme.MUTED : Theme.AMBER), Ui.lp(-1, -2, 0, Ui.dp(a, 12), 0, 0));
    }
}
