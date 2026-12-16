package com.ultron.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Browse Apps: lists the apps installed on this device and lets the user switch each one ON or OFF for Ultron.
 * Everything is ON by default. The apps switched OFF are saved in Store and enforced by
 * UltronAccessibilityService, so Ultron will not read, tap, type in, scroll, go back in or open them.
 */
public class BrowseAppsActivity extends PageActivity {
    private static final class Item {
        String pkg;
        String label;
        String key;
        Drawable icon;
        LinearLayout row;
    }

    private final ArrayList<Item> items = new ArrayList<Item>();
    private LinearLayout list;
    private TextView summary;
    private TextView empty;
    private EditText search;
    private boolean loaded = false;
    private boolean destroyed = false;

    @Override
    protected String pageTitle() {
        return "Browse Apps";
    }

    @Override
    protected String pageSubtitle() {
        return "Choose which apps Ultron can use";
    }

    @Override
    protected void build(LinearLayout c) {
        c.addView(Ui.text(this, "Apps switched OFF are never read or controlled by Ultron.", 12.5f, Theme.MUTED));
        summary = Ui.text(this, "Loading apps...", 12.5f, Theme.TEXT2);
        summary.setTypeface(Theme.medium());
        c.addView(summary, Ui.lp(-2, -2, 0, dp(6), 0, 0));

        search = Ui.field(this, "Search apps", false);
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });
        c.addView(search, Ui.lp(-1, dp(48), 0, dp(14), 0, dp(14)));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list, Ui.lp(-1, -2));

        empty = Ui.text(this, "", 13.5f, Theme.MUTED);
        empty.setGravity(Gravity.CENTER);
        empty.setVisibility(View.GONE);
        c.addView(empty, Ui.lp(-1, -2, 0, dp(20), 0, 0));

        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Item> found = loadApps();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (destroyed) return;
                        show(found);
                    }
                });
            }
        }, "ultron-browse-apps").start();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        super.onDestroy();
    }

    /** Every app with a launcher icon, A to Z. Ultron itself is left out (it is always allowed). */
    private ArrayList<Item> loadApps() {
        ArrayList<Item> out = new ArrayList<Item>();
        try {
            PackageManager pm = getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(q, 0);
            HashSet<String> seen = new HashSet<String>();
            for (ResolveInfo ri : apps) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                Item it = new Item();
                it.pkg = pkg;
                it.label = String.valueOf(ri.loadLabel(pm));
                try {
                    it.icon = ri.loadIcon(pm);
                } catch (RuntimeException e) {
                    it.icon = null;
                }
                it.key = (it.label + " " + pkg).toLowerCase(Locale.ROOT);
                out.add(it);
            }
        } catch (RuntimeException e) {
            // show whatever was found
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                int r = a.label.compareToIgnoreCase(b.label);
                return r != 0 ? r : a.pkg.compareTo(b.pkg);
            }
        });
        return out;
    }

    private void show(ArrayList<Item> found) {
        items.clear();
        items.addAll(found);
        list.removeAllViews();
        for (Item it : items) {
            it.row = buildRow(it);
            list.addView(it.row, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        }
        loaded = true;
        updateSummary();
        applyFilter();
    }

    private void updateSummary() {
        Set<String> blocked = Store.blockedApps(this);
        int allowed = 0;
        for (Item it : items) {
            if (!blocked.contains(it.pkg)) allowed++;
        }
        summary.setText(allowed + " of " + items.size() + " apps allowed");
    }

    private void applyFilter() {
        if (!loaded) return;
        String s = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (Item it : items) {
            boolean match = s.length() == 0 || it.key.contains(s);
            it.row.setVisibility(match ? View.VISIBLE : View.GONE);
            if (match) shown++;
        }
        empty.setText(items.isEmpty() ? "No apps found" : "No apps match your search");
        empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private LinearLayout buildRow(final Item it) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Theme.card(row.getContext()));
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setClickable(true);

        ImageView ic = new ImageView(this);
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (it.icon != null) ic.setImageDrawable(it.icon);
        row.addView(ic, Ui.lp(dp(40), dp(40)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.title(this, it.label, 15.5f, Theme.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView sub = Ui.text(this, it.pkg, 11.5f, Theme.MUTED);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(dp(14), 0, dp(12), 0);
        row.addView(col, cp);

        final ToggleView toggle = new ToggleView(this);
        toggle.setChecked(Store.appAllowed(this, it.pkg), false);
        toggle.setOnChange(new ToggleView.OnChange() {
            @Override
            public void onChange(boolean on) {
                Store.setAppAllowed(BrowseAppsActivity.this, it.pkg, on);
                Ui.haptic(toggle, Store.haptics(BrowseAppsActivity.this));
                updateSummary();
            }
        });
        row.addView(toggle, Ui.lp(-2, -2));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle.performClick();
            }
        });
        return row;
    }
}
