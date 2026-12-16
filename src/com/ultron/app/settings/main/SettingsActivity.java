package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

public class SettingsActivity extends Activity {
    private TextView heroPill;
    private final TextView[] subs = new TextView[12];
    private String builtLang = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        builtLang = Lang.resolvedUi(this);

        LinearLayout content = (LinearLayout) findViewById(R.id.content);
        buildHero(content);

        content.addView(Ui.label(this, Lang.t(this, "Control center")), Ui.lp(-2, -2, dp(4), dp(22), 0, dp(10)));
        addRow(content, 0, IconView.KEY, Theme.CYAN, "API & Connection", ApiSettingsActivity.class);
        addRow(content, 1, IconView.CHIP, 0xFFA78BFA, "Models", ModelsSettingsActivity.class);
        addRow(content, 2, IconView.SPARK, Theme.AMBER, "Behavior", BehaviorSettingsActivity.class);
        addRow(content, 3, IconView.SPEAKER, Theme.GREEN, "Voice", VoiceSettingsActivity.class);
        addRow(content, 4, IconView.TRASH, Theme.RED, "Data", DataSettingsActivity.class);
        addRow(content, 5, IconView.SETTINGS, Theme.BLUE, "Manage Apps", ManageAppsActivity.class); // MANAGE APPS
        addRow(content, 10, IconView.SPARK, Theme.VIOLET, "Theme", ThemeActivity.class);
        addRow(content, 6, IconView.SPARK, Theme.CYAN, "Assistant", AssistantActivity.class);
        addRow(content, 7, IconView.CHAT, Theme.VIOLET, "Language", LanguageSettingsActivity.class);
        addRow(content, 8, IconView.SPARK, Theme.GREEN, "Trading", TradeActivity.class);
        addRow(content, 11, IconView.CHAT, Theme.BLUE, "Email", EmailSettingsActivity.class);

        TextView foot = Ui.text(this, Lang.t(this, "Ultron 2.1  \u00B7  Powered by Google Gemini"), 12, 0xFF4A5275);
        foot.setGravity(Gravity.CENTER);
        content.addView(foot, Ui.lp(-1, -2, 0, dp(18), 0, dp(20)));

        TabBar.attach(this, TabBar.SETTINGS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        if (!builtLang.equals(Lang.resolvedUi(this))) {
            recreate();
            return;
        }
        refresh();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void buildHero(LinearLayout content) {
        LinearLayout hero = Ui.card(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        OrbView orb = new OrbView(this);
        hero.addView(orb, Ui.lp(dp(64), dp(64)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, "ULTRON", 20, Theme.TEXT);
        name.setTypeface(Theme.medium());
        name.setLetterSpacing(0.25f);
        col.addView(name);
        col.addView(Ui.text(this, Lang.t(this, "Your personal AI, powered by Gemini"), 12.5f, Theme.MUTED),
            Ui.lp(-2, -2, 0, dp(2), 0, 0));
        heroPill = new TextView(this);
        col.addView(heroPill, Ui.lp(-2, -2, 0, dp(10), 0, 0));
        hero.addView(col, Ui.lp(-2, -2, dp(16), 0, 0, 0));
        content.addView(hero, Ui.lp(-1, -2));
    }

    private void addRow(LinearLayout parent, int idx, int icon, int tint, String title, final Class<?> target) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Theme.card(row.getContext()));
        row.setPadding(dp(14), dp(14), dp(12), dp(14));
        row.setClickable(true);

        int rgb = tint & 0x00FFFFFF;
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(Theme.rect(this, rgb | 0x26000000, 14, rgb | 0x55000000, 1));
        IconView ic = new IconView(this);
        ic.setType(icon);
        ic.setColor(tint);
        tile.addView(ic, Ui.lp(dp(22), dp(22)));
        row.addView(tile, Ui.lp(dp(46), dp(46)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(this, Lang.t(this, title), 16, Theme.TEXT));
        TextView sub = Ui.text(this, "", 12.5f, Theme.MUTED);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        subs[idx] = sub;
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(dp(14), 0, dp(8), 0);
        row.addView(col, cp);

        IconView chev = new IconView(this);
        chev.setType(IconView.CHEVRON);
        chev.setColor(Theme.MUTED);
        chev.setRotation(-90f);
        row.addView(chev, Ui.lp(dp(22), dp(22)));

        row.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) v.setAlpha(0.72f);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.setAlpha(1f);
                return false;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.haptic(v, Store.haptics(SettingsActivity.this));
                startActivity(new Intent(SettingsActivity.this, target));
                overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
            }
        });
        parent.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
    }

    private void refresh() {
        String k = Store.key(this);
        if (k.isEmpty()) {
            Ui.stylePill(heroPill, Lang.t(this, "\u25CF  Not connected"), Theme.RED, Theme.RED_BG);
        } else if (Store.verified(this)) {
            Ui.stylePill(heroPill, Lang.t(this, "\u25CF  Connected"), Theme.GREEN, Theme.GREEN_BG);
        } else {
            Ui.stylePill(heroPill, Lang.t(this, "\u25CF  Key saved \u00B7 not tested"), Theme.AMBER, Theme.AMBER_BG);
        }
        String dot = " \u00B7 ";
        subs[0].setText(Lang.t(this, k.isEmpty() ? "Not connected"
            : (Store.verified(this) ? "Connected \u00B7 key saved" : "Key saved \u00B7 not tested")));
        subs[1].setText(Lang.t(this, "Active") + dot + Store.model(this));
        boolean custom = !Store.system(this).trim().isEmpty();
        subs[2].setText(Lang.t(this, custom ? "Custom personality" : "Ultron personality")
            + dot + Lang.t(this, "creativity") + " " + String.format(Locale.US, "%.1f", Store.temp(this)));
        subs[3].setText(Lang.t(this, Store.voiceReply(this) ? "Spoken replies on" : "Spoken replies off")
            + dot + Lang.t(this, "depth") + " " + String.format(Locale.US, "%.1f", Store.pitch(this)));
        subs[4].setText(Lang.t(this, "Chat history & saved model tests"));
        subs[10].setText("Colors and Ultron head glow");
        subs[5].setText(Lang.t(this, "Permissions and installed apps"));
        subs[6].setText(Lang.t(this, AssistantPrefs.on(this)
            ? "On duty \u00B7 routines, memory, briefings" : "Off duty \u00B7 tap to set up"));
        subs[7].setText(Lang.uiName(this) + dot + Lang.aiName(this));
        subs[8].setText(TradeConfig.modeLabel(this) + dot
            + (TradeConfig.killed(this) ? "Kill switch ON" : "You approve every order"));
        subs[11].setText(EmailConfig.configured(this) ? (EmailReader.checkedAt(this) == 0 ? "Saved \u00B7 not tested" : EmailReader.unread(this) + " unread \u00B7 you approve sends") : "Not connected \u00B7 tap to set up");
    }
}
