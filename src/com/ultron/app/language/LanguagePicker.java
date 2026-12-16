package com.ultron.app;

import android.app.Activity;
import android.app.Dialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** A bottom sheet with a search box and every language, plus optional special rows on top. */
final class LanguagePicker {
    interface OnPick {
        void pick(String code);
    }

    private final Activity a;
    private final String current;
    private final String[][] specials;
    private final OnPick cb;
    private final LinearLayout list;
    private Dialog dlg;

    private LanguagePicker(Activity a, String[][] specials, String current, OnPick cb) {
        this.a = a;
        this.specials = specials;
        this.current = current;
        this.cb = cb;
        this.list = new LinearLayout(a);
        this.list.setOrientation(LinearLayout.VERTICAL);
    }

    /** specials: rows of {code, title, subtitle} shown before the full language list. */
    static void show(Activity a, String title, String[][] specials, String current, OnPick cb) {
        new LanguagePicker(a, specials, current, cb).open(title);
    }

    private void open(String title) {
        LinearLayout c = Sheet.container(a);
        c.addView(Ui.title(a, title, 20, Theme.TEXT));
        final EditText search = Ui.field(a, Lang.t(a, "Search languages"), false);
        search.setSingleLine(true);
        c.addView(search, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 12), 0, Ui.dp(a, 12)));

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(list);
        int h = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.5f);
        c.addView(sv, new LinearLayout.LayoutParams(-1, h));

        fill("");
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c1, int a1) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c1) {
                fill(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        dlg = Sheet.show(a, c);
    }

    private void fill(String query) {
        list.removeAllViews();
        String q = query.trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        if (q.isEmpty() && specials != null) {
            for (String[] s : specials) {
                addRow(s[0], s[1], s[2]);
                shown++;
            }
        }
        for (Lang.Item i : Lang.all()) {
            if (!q.isEmpty() && !i.english.toLowerCase(Locale.ROOT).contains(q)
                && !i.nativeName.toLowerCase(Locale.ROOT).contains(q)
                && !i.code.toLowerCase(Locale.ROOT).equals(q)) continue;
            addRow(i.code, i.nativeName, i.english.equals(i.nativeName) ? "" : i.english);
            shown++;
        }
        if (shown == 0) {
            TextView none = Ui.text(a, Lang.t(a, "No language found"), 14, Theme.MUTED);
            none.setGravity(Gravity.CENTER);
            list.addView(none, Ui.lp(-1, -2, 0, Ui.dp(a, 24), 0, Ui.dp(a, 24)));
        }
    }

    private void addRow(final String code, String title, String sub) {
        boolean active = code.equals(current);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        row.setBackground(Theme.rect(a, active ? Theme.ACCENT_BG : Theme.SURFACE2, 16,
            active ? Theme.CYAN : Theme.BORDER_SOFT, active ? 1.5f : 1f));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(a, title, 15, Theme.TEXT));
        if (!sub.isEmpty()) col.addView(Ui.text(a, sub, 12, Theme.MUTED));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        if (active) {
            IconView chk = new IconView(a);
            chk.setType(IconView.CHECK);
            chk.setColor(Theme.CYAN);
            row.addView(chk, Ui.lp(Ui.dp(a, 22), Ui.dp(a, 22)));
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.haptic(v, Store.haptics(a));
                if (dlg != null) dlg.dismiss();
                cb.pick(code);
            }
        });
        list.addView(row, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 8)));
    }
}
