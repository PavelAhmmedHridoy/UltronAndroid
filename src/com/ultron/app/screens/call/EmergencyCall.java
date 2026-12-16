package com.ultron.app;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Calling by voice or chat. The AI gets one tool, call_contact: any contact saved on the phone (by name, with an
 * optional SIM), or any phone number. The saved "emergency contact" is only used when the user says emergency or
 * SOS. {@link EmergencyCallActivity} places the call.
 */
final class EmergencyCall {
    static final String NAME = "call_contact";

    private EmergencyCall() {
    }

    // ---------- what the AI is told ----------

    static JSONObject decl() throws Exception {
        JSONObject props = new JSONObject().put("name", new JSONObject().put("type", "STRING")
            .put("description", "who to call: the contact name exactly as the user said it, tag and SIM included "
                + "(for example Mom, John Smith, Ammu(S1), Ammu sim 2), OR a phone number as digits. "
                + "Use the word emergency ONLY if the user says emergency or SOS."));
        return new JSONObject().put("name", NAME)
            .put("description", "Place a phone call to any contact saved on the phone, or to any number. Call ONLY when "
                + "the user clearly asks to call or phone someone (call mom, call Ammu by SIM 1, call 555 1234). "
                + "Never call it for questions about calling, or when the user only mentions a person.")
            .put("parameters", new JSONObject().put("type", "OBJECT").put("properties", props));
    }

    static String rules() {
        return "\n\nCALLING: When the user asks you to call or phone someone, CALL the call_contact function with the "
            + "whole name as the user said it (call Ammu(S1) is Ammu(S1), never just S1), or with the digits if they gave "
            + "a number, and add one short sentence. If they name a SIM (by SIM 1, on SIM 2) keep it in the name "
            + "(Ammu sim 1); a contact saved as Ammu(S1) is called on SIM 1 by itself. Never ask for a contact's "
            + "number and never ask to set an emergency contact: Ultron finds the contact itself. Use \"emergency\" "
            + "only if the user says emergency or SOS. Never claim the call connected: Android places it and any "
            + "problem is shown on screen.";
    }

    // ---------- the optional saved emergency contact ----------

    static String savedName(Context c) {
        return Store.p(c).getString("emergency_name", "");
    }

    static String savedNumber(Context c) {
        return Store.p(c).getString("emergency_number", "");
    }

    static void save(Context c, String name, String number) {
        Store.p(c).edit().putString("emergency_name", name).putString("emergency_number", number).apply();
    }

    static void clear(Context c) {
        Store.p(c).edit().remove("emergency_name").remove("emergency_number").apply();
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Only when the user really says it: "emergency", "my emergency contact", "sos". */
    static boolean isEmergency(String who) {
        String n = norm(who);
        return n.contains("emergency") || n.equals("sos") || n.equals("ice");
    }

    /** True if the spoken name is the saved emergency contact (full name, or its first name). */
    static boolean matchesSaved(Context c, String who) {
        String saved = norm(savedName(c)), w = norm(who);
        return !saved.isEmpty() && !w.isEmpty() && (saved.equals(w) || (w.indexOf(' ') < 0 && saved.startsWith(w + " ")));
    }

    // ---------- placing the call ----------

    /** Starts the call flow and returns one short sentence for the chat or voice reply. Safe from any thread. */
    static String place(Context c, String who) {
        Context app = c.getApplicationContext();
        String w = who == null ? "" : who.trim();
        int sim = CallTarget.sim(w);
        if (sim > 0) w = CallTarget.withoutSim(w);
        String num = CallTarget.number(w);
        boolean emergency = num == null && isEmergency(w);
        String m = w.isEmpty() ? "Who should I call? Say a contact name or a phone number."
            : emergency && savedNumber(app).isEmpty() ? "No emergency contact is set. You can still call any contact by name or number."
            : null;
        if (m == null) {
            try {
                app.startActivity(new Intent(app, EmergencyCallActivity.class)
                    .putExtra(EmergencyCallActivity.EXTRA_MODE, EmergencyCallActivity.MODE_CALL)
                    .putExtra(EmergencyCallActivity.EXTRA_NAME, w)
                    .putExtra(EmergencyCallActivity.EXTRA_SIM, sim)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                m = "Could not start the call: " + e.getMessage();
            }
        }
        if (m != null) {
            toast(app, m);
            return m;
        }
        String label = num != null ? num : emergency ? savedName(app) : w;
        return "Calling " + (label.isEmpty() ? "your emergency contact" : label) + ".";
    }

    private static void toast(final Context c, final String s) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(c, s, Toast.LENGTH_LONG).show();
            }
        });
    }
}
