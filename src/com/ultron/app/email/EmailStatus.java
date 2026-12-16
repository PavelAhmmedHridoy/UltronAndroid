package com.ultron.app;

import android.content.Context;

/** One place that answers "what is the email system doing right now?" for every email screen. Pure data, no views. */
final class EmailStatus {
    static final int NOT_CONNECTED = 0, ERROR = 1, OFF = 2, SLEEPING = 3, ACTIVE = 4;

    int state;
    String headline = "", detail = "";
    int color = Theme.MUTED;

    private EmailStatus() {
    }

    static EmailStatus now(Context c) {
        EmailStatus s = new EmailStatus();
        String err = EmailReader.error(c);
        if (!EmailConfig.configured(c)) {
            s.state = NOT_CONNECTED;
            s.headline = "Email is not connected";
            s.detail = "Add your address and app password below, then tap Save and test.";
        } else if (!err.isEmpty()) {
            s.state = ERROR;
            s.headline = "Problem with your inbox";
            s.detail = err;
            s.color = Theme.RED;
        } else if (!EmailSend.autoAi(c)) {
            s.state = OFF;
            s.headline = "Auto-reply is off";
            s.detail = "Ultron reads your mail only when you ask. Turn Auto-reply on to let it answer by itself.";
        } else if (!BgPower.on(c)) {
            s.state = SLEEPING;
            s.headline = "Auto-reply is waiting";
            s.detail = "Background power is OFF. Turn it on and Ultron reads and replies by itself.";
            s.color = Theme.AMBER;
        } else {
            s.state = ACTIVE;
            s.headline = "Auto-reply is working";
            long last = EmailAutoService.running && EmailAutoService.beat > 0 ? EmailAutoService.beat : EmailReader.checkedAt(c);
            s.detail = "Checks every minute  \u00B7  " + (last == 0 ? "starting..." : "last check " + EmailReader.ago(last))
                + "  \u00B7  " + EmailReader.unread(c) + " unread";
            s.color = Theme.GREEN;
        }
        return s;
    }
}
