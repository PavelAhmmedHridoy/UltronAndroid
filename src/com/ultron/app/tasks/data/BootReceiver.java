package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms are wiped by a reboot or an app update, so schedule them all again. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            Reminders.rescheduleAll(c);
            Routines.scheduleAll(c);
            AssistantService.ensure(c);
            if (BgPower.on(c)) LiveService.ensure(c);
        }
    }
}
