package com.ultron.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

final class Sheet {

    static LinearLayout container(Activity a) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.sheet_bg);
        c.setPadding(Ui.dp(a, 22), Ui.dp(a, 12), Ui.dp(a, 22), Ui.dp(a, 26));
        View handle = new View(a);
        handle.setBackground(Theme.rect(a, Theme.BORDER, 3, 0, 0));
        LinearLayout.LayoutParams hp = Ui.lp(Ui.dp(a, 40), Ui.dp(a, 5), 0, 0, 0, Ui.dp(a, 18));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(handle, hp);
        return c;
    }

    static Dialog show(Activity a, View content) {
        Dialog d = new Dialog(a, R.style.SheetTheme);
        d.setContentView(content);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(-1, -2);
            w.setGravity(Gravity.BOTTOM);
            w.setBackgroundDrawable(new ColorDrawable(0));
        }
        d.show();
        return d;
    }

    static void confirm(final Activity a, String title, String msg, String okText,
                        boolean danger, final Runnable onOk) {
        LinearLayout c = container(a);
        c.addView(Ui.title(a, title, 20, Theme.TEXT));
        c.addView(Ui.text(a, msg, 14, Theme.MUTED), Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, Ui.dp(a, 22)));
        LinearLayout row = new LinearLayout(a);
        Button cancel = Ui.button(a, "Cancel", Ui.GHOST, 15);
        Button ok = Ui.button(a, okText, danger ? Ui.DANGER : Ui.PRIMARY, 15);
        row.addView(cancel, Ui.lpw(Ui.dp(a, 50), 0));
        row.addView(ok, Ui.lpw(Ui.dp(a, 50), Ui.dp(a, 10)));
        c.addView(row);
        final Dialog d = show(a, c);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                onOk.run();
            }
        });
    }

    static void models(final Activity a, final Runnable onChanged) {
        if (Providers.custom(a)) {
            a.startActivity(new Intent(a, ModelsSettingsActivity.class));
            a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
            return;
        }
        LinearLayout c = container(a);
        c.addView(Ui.title(a, "Choose model", 20, Theme.TEXT));
        c.addView(Ui.text(a, "Models you've tested with your key.", 13, Theme.MUTED),
            Ui.lp(-1, -2, 0, Ui.dp(a, 4), 0, Ui.dp(a, 16)));

        String current = Store.model(a);
        ArrayList<ModelStore.Item> ok = new ArrayList<ModelStore.Item>();
        for (ModelStore.Item i : ModelStore.load(a)) {
            if (i.usable()) ok.add(i);
        }
        boolean inList = false;
        for (ModelStore.Item i : ok) {
            if (i.name.equals(current)) inList = true;
        }
        if (!inList) {
            ModelStore.Item cur = new ModelStore.Item();
            cur.name = current;
            cur.display = "Current model (not tested yet)";
            ok.add(0, cur);
        }

        final Dialog[] dlg = new Dialog[1];
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        for (final ModelStore.Item i : ok) {
            boolean active = i.name.equals(current);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
            row.setBackground(Theme.rect(a, active ? Theme.ACCENT_BG : Theme.SURFACE2, 16,
                active ? Theme.CYAN : Theme.BORDER_SOFT, active ? 1.5f : 1f));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(Ui.title(a, i.name, 15, Theme.TEXT));
            TextView d2 = Ui.text(a, i.display.isEmpty() ? i.name : i.display, 12, Theme.MUTED);
            col.addView(d2);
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
                    Store.setModel(a, i.name);
                    dlg[0].dismiss();
                    onChanged.run();
                }
            });
            list.addView(row, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(a, 8)));
        }
        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(list);
        int h = Math.min(ok.size() * Ui.dp(a, 72), (int) (a.getResources().getDisplayMetrics().heightPixels * 0.5f));
        c.addView(sv, new LinearLayout.LayoutParams(-1, h));

        Button manage = Ui.button(a, "Manage models in Settings", Ui.GHOST, 14);
        c.addView(manage, Ui.lp(-1, Ui.dp(a, 48), 0, Ui.dp(a, 10), 0, 0));
        dlg[0] = show(a, c);
        manage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg[0].dismiss();
                a.startActivity(new Intent(a, SettingsActivity.class));
                a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
            }
        });
    }
}
