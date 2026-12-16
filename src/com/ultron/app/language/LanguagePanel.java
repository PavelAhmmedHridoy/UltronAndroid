package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings cards: the app language and the AI language. */
final class LanguagePanel {
    private final Activity a;
    private TextView status;

    LanguagePanel(Activity a, LinearLayout parent) {
        this.a = a;
        section(parent, "App language", "The language of menus and buttons", true);
        section(parent, "AI language", "The language Ultron replies and speaks in", false);

        status = Ui.text(a, Lang.t(a, "Translated texts are made by AI and saved on this phone."), 12, Theme.MUTED);
        parent.addView(status, Ui.lp(-1, -2, Ui.dp(a, 4), Ui.dp(a, 14), Ui.dp(a, 4), 0));

        String ui = Lang.resolvedUi(a);
        if (!ui.equals("en")) {
            Button again = Ui.button(a, Lang.t(a, "Translate app again"), Ui.GHOST, 14.5f);
            parent.addView(again, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 14), 0, 0));
            again.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    translate(Lang.resolvedUi(LanguagePanel.this.a), true);
                }
            });
        }
    }

    private void section(LinearLayout parent, String head, String sub, final boolean isApp) {
        parent.addView(Ui.label(a, Lang.t(a, head)), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 18), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(Ui.text(a, Lang.t(a, sub), 12.5f, Theme.MUTED));
        TextView value = Ui.title(a, isApp ? Lang.uiName(a) : Lang.aiName(a), 17, Theme.CYAN);
        card.addView(value, Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));
        parent.addView(card, Ui.lp(-1, -2));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.haptic(v, Store.haptics(a));
                if (isApp) pickApp();
                else pickAi();
            }
        });
    }

    private void pickApp() {
        String[][] sp = {{Lang.SYSTEM, Lang.t(a, "Follow phone"), Lang.t(a, "Follow phone, or pick any language")}};
        LanguagePicker.show(a, Lang.t(a, "Choose app language"), sp, Lang.uiCode(a), new LanguagePicker.OnPick() {
            @Override
            public void pick(String code) {
                Lang.setUi(a, code);
                String real = Lang.resolvedUi(a);
                if (!real.equals("en") && !LangStrings.complete(a, real)) translate(real, false);
                else a.recreate();
            }
        });
    }

    private void pickAi() {
        String[][] sp = {
            {Lang.AUTO, Lang.t(a, "Match what I write"), Lang.t(a, "Reply in whatever language I write")},
            {Lang.SAME, Lang.t(a, "Same as app"), Lang.t(a, "Use the app language")}};
        LanguagePicker.show(a, Lang.t(a, "Choose AI language"), sp, Lang.aiCode(a), new LanguagePicker.OnPick() {
            @Override
            public void pick(String code) {
                Lang.setAi(a, code);
                a.recreate();
            }
        });
    }

    /** Translates the fixed app texts, shows progress, then reloads the page in the new language. */
    private void translate(final String code, boolean force) {
        if (force) LangStrings.clear(a, code);
        status.setTextColor(Theme.CYAN);
        status.setText(Lang.t(a, "Translating\u2026"));
        LangTranslator.run(a, code, new LangTranslator.Progress() {
            @Override
            public void on(int done, int total, boolean finished, String error) {
                if (!finished) {
                    status.setText(Lang.t(a, "Translating\u2026") + " " + done + "/" + total);
                    return;
                }
                if (error != null) Ui.toast(a, error);
                a.recreate();
            }
        });
    }
}
