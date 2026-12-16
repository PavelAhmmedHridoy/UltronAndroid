package com.ultron.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.PhoneNumberUtils;
import android.widget.Toast;

/**
 * Invisible helper that has a screen for the permission prompts and the call itself, whichever part of Ultron asked.
 * MODE_CALL: find the number (typed number, emergency contact, or any contact by name), then call, on the SIM that
 * was said or that the contact is tagged with. If a direct call is not possible the dialer opens with the number
 * filled in. Every failure ends in a dialog that says what happened.
 * MODE_PICK: choose, change or remove the emergency contact with Android's own picker (no permission needed).
 */
public class EmergencyCallActivity extends EmergencyCallActivityP1 {
    static final String EXTRA_MODE = "mode", EXTRA_NAME = "name", EXTRA_SIM = "sim";
    static final int MODE_CALL = 0, MODE_PICK = 1;

    private String wanted = "", number = "", label = "";
    private int sim;
    private boolean askedPhone;

    /** Opens the emergency contact picker (used by Manage Apps). */
    static void pick(Context c) {
        Intent i = new Intent(c, EmergencyCallActivity.class).putExtra(EXTRA_MODE, MODE_PICK);
        if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { // recreated by the system: the original request is gone
            finish();
            return;
        }
        Intent in = getIntent();
        if (in.getIntExtra(EXTRA_MODE, MODE_CALL) == MODE_PICK) {
            startPick();
            return;
        }
        String w = in.getStringExtra(EXTRA_NAME);
        wanted = w == null ? "" : w.trim();
        sim = in.getIntExtra(EXTRA_SIM, 0);
        resolve();
    }

    private void resolve() {
        String typed = CallTarget.number(wanted);
        if (typed != null) { // a number was given: call it, no contacts needed
            number = typed;
            dial();
        } else if (wanted.isEmpty()) {
            fail("Who should I call? Say a contact name or a phone number.", false);
        } else if (EmergencyCall.isEmergency(wanted)) {
            useSaved();
        } else if (has(P_CONTACTS)) {
            lookup();
        } else if (EmergencyCall.matchesSaved(this, wanted)) {
            useSaved();
        } else {
            requestPermissions(new String[]{P_CONTACTS}, R_CONTACTS);
        }
    }

    private void useSaved() {
        number = EmergencyCall.savedNumber(this);
        label = EmergencyCall.savedName(this);
        if (number.isEmpty()) fail("No emergency contact is set. You can still call any contact by name or number.", false);
        else dial();
    }

    private void lookup() {
        CallTarget.Hit h;
        try {
            h = CallTarget.find(this, wanted, sim);
        } catch (SecurityException e) {
            fail("Android did not allow reading your contacts. Allow Contacts for Ultron in the app settings.", true);
            return;
        } catch (RuntimeException e) {
            fail("Could not read your contacts: " + e.getMessage(), false);
            return;
        }
        if (h.problem != null) {
            fail(h.problem, false);
            return;
        }
        number = h.number;
        label = h.name;
        if (sim == 0) sim = CallTarget.tag(h.name);
        dial();
    }

    private void dial() {
        number = PhoneNumberUtils.stripSeparators(number);
        if (number == null || number.isEmpty()) {
            fail("The contact has no usable phone number.", false);
        } else if (CallTarget.isService(number)) {
            openDialer("Emergency service numbers open the dialer with " + number + " filled in. Tap call to place it.");
        } else if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            openDialer("This device cannot place calls itself, so the dialer opened with the number.");
        } else if (sim > 0 && !askedPhone && !has(P_PHONE)) {
            askedPhone = true; // needed once, to find the SIM
            requestPermissions(new String[]{P_PHONE}, R_PHONE);
        } else if (!has(P_CALL)) {
            requestPermissions(new String[]{P_CALL}, R_CALL);
        } else {
            try {
                Toast.makeText(this, "Calling " + (label.isEmpty() ? number : label) + "\u2026", Toast.LENGTH_SHORT).show();
                startActivity(call());
                finish();
            } catch (SecurityException e) {
                openDialer("Android did not allow a direct call, so the dialer opened with the number. Tap call to place it.");
            } catch (ActivityNotFoundException e) {
                openDialer("No calling app handled the call, so the dialer opened with the number.");
            }
        }
    }

    /** The call itself, on the chosen SIM when there is one. */
    private Intent call() {
        Intent i = new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null));
        if (sim > 0) {
            PhoneAccountHandle h = CallTarget.handle(this, sim);
            if (h != null) i.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, h);
            else Toast.makeText(this, "SIM " + sim + " was not found, using the default SIM", Toast.LENGTH_LONG).show();
        }
        return i;
    }

    /** Fallback: the dialer with the number filled in. The user taps call. */
    private void openDialer(String why) {
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)));
            Toast.makeText(this, why, Toast.LENGTH_LONG).show();
            finish();
        } catch (RuntimeException e) {
            fail(why + " No dialer app could be opened either. The number is " + number + ".", false);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        boolean ok = res != null && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        if (req == R_PHONE) {
            dial(); // with or without it: no SIM found means the default SIM
        } else if (req == R_CALL) {
            if (ok) dial();
            else openDialer("Calling permission was refused, so the dialer opened with "
                + (label.isEmpty() ? "the number" : label + "\u2019s number") + ". Tap call to place it.");
        } else if (req == R_CONTACTS) {
            if (ok) lookup();
            else if (EmergencyCall.matchesSaved(this, wanted)) useSaved();
            else fail("Contacts permission was refused, so Ultron cannot look up \"" + wanted
                + "\". Allow Contacts in the app settings, or say the phone number.", true);
        }
    }
}
