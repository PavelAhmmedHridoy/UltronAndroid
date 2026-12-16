package com.ultron.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

public class ManageAppsActivity extends ManageAppsActivityP1 {
    void tickPhone(TextView pill) {
        if (phTick) return;
        phTick = true;
        pill.postDelayed(new Runnable() {
            @Override
            public void run() {
                phTick = false;
                refreshStatuses();
            }
        }, 1000);
    }

    void refreshPhoneSoon() {
        if (pills[PHONE] == null) return;
        pills[PHONE].postDelayed(new Runnable() {
            @Override
            public void run() {
                refreshStatuses();
            }
        }, 400);
    }

    /**
     * Switches Phone Control on or off. The choice is saved, so it stays ON until the user turns it off here,
     * with the Stop pill or from the notification. Missing permissions only pause it (shown in the status).
     */
    void togglePhone() {
        if (Store.phoneControl(this) || AgentService.running) {
            Store.setPhoneControl(this, false);
            if (AgentService.running) {
                startService(new Intent(this, AgentService.class).setAction(AgentService.ACTION_STOP));
            }
            refreshPhoneSoon();
            return;
        }
        Store.setPhoneControl(this, true); // remembered while the user grants permissions and comes back
        if (!UltronAccessibilityService.isReady()) {
            Ui.toast(this, "Turn on Ultron in Accessibility first");
            launch(intentsFor(ACCESSIBILITY));
            refreshStatuses();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Ui.toast(this, "Allow \u201cDisplay over other apps\u201d first (needed for the Stop button)");
            launch(intentsFor(OVERLAY));
            refreshStatuses();
            return;
        }
        Intent svc = new Intent(this, AgentService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
            else startService(svc);
        } catch (RuntimeException e) {
            Ui.toast(this, "Couldn\u2019t start Phone Control");
            refreshStatuses();
            return;
        }
        Ui.toast(this, "Phone Control is ON. Ask Ultron in chat or by voice.");
        refreshPhoneSoon();
    }

    void onItemClick(int id, String title) {
        if (id == EMERGENCY) {
            EmergencyCallActivity.pick(this);
            return;
        }
        if (id < 0) {
            openPage(BrowseAppsActivity.class);
            return;
        }
        if (id == PHONE) {
            togglePhone();
            return;
        }
        if (statusOf(id) == NOT_REQUIRED) {
            Ui.toast(this, "Not required on this Android version");
            return;
        }
        final int fid = id;
        if (PermDisclosure.isRuntime(id)) {
            if (statusOf(id) == ENABLED) {
                launch(intentsFor(id)); // already allowed: open Android settings so it can be turned off
                return;
            }
            PermDisclosure.ask(this, id, new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{PermDisclosure.perm(fid)}, 700 + fid);
                }
            });
            return;
        }
        PermDisclosure.ask(this, id, new Runnable() {
            @Override
            public void run() {
                launch(intentsFor(fid));
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        refreshStatuses();
        if (res.length > 0 && res[0] != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= 23
            && perms.length > 0 && !shouldShowRequestPermissionRationale(perms[0])) {
            Ui.toast(this, "Blocked by Android. Opening settings so you can allow it.");
            launch(intentsFor(code - 700));
        }
    }

    // ---- row UI (unchanged style; status pill added) -----------------------

    void addItem(LinearLayout parent, final int id, int icon, int tint,
                         final String title, String subtitle) {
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
        col.addView(Ui.title(this, title, 16, Theme.TEXT));
        TextView sub = Ui.text(this, subtitle, 12.5f, Theme.MUTED);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub, Ui.lp(-2, -2, 0, dp(2), 0, 0));
        if (id >= 0) {
            TextView pill = new TextView(this);
            col.addView(pill, Ui.lp(-2, -2, 0, dp(8), 0, 0));
            pills[id] = pill;
        }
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
                Ui.haptic(v, Store.haptics(ManageAppsActivity.this));
                onItemClick(id, title);
            }
        });
        parent.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
    }
}
