package com.ultron.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

final class ModelsPanel extends ModelsPanelP2 {
    void apply(Row r) {
        if (r.root == null) return;
        ModelStore.Item it = r.item;
        boolean active = it.usable() && it.name.equals(Providers.model(a, Providers.activeId(a)));
        String label;
        int fg;
        int bg;
        if (r.testing) {
            label = "… testing";
            fg = Theme.MUTED;
            bg = Theme.GRAY_BG;
        } else if (active) {
            label = "★ Active";
            fg = Theme.CYAN;
            bg = 0x3322D3EE;
        } else if (it.state == ModelStore.GOOD) {
            label = it.label;
            fg = Theme.GREEN;
            bg = Theme.GREEN_BG;
        } else if (it.state == ModelStore.BUSY) {
            label = it.label;
            fg = Theme.AMBER;
            bg = Theme.AMBER_BG;
        } else if (it.state == ModelStore.BAD) {
            label = it.label;
            fg = Theme.RED;
            bg = Theme.RED_BG;
        } else {
            label = "Not tested";
            fg = Theme.MUTED;
            bg = Theme.GRAY_BG;
        }
        Ui.stylePill(r.pill, label, fg, bg);
        r.root.setBackground(Theme.rect(a, active ? Theme.ACCENT_BG : Theme.SURFACE2, 18,
            active ? Theme.CYAN : Theme.BORDER_SOFT, active ? 1.5f : 1f));
        r.root.setPadding(dp(14), dp(14), dp(14), dp(14));

        String text;
        int ofg;
        int obg;
        if (r.testing) {
            text = "Testing …";
            ofg = Theme.MUTED;
            obg = Theme.GRAY_BG;
        } else if (it.state == ModelStore.NONE && it.output.isEmpty()) {
            text = "Not tested yet. Tap Test.";
            ofg = Theme.MUTED;
            obg = Theme.GRAY_BG;
        } else {
            text = it.output;
            if (it.at > 0) {
                text += "\nTested " + new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(new Date(it.at));
            }
            if (it.state == ModelStore.GOOD) {
                ofg = Theme.GREEN;
                obg = Theme.GREEN_BG;
            } else if (it.state == ModelStore.BUSY) {
                ofg = Theme.AMBER;
                obg = Theme.AMBER_BG;
            } else if (it.state == ModelStore.BAD) {
                ofg = Theme.RED;
                obg = Theme.RED_BG;
            } else {
                ofg = Theme.MUTED;
                obg = Theme.GRAY_BG;
            }
        }
        r.out.setText(text);
        r.out.setTextSize(12);
        r.out.setTextColor(ofg);
        r.out.setBackground(Theme.rect(a, obg, 12, 0, 0));
        r.out.setPadding(dp(12), dp(10), dp(12), dp(10));
        r.bTest.setAlpha(it.state == ModelStore.NONE ? 1f : 0.5f);
        r.bSelect.setAlpha(it.usable() ? 1f : 0.4f);
    }

    ModelsPanel(Activity act, LinearLayout parent, Runnable change) {
        a = act;
        onChange = change;
        parent.addView(Ui.label(a, "Models"), Ui.lp(-2, -2, dp(4), dp(22), 0, dp(8)));
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        IconView ic = new IconView(a);
        ic.setType(IconView.CHIP);
        ic.setColor(Theme.CYAN);
        head.addView(ic, Ui.lp(dp(22), dp(22)));
        head.addView(Ui.title(a, Providers.label(Providers.activeId(a)) + " models", 17, Theme.TEXT), Ui.lp(-2, -2, dp(10), 0, 0, 0));
        card.addView(head);

        activeLbl = Ui.title(a, "", 13, Theme.CYAN);
        card.addView(activeLbl, Ui.lp(-2, -2, 0, dp(6), 0, 0));
        card.addView(Ui.text(a, "Find models for your key, test them once, then select. Results are saved until you test again.",
            12.5f, Theme.MUTED), Ui.lp(-1, -2, 0, dp(4), 0, 0));

        findBtn = Ui.button(a, "Find models", Ui.PRIMARY, 14.5f);
        card.addView(findBtn, Ui.lp(-1, dp(48), 0, dp(14), 0, 0));
        allBtn = Ui.button(a, "Test all untested", Ui.GHOST, 14);
        card.addView(allBtn, Ui.lp(-1, dp(44), 0, dp(8), 0, 0));
        summary = Ui.text(a, "", 12.5f, Theme.MUTED);
        card.addView(summary, Ui.lp(-2, -2, 0, dp(12), 0, 0));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        card.addView(list, Ui.lp(-1, -2));

        findBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                findModels();
            }
        });
        allBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ArrayList<Row> todo = new ArrayList<Row>();
                for (Row r : rows) {
                    if (r.item.state == ModelStore.NONE) todo.add(r);
                }
                if (todo.isEmpty()) Ui.toast(a, "Everything is already tested");
                else probe(todo);
            }
        });
        reload();
    }
}
