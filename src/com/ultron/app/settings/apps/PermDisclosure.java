package com.ultron.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Build;

/** Plain-language disclosure shown BEFORE any permission is requested. The tap on Allow is saved as consent. */
final class PermDisclosure {
    static final int CAL = 14, MIC = 15, CONTACTS = 16, CALL = 17, NOTIF = 18;
    private static final String[] RT = {
        "android.permission.READ_CALENDAR", "android.permission.RECORD_AUDIO", "android.permission.READ_CONTACTS",
        "android.permission.CALL_PHONE", "android.permission.POST_NOTIFICATIONS"};

    private PermDisclosure() {
    }

    static boolean isRuntime(int id) {
        return id >= CAL && id <= NOTIF;
    }

    static String perm(int id) {
        return RT[id - CAL];
    }

    /** 0 = enabled, 1 = not enabled, 2 = not required on this Android version (same codes as Manage Apps). */
    static int status(Activity a, int id) {
        if (Build.VERSION.SDK_INT < 23) return 2;
        if (id == NOTIF && Build.VERSION.SDK_INT < 33) return 2;
        return a.checkSelfPermission(perm(id)) == PackageManager.PERMISSION_GRANTED ? 0 : 1;
    }

    static String[] text(int id) {
        switch (id) {
            case 0:
                return new String[]{"Accessibility",
                    "Ultron reads what is on your screen as text and can tap, type and scroll, but only while you have asked it "
                    + "to do a task with Phone Control. It takes no screenshots for this. Screen text needed for the task is sent "
                    + "to the AI provider you set up."};
            case 1:
                return new String[]{"Display over other apps",
                    "Used to show the Stop button above other apps while Phone Control is working."};
            case 2:
                return new String[]{"Notification access",
                    "Lets Ultron read notifications only from the apps you choose (title and short text). When the Assistant is "
                    + "on, that text is sent to your AI provider to decide what matters. Text that looks like a code, password or "
                    + "card number is dropped on the phone first."};
            case 3:
                return new String[]{"Usage access",
                    "Lets Ultron see which app is in use, so Phone Control knows where it is."};
            case 4:
                return new String[]{"File access",
                    "Lets Ultron read and write files on shared storage, for example reports in the UltronAgent folder."};
            case 5:
                return new String[]{"Battery",
                    "Lets Ultron keep running the background features you switch on (reminders, Assistant, email Auto-reply)."};
            case CAL:
                return new String[]{"Calendar",
                    "Ultron only reads your events (it never changes them) to show them on the Dashboard, in the morning "
                    + "briefing and when you ask about your day. Event titles may be sent to your AI provider when you ask."};
            case MIC:
                return new String[]{"Microphone",
                    "Used for voice commands. Ultron listens only while voice features are on. Speech is turned into text by "
                    + "Android, and that text is sent to your AI provider."};
            case CONTACTS:
                return new String[]{"Contacts",
                    "Used to find the contact you name when you ask Ultron to call, and to pick your emergency contact."};
            case CALL:
                return new String[]{"Phone calls",
                    "Lets Ultron place a call to the contact you ask for or to your emergency contact."};
            default:
                return new String[]{"Notifications",
                    "Lets Ultron show reminders, alarms and background status notifications."};
        }
    }

    /** Shows what the permission is for, then runs allow only if the user taps Allow. */
    static void ask(final Activity a, final int id, final Runnable allow) {
        String[] t = text(id);
        new AlertDialog.Builder(a).setTitle(t[0])
            .setMessage(t[1] + "\n\nNothing is requested until you tap Allow. You can turn it off any time in Android settings.")
            .setPositiveButton("Allow", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    a.getSharedPreferences("ultron_consent", 0).edit().putLong("perm_" + id, System.currentTimeMillis()).apply();
                    allow.run();
                }
            }).setNegativeButton("Not now", null).show();
    }
}
