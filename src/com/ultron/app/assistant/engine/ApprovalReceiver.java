package com.ultron.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Handles the Approve and Dismiss buttons on an approval card. */
public class ApprovalReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        long id = i.getLongExtra(Approvals.EXTRA_ID, 0L);
        if (Approvals.ACTION_APPROVE.equals(i.getAction())) Approvals.approve(c, id);
        else if (Approvals.ACTION_DISMISS.equals(i.getAction())) Approvals.dismiss(c, id);
    }
}
