package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class DashboardActivity extends Activity {
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_dashboard);
        content = (LinearLayout) findViewById(R.id.content);
        TabBar.attach(this, TabBar.DASH);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        build();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        CalendarCard.onResult(this, code, res, new Runnable() {
            @Override
            public void run() {
                build();
            }
        });
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void build() {
        content.removeAllViews();

        JSONArray h;
        try {
            h = new JSONArray(Store.history(this));
        } catch (JSONException e) {
            h = new JSONArray();
        }
        int total = h.length(), users = 0, replies = 0, today = 0, words = 0;
        int[] week = new int[7];
        long today0 = dayStart(System.currentTimeMillis());
        for (int i = 0; i < h.length(); i++) {
            JSONObject m = h.optJSONObject(i);
            if (m == null) continue;
            boolean user = "user".equals(m.optString("role"));
            if (user) {
                users++;
            } else {
                replies++;
                String t = m.optString("text").trim();
                if (!t.isEmpty()) words += t.split("\\s+").length;
            }
            long t = m.optLong("t", 0);
            if (t > 0) {
                int diff = Math.round((today0 - dayStart(t)) / 86400000f);
                if (diff == 0) today++;
                if (diff >= 0 && diff < 7) week[6 - diff]++;
            }
        }
        int avg = replies == 0 ? 0 : Math.round(words / (float) replies);

        ProfileCard.attach(this, content, total, today, week, new Runnable() {
            @Override
            public void run() {
                build();
            }
        });

        CalendarCard.attach(this, content);
        EmailCard.attach(this, content, new Runnable() {
            @Override
            public void run() {
                build();
            }
        });
        PhoneWeatherCard.attach(this, content);
        PlanCard.attach(this, content, new Runnable() { @Override public void run() { build(); } });

        // hero
        LinearLayout hero = Ui.card(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(new OrbView(this), Ui.lp(dp(56), dp(56)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, "ULTRON", 18, Theme.TEXT);
        name.setTypeface(Theme.medium());
        name.setLetterSpacing(0.25f);
        col.addView(name);
        col.addView(Ui.text(this, Store.model(this), 12.5f, Theme.MUTED), Ui.lp(-2, -2, 0, dp(2), 0, 0));
        TextView pill = new TextView(this);
        if (Store.key(this).isEmpty()) Ui.stylePill(pill, "●  Not connected", Theme.RED, Theme.RED_BG);
        else if (Store.verified(this)) Ui.stylePill(pill, "●  Online", Theme.GREEN, Theme.GREEN_BG);
        else Ui.stylePill(pill, "●  Key not tested", Theme.AMBER, Theme.AMBER_BG);
        col.addView(pill, Ui.lp(-2, -2, 0, dp(8), 0, 0));
        hero.addView(col, Ui.lp(-2, -2, dp(16), 0, 0, 0));
        content.addView(hero, Ui.lp(-1, -2));

        TasksCard.attach(this, content);
        ScreenShareActivity.attach(this, content);

        // stat tiles
        LinearLayout row1 = new LinearLayout(this);
        row1.addView(tile("Messages", String.valueOf(total), Theme.CYAN), Ui.lpw(-2, 0));
        row1.addView(tile("Today", String.valueOf(today), Theme.VIOLET), Ui.lpw(-2, dp(12)));
        content.addView(row1, Ui.lp(-1, -2, 0, dp(12), 0, 0));
        LinearLayout row2 = new LinearLayout(this);
        row2.addView(tile("Your prompts", String.valueOf(users), Theme.BLUE), Ui.lpw(-2, 0));
        row2.addView(tile("Avg reply (words)", String.valueOf(avg), Theme.GREEN), Ui.lpw(-2, dp(12)));
        content.addView(row2, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        // activity chart
        content.addView(Ui.label(this, "Activity · last 7 days"), Ui.lp(-2, -2, dp(4), dp(22), 0, dp(8)));
        LinearLayout chart = Ui.card(this);
        String[] labels = new String[7];
        SimpleDateFormat f = new SimpleDateFormat("EEE", Locale.getDefault());
        for (int i = 0; i < 7; i++) {
            String s = f.format(new Date(today0 - (6 - i) * 86400000L + 43200000L));
            labels[i] = s.length() > 3 ? s.substring(0, 3) : s;
        }
        BarsView bars = new BarsView(this, week, labels);
        chart.addView(bars, Ui.lp(-1, dp(150)));
        content.addView(chart, Ui.lp(-1, -2));

        // voice
        content.addView(Ui.label(this, "Voice"), Ui.lp(-2, -2, dp(4), dp(22), 0, dp(8)));
        LinearLayout vc = Ui.card(this);
        vc.addView(infoRow("Spoken replies in Chat", Store.voiceReply(this) ? "On" : "Off"));
        vc.addView(Ui.divider(this), Ui.lp(-1, dp(1), 0, dp(12), 0, dp(12)));
        vc.addView(infoRow("Hands-free conversation", Store.handsFree(this) ? "On" : "Off"));
        vc.addView(Ui.divider(this), Ui.lp(-1, dp(1), 0, dp(12), 0, dp(12)));
        vc.addView(infoRow("Voice depth · speed", String.format(Locale.US, "%.1f · %.1f",
            Store.pitch(this), Store.rate(this))));
        Button vs = Ui.button(this, "Voice settings", Ui.GHOST, 14.5f);
        vc.addView(vs, Ui.lp(-1, dp(46), 0, dp(16), 0, 0));
        vs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabBar.go(DashboardActivity.this, TabBar.DASH, TabBar.SETTINGS);
            }
        });
        content.addView(vc, Ui.lp(-1, -2));

        // quick actions
        Button talk = Ui.button(this, "Start a voice session", Ui.PRIMARY, 15f);
        content.addView(talk, Ui.lp(-1, dp(52), 0, dp(22), 0, 0));
        talk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabBar.go(DashboardActivity.this, TabBar.DASH, TabBar.HOME);
            }
        });
        Button chat = Ui.button(this, "Open chat", Ui.GHOST, 15f);
        content.addView(chat, Ui.lp(-1, dp(48), 0, dp(10), 0, dp(10)));
        chat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabBar.go(DashboardActivity.this, TabBar.DASH, TabBar.CHAT);
            }
        });
    }

    private LinearLayout tile(String label, String value, int accent) {
        LinearLayout t = Ui.card(this);
        t.setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView v = Ui.text(this, value, 30, accent);
        v.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        t.addView(v);
        t.addView(Ui.text(this, label, 12, Theme.MUTED), Ui.lp(-2, -2, 0, dp(2), 0, 0));
        return t;
    }

    private LinearLayout infoRow(String label, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.text(this, label, 14.5f, Theme.TEXT2), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.title(this, value, 13.5f, Theme.CYAN);
        r.addView(v);
        return r;
    }

    /** Simple 7-bar activity chart. */
    private static class BarsView extends View {
        private final int[] values;
        private final String[] labels;
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float density;

        BarsView(Context c, int[] values, String[] labels) {
            super(c);
            this.values = values;
            this.labels = labels;
            density = c.getResources().getDisplayMetrics().density;
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTextSize(11 * density);
            base.setColor(0xFF1E2339);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            bar.setShader(new LinearGradient(0, 0, 0, h, Theme.CYAN, Theme.VIOLET, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            int max = 1;
            for (int v : values) max = Math.max(max, v);
            float labelH = 18 * density, topPad = 16 * density;
            float chartH = h - labelH - topPad;
            float slot = w / 7f;
            float bw = slot * 0.46f;
            for (int i = 0; i < 7; i++) {
                float cx = slot * i + slot / 2f;
                float bh = Math.max(4 * density, chartH * values[i] / max);
                r.set(cx - bw / 2f, topPad + chartH - bh, cx + bw / 2f, topPad + chartH);
                if (values[i] == 0) {
                    canvas.drawRoundRect(r, 6 * density, 6 * density, base);
                } else {
                    canvas.drawRoundRect(r, 6 * density, 6 * density, bar);
                    txt.setColor(Theme.TEXT2);
                    canvas.drawText(String.valueOf(values[i]), cx, r.top - 5 * density, txt);
                }
                txt.setColor(Theme.MUTED);
                canvas.drawText(labels[i], cx, h - 3 * density, txt);
            }
        }
    }
}
