package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** A routine's alarm went off: queue it for the assistant, then schedule its next run. */
public class RoutineReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        long id = i.getLongExtra(Routines.EXTRA_ID, 0L);
        Routines.Routine r = Routines.find(c, id);
        if (r == null || !r.on) return;
        Routines.schedule(c, r); // always re-arm first, so a crash below never loses the routine
        if (!AssistantPrefs.on(c)) return;
        AssistantService.post(c, AssistantService.Job.routine(id));
    }
}
