package com.ultron.app;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Assistant screen: switch Ultron "on duty", pick what it may watch, set quiet hours and the morning
 * briefing, manage routines and memory, and see everything it did while you were away.
 */

abstract class AssistantActivityP1 extends PageActivity {
    abstract void briefingCard();
    abstract void logCard();
    abstract void memoryCard();
    abstract void quietCard();
    abstract void routinesCard();

    LinearLayout body;

    interface TimeResult {
        void got(int minutes);
    }

    @Override
    protected String pageTitle() {
        return "Assistant";
    }

    @Override
    protected String pageSubtitle() {
        return "On duty around the clock, on your terms";
    }

    @Override
    protected void build(LinearLayout c) {
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        c.addView(body, new LinearLayout.LayoutParams(-1, -2));
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        AssistantService.ensure(this);
        if (body != null) render();
    }

    void render() {
        body.removeAllViews();
        BgPowerCard.add(this, body);
        dutyCard();
        watchCard();
        quietCard();
        briefingCard();
        routinesCard();
        memoryCard();
        logCard();
    }

    LinearLayout card(String label) {
        body.addView(Ui.label(this, label), Ui.lp(-2, -2, dp(4), dp(18), 0, dp(8)));
        LinearLayout card = Ui.card(this);
        body.addView(card, Ui.lp(-1, -2));
        return card;
    }

    TextView note(String s) {
        TextView t = Ui.text(this, s, 12.5f, Theme.MUTED);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    // ---------- on duty ----------

    void dutyCard() {
        LinearLayout card = card("Duty");
        card.addView(Ui.toggleRow(this, "On duty, 24/7",
            "Keeps Ultron running in the background and restarts it after a reboot",
            AssistantPrefs.on(this), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    AssistantPrefs.setOn(AssistantActivityP1.this, on);
                    if (on && !BgPower.on(AssistantActivityP1.this)) {
                        BgPower.set(AssistantActivityP1.this, true);
                        AssistantActivityP1.this.recreate();
                    }
                    if (on) {
                        AssistantService.ensure(AssistantActivityP1.this);
                        Routines.scheduleAll(AssistantActivityP1.this);
                        ActivityLog.add(AssistantActivityP1.this, "info", "Went on duty.");
                    } else {
                        stopService(new Intent(AssistantActivityP1.this, AssistantService.class));
                        ActivityLog.add(AssistantActivityP1.this, "info", "Went off duty.");
                    }
                    render();
                }
            }));
        TextView st = new TextView(this);
        boolean ok = AssistantPrefs.on(this) && AssistantService.running;
        Ui.stylePill(st, ok ? "\u25CF  Working" : (AssistantPrefs.on(this) ? "\u25CF  Starting" : "\u25CF  Off duty"),
            ok ? Theme.GREEN : (AssistantPrefs.on(this) ? Theme.AMBER : Theme.MUTED),
            ok ? Theme.GREEN_BG : (AssistantPrefs.on(this) ? Theme.AMBER_BG : Theme.GRAY_BG));
        card.addView(st, Ui.lp(-2, -2, 0, dp(12), 0, 0));
        card.addView(note("Android may stop background apps to save battery. If Ultron goes quiet, allow it to run "
            + "without battery limits."), Ui.lp(-2, -2, 0, dp(10), 0, 0));
        addButton(card, "Allow unrestricted battery", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            }
        });
        card.addView(note("Ultron never sends messages, calls, or pays on its own initiative. Anything it wants to do "
            + "for you appears as a card you must approve first."), Ui.lp(-2, -2, 0, dp(12), 0, 0));
    }

    void addButton(LinearLayout card, String text, View.OnClickListener l) {
        android.widget.Button b = Ui.button(this, text, Ui.GHOST, 13);
        b.setOnClickListener(l);
        card.addView(b, Ui.lp(-1, dp(42), 0, dp(10), 0, 0));
    }

    void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            Ui.toast(this, "Couldn\u2019t open that settings page");
        }
    }

    // ---------- watching notifications ----------

    boolean listenerOn() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        ComponentName me = new ComponentName(this, UltronNotificationListener.class);
        return flat.contains(me.flattenToString());
    }

    void watchCard() {
        LinearLayout card = card("Notifications");
        card.addView(Ui.toggleRow(this, "Triage notifications",
            "Reads only the apps you choose and tells you what matters",
            AssistantPrefs.watch(this), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    AssistantPrefs.setWatch(AssistantActivityP1.this, on);
                    render();
                }
            }));
        if (!AssistantPrefs.watch(this)) {
            card.addView(note("Off: Ultron reads no notifications."), Ui.lp(-2, -2, 0, dp(10), 0, 0));
            return;
        }
        int n = AssistantPrefs.watched(this).size();
        card.addView(note(n == 0 ? "No apps chosen yet, so nothing is read."
            : n + " app(s) watched. Title and a short text are sent to your AI provider; anything that looks like "
            + "a code, password or card number is dropped on the phone first."), Ui.lp(-2, -2, 0, dp(10), 0, 0));
        addButton(card, "Choose apps to watch", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseApps();
            }
        });
        if (!listenerOn()) {
            card.addView(note("Notification access is not granted yet."), Ui.lp(-2, -2, 0, dp(12), 0, 0));
            addButton(card, "Grant notification access", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSettings("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
                }
            });
        }
    }

    void chooseApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> all = pm.queryIntentActivities(main, 0);
        final ArrayList<String[]> apps = new ArrayList<String[]>(); // {label, package}
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            apps.add(new String[]{String.valueOf(ri.loadLabel(pm)), pkg});
        }
        Collections.sort(apps, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return a[0].compareToIgnoreCase(b[0]);
            }
        });
        final Set<String> chosen = AssistantPrefs.watched(this);
        String[] labels = new String[apps.size()];
        final boolean[] on = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i)[0];
            on[i] = chosen.contains(apps.get(i)[1]);
        }
        new AlertDialog.Builder(this)
            .setTitle("Apps Ultron may read")
            .setMultiChoiceItems(labels, on, new DialogInterface.OnMultiChoiceClickListener() {
                @Override
                public void onClick(DialogInterface d, int which, boolean checked) {
                    on[which] = checked;
                }
            })
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    Set<String> out = new HashSet<String>();
                    for (int i = 0; i < apps.size(); i++) if (on[i]) out.add(apps.get(i)[1]);
                    AssistantPrefs.setWatched(AssistantActivityP1.this, out);
                    render();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
