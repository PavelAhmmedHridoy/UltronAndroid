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

abstract class EmergencyCallActivityP1 extends Activity {
    static final int R_CONTACTS = 1, R_PHONE = 2, R_CALL = 3, R_PICK = 4;
    static final String P_CONTACTS = "android.permission.READ_CONTACTS",
        P_PHONE = "android.permission.READ_PHONE_STATE", P_CALL = "android.permission.CALL_PHONE";

    boolean has(String perm) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    void startPick() {
        String name = EmergencyCall.savedName(this);
        if (name.isEmpty()) {
            launchPicker();
            return;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Emergency contact: " + name + " (" + EmergencyCall.savedNumber(this) + ")")
            .setItems(new String[]{"Change", "Remove", "Cancel"}, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    if (which == 0) {
                        launchPicker();
                        return;
                    }
                    if (which == 1) {
                        EmergencyCall.clear(EmergencyCallActivityP1.this);
                        Toast.makeText(EmergencyCallActivityP1.this, "Emergency contact removed", Toast.LENGTH_SHORT).show();
                    }
                    finish();
                }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override
                public void onCancel(DialogInterface d) {
                    finish();
                }
            })
            .show();
    }

    void launchPicker() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), R_PICK);
        } catch (ActivityNotFoundException e) {
            fail("No contacts app was found to pick a contact from.", false);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != R_PICK) return;
        if (res != RESULT_OK || data == null || data.getData() == null) {
            finish();
            return;
        }
        Cursor cur = null;
        try {
            // the picker grants read access to the chosen contact only, so no Contacts permission is needed
            cur = getContentResolver().query(data.getData(), new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null);
            String num = cur != null && cur.moveToFirst() ? cur.getString(1) : null;
            if (num == null || num.trim().isEmpty()) {
                fail("That contact has no phone number, so it was not saved.", false);
                return;
            }
            String nm = cur.getString(0);
            EmergencyCall.save(this, nm == null ? num : nm, num);
            Toast.makeText(this, "Emergency contact set: " + EmergencyCall.savedName(this), Toast.LENGTH_LONG).show();
            finish();
        } catch (RuntimeException e) {
            fail("Could not read the chosen contact: " + e.getMessage(), false);
        } finally {
            if (cur != null) cur.close();
        }
    }

    // ---------- feedback ----------

    /** A dialog, not a toast, so the reason stays on screen until it has been read. */
    void fail(String msg, boolean offerSettings) {
        if (isFinishing()) return;
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Call not placed").setMessage(msg).setPositiveButton("OK", null)
            .setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface d) {
                    finish();
                }
            });
        if (offerSettings) {
            b.setNeutralButton("App settings", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                    } catch (RuntimeException e) {
                        // the dialog is closing anyway
                    }
                }
            });
        }
        b.show();
    }
}
