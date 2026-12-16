package com.ultron.app;

import android.app.AppOpsManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.TextView;

abstract class ManageAppsActivityP1 extends PageActivity {
    abstract void addItem(LinearLayout parent, int id, int icon, int tint, String title, String subtitle);
    abstract void tickPhone(TextView pill);

    static final int ACCESSIBILITY = 0;

    static final int OVERLAY = 1;

    static final int NOTIFICATIONS = 2;

    static final int USAGE = 3;

    static final int FILES = 4;

    static final int BATTERY = 5;

    static final int ENABLED = 0;

    static final int DISABLED = 1;

    static final int NOT_REQUIRED = 2;

    static final int PHONE = 11;

    static final int EMERGENCY = 12;

    boolean phTick = false;

    TextView[] pills = new TextView[20];

    @Override
    protected String pageTitle() {
        return "Manage Apps";
    }

    @Override
    protected String pageSubtitle() {
        return "Permissions and app access";
    }

    @Override
    protected void build(LinearLayout c) {
        c.addView(Ui.label(this, "Permissions"), Ui.lp(-2, -2, dp(4), 0, 0, dp(10)));
        addItem(c, ACCESSIBILITY, IconView.SPARK, Theme.CYAN, "Accessibility", "Screen reading and control");
        addItem(c, OVERLAY, IconView.DASH, 0xFFA78BFA, "Display Over Other Apps", "Show Ultron above other apps");
        addItem(c, PHONE, IconView.BOLT, Theme.VIOLET, "Phone Control", "Let chat and voice work in apps for you");
        addItem(c, EMERGENCY, IconView.CHAT, Theme.RED, "Emergency Contact", "Voice: call my emergency contact");
        addItem(c, NOTIFICATIONS, IconView.CHAT, Theme.AMBER, "Notification Access", "Read and manage notifications");
        addItem(c, USAGE, IconView.CHIP, Theme.GREEN, "Usage Access", "See which apps are in use");
        addItem(c, FILES, IconView.COPY, Theme.BLUE, "File Access", "Files and storage");
        addItem(c, BATTERY, IconView.BOLT, Theme.RED, "Battery Settings", "Ignore battery optimization");

        c.addView(Ui.label(this, "App permissions"), Ui.lp(-2, -2, dp(4), dp(12), 0, dp(10)));
        addItem(c, PermDisclosure.CAL, IconView.CHAT, Theme.CYAN, "Calendar", "Read events for briefings");
        addItem(c, PermDisclosure.MIC, IconView.SPEAKER, Theme.GREEN, "Microphone", "Voice commands");
        addItem(c, PermDisclosure.CONTACTS, IconView.CHAT, Theme.BLUE, "Contacts", "Find who to call");
        addItem(c, PermDisclosure.CALL, IconView.BOLT, Theme.RED, "Phone Calls", "Call a contact when you ask");
        addItem(c, PermDisclosure.NOTIF, IconView.CHAT, Theme.AMBER, "Notifications", "Reminders and status");

        c.addView(Ui.label(this, "Apps"), Ui.lp(-2, -2, dp(4), dp(12), 0, dp(10)));
        addItem(c, -1, IconView.HOME, Theme.CYAN, "Installed Apps", "Browse apps on this device");
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        AgentService.ensure(this); // e.g. the user just granted Accessibility for a Phone Control they switched on
        refreshStatuses();
    }

    // ---- status -------------------------------------------------------------

    void refreshStatuses() {
        for (int id = 0; id < pills.length; id++) {
            TextView pill = pills[id];
            if (pill == null) continue;
            if (id == EMERGENCY) {
                String en = EmergencyCall.savedName(this);
                if (en.isEmpty()) Ui.stylePill(pill, "\u25CF  Not set", Theme.AMBER, Theme.AMBER_BG);
                else Ui.stylePill(pill, "\u25CF  " + en, Theme.GREEN, Theme.GREEN_BG);
                continue;
            }
            if (id == PHONE) {
                if (!Store.phoneControl(this) && !AgentService.running) {
                    Ui.stylePill(pill, "\u25CF  Off", Theme.MUTED, Theme.GRAY_BG);
                } else if (!componentListed(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)) {
                    Ui.stylePill(pill, "\u25CF  On  \u00B7  needs Accessibility", Theme.AMBER, Theme.AMBER_BG);
                } else if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                    Ui.stylePill(pill, "\u25CF  On  \u00B7  needs Display over apps", Theme.AMBER, Theme.AMBER_BG);
                } else if (!AgentService.running) {
                    Ui.stylePill(pill, "\u25CF  On  \u00B7  starting", Theme.AMBER, Theme.AMBER_BG);
                    tickPhone(pill);
                } else if (AgentService.busy) {
                    Ui.stylePill(pill, "\u25CF  Working  \u00B7  step " + AgentService.step, Theme.RED, Theme.RED_BG);
                    tickPhone(pill);
                } else {
                    Ui.stylePill(pill, "\u25CF  On  \u00B7  ready", Theme.GREEN, Theme.GREEN_BG);
                    tickPhone(pill);
                }
                continue;
            }
            int s = statusOf(id);
            if (s == ENABLED) {
                Ui.stylePill(pill, "\u25CF  Enabled", Theme.GREEN, Theme.GREEN_BG);
            } else if (s == NOT_REQUIRED) {
                Ui.stylePill(pill, "\u25CF  Not Required", Theme.MUTED, Theme.GRAY_BG);
            } else {
                Ui.stylePill(pill, "\u25CF  Not Enabled", Theme.AMBER, Theme.AMBER_BG);
            }
        }
    }

    int statusOf(int id) {
        try {
            switch (id) {
                case ACCESSIBILITY:
                    return componentListed(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ? ENABLED : DISABLED;
                case NOTIFICATIONS:
                    return componentListed("enabled_notification_listeners") ? ENABLED : DISABLED;
                case OVERLAY:
                    if (Build.VERSION.SDK_INT < 23) return NOT_REQUIRED;
                    return Settings.canDrawOverlays(this) ? ENABLED : DISABLED;
                case USAGE:
                    return usageAllowed() ? ENABLED : DISABLED;
                case FILES:
                    if (Build.VERSION.SDK_INT >= 30) {
                        return Environment.isExternalStorageManager() ? ENABLED : DISABLED;
                    }
                    if (Build.VERSION.SDK_INT >= 23) {
                        boolean r = checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE")
                            == PackageManager.PERMISSION_GRANTED;
                        boolean w = checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                            == PackageManager.PERMISSION_GRANTED;
                        return (r && w) ? ENABLED : DISABLED;
                    }
                    return NOT_REQUIRED;
                case BATTERY:
                    if (Build.VERSION.SDK_INT < 23) return NOT_REQUIRED;
                    PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                    return (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName()))
                        ? ENABLED : DISABLED;
                default:
                    if (PermDisclosure.isRuntime(id)) return PermDisclosure.status(this, id);
                    return DISABLED;
            }
        } catch (Exception e) {
            return DISABLED;
        }
    }

    /** True if Android's enabled-services list for this setting contains a component of this app. */
    boolean componentListed(String secureKey) {
        String flat = Settings.Secure.getString(getContentResolver(), secureKey);
        if (TextUtils.isEmpty(flat)) return false;
        String pkg = getPackageName();
        for (String part : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null && pkg.equals(cn.getPackageName())) return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    boolean usageAllowed() {
        AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        int mode = ops.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), getPackageName());
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return checkCallingOrSelfPermission("android.permission.PACKAGE_USAGE_STATS")
                == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    // ---- opening Android settings ------------------------------------------

    Intent[] intentsFor(int id) {
        Uri pkgUri = Uri.parse("package:" + getPackageName());
        Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri);
        switch (id) {
            case ACCESSIBILITY:
                return new Intent[]{new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), details};
            case OVERLAY:
                return new Intent[]{
                    new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri),
                    new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                    details};
            case NOTIFICATIONS:
                return new Intent[]{new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), details};
            case USAGE:
                return new Intent[]{
                    new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri),
                    new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                    details};
            case FILES:
                if (Build.VERSION.SDK_INT >= 30) {
                    return new Intent[]{
                        new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri),
                        new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                        details};
                }
                return new Intent[]{details};
            case BATTERY:
                return new Intent[]{new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), details};
            default:
                return new Intent[]{details};
        }
    }

    void launch(Intent[] options) {
        for (Intent i : options) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException e) {
                // try the next fallback
            } catch (SecurityException e) {
                // try the next fallback
            }
        }
        Ui.toast(this, "This settings screen isn\u2019t available on your device");
    }
}
