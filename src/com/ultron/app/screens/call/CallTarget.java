package com.ultron.app;

import android.content.Context;
import android.database.Cursor;
import android.os.Build;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Who to call and on which SIM: name matching, numbers, "by SIM 1", the (S1)/(S2) tag, and the contact search. */
final class CallTarget {
    /** The answer of {@link #find}: one contact, or the sentence that says why not. */
    static final class Hit {
        String name = "", number = "", problem;
    }

    private static final class Row {
        String name, number;
        int score, pref;
    }

    private static final List<String> WORDS = Arrays.asList("zero one two three four five six seven eight nine ten".split(" "));
    private static final Pattern TAG = Pattern.compile("\\(\\s*[sS]\\s*([12])\\s*\\)");
    private static final Pattern SAID = Pattern.compile(
        "(?i)\\b(?:(?:by|on|using|with|from|via|through|in)\\s+)?sim\\s*(1|2|one|two|first|second)\\b");
    private static final String SERVICE = ",911,112,999,000,110,119,100,101,102,108,";

    private CallTarget() {
    }

    // ---------- names ----------

    /** Lower case words of letters and digits; spoken number words become digits. */
    static String[] words(String s) {
        String n = s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        String[] t = n.isEmpty() ? new String[0] : n.split(" ");
        for (int i = 0; i < t.length; i++) {
            int k = WORDS.indexOf(t[i]);
            if (k >= 0) t[i] = String.valueOf(k);
        }
        return t;
    }

    /** 3 same name, 2 every spoken word is a word of the name ("S 1" finds "S1"), 1 part of the name, 0 no match. */
    static int score(String contact, String wanted) {
        String[] c = words(contact), w = words(wanted);
        if (c.length == 0 || w.length == 0) return 0;
        String ck = TextUtils.join("", c), wk = TextUtils.join("", w);
        if (ck.equals(wk)) return 3;
        if (Arrays.asList(c).containsAll(Arrays.asList(w))) return 2;
        for (int i = 0; i < c.length; i++) {
            String acc = "";
            for (int j = i; j < c.length && acc.length() <= wk.length(); j++) {
                acc += c[j];
                if (acc.equals(wk)) return 2;
            }
        }
        return wk.length() >= 3 && ck.contains(wk) ? 1 : 0;
    }

    // ---------- numbers ----------

    /** A typed or spoken phone number as digits ("+1 (555) 123-4567" gives "+15551234567"), or null. */
    static String number(String who) {
        if (who == null) return null;
        String t = who.trim();
        if (t.matches("[+0-9*#()\\-.\\s]+")) {
            String d = t.replaceAll("[^+0-9*#]", "");
            int n = d.replaceAll("[^0-9]", "").length();
            return n >= 3 && n <= 17 ? d : null;
        }
        StringBuilder b = new StringBuilder();
        for (String x : words(t)) {
            if (!x.matches("[0-9]+")) return null;
            b.append(x);
        }
        return b.length() >= 5 ? b.toString() : null;
    }

    /** Emergency-service numbers open the dialer instead of being dialed by a voice command. */
    static boolean isService(String number) {
        return SERVICE.contains("," + number.replaceAll("[^0-9]", "") + ",");
    }

    private static String last9(String n) {
        return n.replaceAll("[^0-9]", "").replaceAll("^.*(.{9})$", "$1");
    }

    // ---------- SIM ----------

    /** The SIM the user said: "Ammu by SIM 1" gives 1, nothing said gives 0. */
    static int sim(String who) {
        Matcher m = SAID.matcher(who);
        if (!m.find()) return 0;
        String s = m.group(1).toLowerCase(Locale.ROOT);
        return s.equals("1") || s.equals("one") || s.equals("first") ? 1 : 2;
    }

    static String withoutSim(String who) {
        return SAID.matcher(who).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    /** The SIM in a contact name like "Ammu(S1)", or 0. */
    static int tag(String name) {
        Matcher m = TAG.matcher(name == null ? "" : name);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** The calling account of SIM slot 1 or 2, or null (the default SIM is used then). Needs the Phone permission. */
    static PhoneAccountHandle handle(Context c, int slot) {
        if (Build.VERSION.SDK_INT < 23) return null;
        try {
            List<PhoneAccountHandle> hs = ((TelecomManager) c.getSystemService(Context.TELECOM_SERVICE)).getCallCapablePhoneAccounts();
            try {
                List<SubscriptionInfo> subs = ((SubscriptionManager) c.getSystemService(
                    Context.TELEPHONY_SUBSCRIPTION_SERVICE)).getActiveSubscriptionInfoList();
                for (int i = 0; subs != null && i < subs.size(); i++) {
                    SubscriptionInfo s = subs.get(i);
                    if (s.getSimSlotIndex() != slot - 1) continue;
                    for (PhoneAccountHandle h : hs) {
                        if ((s.getIccId() != null && s.getIccId().equals(h.getId()))
                            || String.valueOf(s.getSubscriptionId()).equals(h.getId())) return h;
                    }
                }
            } catch (RuntimeException ignored) {
                // fall back to the order of the accounts
            }
            return slot <= hs.size() ? hs.get(slot - 1) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---------- contact search ----------

    /**
     * Finds one contact among ALL contacts. The best name match wins; with a SIM said, the contact tagged with
     * that SIM wins; the same person saved twice (same last 9 digits) counts once. Needs Contacts access.
     */
    static Hit find(Context c, String wanted, int sim) {
        Hit r = new Hit();
        Map<Long, Row> all = new LinkedHashMap<Long, Row>();
        int best = 0;
        Cursor cur = c.getContentResolver().query(Phone.CONTENT_URI, new String[]{Phone.CONTACT_ID,
            Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.IS_PRIMARY}, null, null, null);
        try {
            while (cur != null && cur.moveToNext()) {
                int sc = score(cur.getString(1), wanted);
                String num = cur.getString(2);
                if (sc == 0 || num == null || num.trim().isEmpty()) continue;
                int pref = (cur.getInt(4) != 0 ? 4 : 0) + (cur.getInt(3) == Phone.TYPE_MOBILE ? 2 : 0);
                Row old = all.get(cur.getLong(0));
                if (old == null || pref > old.pref) {
                    Row x = new Row();
                    x.name = cur.getString(1);
                    x.number = num;
                    x.score = sc;
                    x.pref = pref;
                    all.put(cur.getLong(0), x);
                }
                best = Math.max(best, sc);
            }
        } finally {
            if (cur != null) cur.close();
        }
        if (best == 0) {
            r.problem = "No contact with a phone number matches \"" + wanted
                + "\". Say the name as saved in your contacts, or say the phone number.";
            return r;
        }
        List<Row> top = new ArrayList<Row>(), tagged = new ArrayList<Row>();
        for (Row x : all.values()) {
            if (x.score != best) continue;
            top.add(x);
            if (sim > 0 && tag(x.name) == sim) tagged.add(x);
        }
        if (!tagged.isEmpty()) top = tagged;
        StringBuilder sb = new StringBuilder();
        boolean same = true;
        for (int i = 0; i < top.size(); i++) {
            same &= last9(top.get(i).number).equals(last9(top.get(0).number));
            if (i < 4) sb.append(i > 0 ? ", " : "").append(top.get(i).name);
        }
        if (!same) {
            r.problem = "Several contacts match \"" + wanted + "\": " + sb + (top.size() > 4 ? ", ..." : "")
                + ". Nothing was called. Say the full name.";
            return r;
        }
        r.name = top.get(0).name;
        r.number = top.get(0).number;
        return r;
    }
}
