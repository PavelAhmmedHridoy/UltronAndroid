package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Mails written but NOT sent yet. Kept in prefs "ultron_email_send" (key "drafts"). A draft is only sent by "email send N". */
final class EmailDrafts {
    static final int KEEP = 20;

    static final class Draft {
        long id;
        String to = "", subject = "", body = "", irt = "", refs = "";
        long at;
    }

    private EmailDrafts() {
    }

    static synchronized ArrayList<Draft> list(Context c) {
        ArrayList<Draft> out = new ArrayList<Draft>();
        try {
            JSONArray a = new JSONArray(EmailSend.p(c).getString("drafts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Draft d = new Draft();
                d.id = o.optLong("id");
                d.to = o.optString("to");
                d.subject = o.optString("s");
                d.body = o.optString("b");
                d.irt = o.optString("irt");
                d.refs = o.optString("refs");
                d.at = o.optLong("at");
                out.add(d);
            }
        } catch (Exception e) {
            // empty
        }
        return out;
    }

    static Draft get(Context c, long id) {
        for (Draft d : list(c)) if (d.id == id) return d;
        return null;
    }

    static synchronized Draft add(Context c, String to, String subject, String body, String irt, String refs) {
        ArrayList<Draft> all = list(c);
        Draft d = new Draft();
        d.id = EmailSend.p(c).getLong("next_id", 1);
        d.to = to;
        d.subject = subject;
        d.body = body;
        d.irt = irt == null ? "" : irt;
        d.refs = refs == null ? "" : refs;
        d.at = System.currentTimeMillis();
        all.add(d);
        while (all.size() > KEEP) all.remove(0);
        EmailSend.p(c).edit().putLong("next_id", d.id + 1).apply();
        save(c, all);
        return d;
    }

    static synchronized void remove(Context c, long id) {
        ArrayList<Draft> all = list(c);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id == id) {
                all.remove(i);
                break;
            }
        }
        save(c, all);
    }

    /** Called by "Disconnect": drafts hold private text. */
    static synchronized void clearAll(Context c) {
        EmailSend.p(c).edit().remove("drafts").apply();
    }

    private static void save(Context c, ArrayList<Draft> all) {
        try {
            JSONArray a = new JSONArray();
            for (Draft d : all) {
                a.put(new JSONObject().put("id", d.id).put("to", d.to).put("s", d.subject).put("b", d.body)
                    .put("irt", d.irt).put("refs", d.refs).put("at", d.at));
            }
            EmailSend.p(c).edit().putString("drafts", a.toString()).apply();
        } catch (Exception e) {
            // keep the old copy
        }
    }

    /** What the owner sees in chat before deciding. */
    static String preview(Context c, Draft d) {
        StringBuilder sb = new StringBuilder("\u2709\uFE0F Draft #").append(d.id).append(" (NOT sent)\n");
        sb.append("To: ").append(d.to).append("\nSubject: ").append(d.subject).append("\n\n").append(d.body).append("\n\n");
        if (!EmailSend.sendOn(c)) sb.append("Sending is OFF. Turn it on in Settings > Email first.\n");
        sb.append("To send it, type exactly: email send ").append(d.id).append("\n");
        sb.append("To throw it away: email discard ").append(d.id);
        return sb.toString();
    }
}
