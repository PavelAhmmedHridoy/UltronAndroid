package com.ultron.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;

/** The power button card shown at the top of Settings > Assistant. */
final class BgPowerCard {
    private BgPowerCard() {
    }

    static void add(final Activity a, LinearLayout body) {
        body.addView(Ui.label(a, "Background power"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 4), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        body.addView(card, Ui.lp(-1, -2));
        card.addView(Ui.toggleRow(a, "Background power",
            "OFF: Ultron does nothing while the app is closed (saves battery). ON: it may start itself after a reboot, update or alarm.",
            BgPower.on(a), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    BgPower.set(a, on);
                    if (on) askBatteryPermission(a);
                    a.recreate();
                }
            }));
    }

    private static void askBatteryPermission(Activity a) {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(a.getPackageName())) {
                a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + a.getPackageName())));
            }
        } catch (Throwable t) {
            // the phone has no such screen
        }
    }
}
