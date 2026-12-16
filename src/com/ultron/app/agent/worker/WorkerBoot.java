package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Wakes the worker after a reboot, an app update, or when the alarm rings. */
public class WorkerBoot extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) || EmailAutoService.ACTION.equals(a)) {
            if (EmailSend.autoOn(c)) EmailAutoService.start(c); // Auto-reply (only with Background power ON): restart / wake the email service
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
            || WorkerSchedule.ACTION.equals(a)) {
            if (BgPower.on(c)) OrgService.ensure(c);
            if (BgPower.on(c)) MarketService.ensure(c);
            if (BgPower.on(c) && WorkerStore.enabled(c)) WorkerService.kick(c, 0);
        }
    }
}
