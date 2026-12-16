package com.ultron.app;

import android.content.Context;

/** Turns Auto-reply on or off and makes sure the 24/7 worker is running so it works with the app closed. */
final class EmailAutoOn {
    private EmailAutoOn() {
    }

    /** Called when the app opens: keeps the email service alive while Auto-reply AND Background power are on. */
    static void ensure(Context c) {
        if (!EmailSend.autoOn(c) || EmailAutoService.running) return;
        EmailAutoService.start(c);
    }

    /** Starts or stops the email service to match the two switches (Auto-reply and Background power). */
    static void sync(Context c) {
        if (EmailSend.autoOn(c)) EmailAutoService.start(c);
        else EmailAutoService.stop(c);
    }

    /** The Auto-reply switch. */
    static void set(Context c, boolean on) {
        EmailSend.setAutoAi(c, on);
        sync(c);
    }
}
