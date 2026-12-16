package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lets chat and voice manage the assistant in plain language: "remember that my sister is Sara",
 * "every weekday at 7:30 tell me what to focus on", "stop the Sunday routine". These tools only change
 * Ultron's own memory and routines; they cannot operate the phone, so they need no confirmation.
 */
final class AssistantTools {
    static final String REMEMBER = "remember";
    static final String FORGET = "forget";
    static final String CREATE_ROUTINE = "create_routine";
    static final String DELETE_ROUTINE = "delete_routine";

    private AssistantTools() {
    }

    private static JSONObject str(String desc) throws Exception {
        return new JSONObject().put("type", "STRING").put("description", desc);
    }

    private static JSONObject decl(String name, String desc, JSONObject props, String... required) throws Exception {
        JSONArray req = new JSONArray();
        for (String r : required) req.put(r);
        return new JSONObject().put("name", name).put("description", desc)
            .put("parameters", new JSONObject().put("type", "OBJECT").put("properties", props).put("required", req));
    }

    /** Adds the assistant tools to a function-declaration list. */
    static void addDecls(JSONArray d) throws Exception {
        d.put(decl(REMEMBER, "Save one short lasting fact about the owner or their life (a person, a habit, a "
            + "preference, a routine). Call when the owner says remember, or clearly shares something worth keeping. "
            + "Never for passwords, codes or card numbers.",
            new JSONObject().put("fact", str("one short sentence, third person is fine")), "fact"));
        d.put(decl(FORGET, "Delete saved facts that contain the given text. Call when the owner asks to forget something.",
            new JSONObject().put("match", str("a word or phrase from the fact to delete")), "match"));
        d.put(decl(CREATE_ROUTINE, "Create a recurring routine that runs at the same time every day or on chosen days. "
            + "kind ask = Ultron answers the prompt as a notification; brief = the morning briefing; phone = Ultron "
            + "operates the phone (needs Phone Control). Call only when the owner asks for something recurring.",
            new JSONObject()
                .put("name", str("short name"))
                .put("what", str("what to do or answer each time; for brief this can be empty"))
                .put("time", str("24-hour HH:mm, for example 07:30"))
                .put("days", str("daily, weekdays, weekends, or a list such as mon, wed, fri"))
                .put("kind", str("ask, brief or phone")),
            "name", "time", "kind"));
        d.put(decl(DELETE_ROUTINE, "Delete a routine by name. Call when the owner asks to stop or remove a routine.",
            new JSONObject().put("name", str("name or part of the name")), "name"));
    }

    /** System-prompt text, added wherever these tools are offered. */
    static String rules() {
        return "\n\nYOU ARE THE OWNER'S ALWAYS-ON ASSISTANT. When they ask you to remember or forget something, or to do "
            + "something every day or on certain days, use the matching function (remember, forget, create_routine, "
            + "delete_routine) and confirm in one short sentence. Never claim to have saved or scheduled anything "
            + "without calling the function. Never schedule payments, purchases, deletions or anything with "
            + "passwords. Current local date and time: " + TaskAI.now() + ".";
    }

    /** Runs the call if it is one of ours. Returns a short confirmation, or null when the name is not ours. */
    static String handle(Context c, JSONObject fc) {
        if (fc == null) return null;
        String name = fc.optString("name");
        JSONObject a = fc.optJSONObject("args");
        if (a == null) a = new JSONObject();
        try {
            if (REMEMBER.equals(name)) {
                String err = Memory.add(c, a.optString("fact"));
                if (err != null) return err;
                ActivityLog.add(c, "memory", "Remembered: " + a.optString("fact"));
                return "Remembered.";
            }
            if (FORGET.equals(name)) {
                int n = Memory.forget(c, a.optString("match"));
                if (n > 0) ActivityLog.add(c, "memory", "Forgot " + n + " item(s) about \u201C" + a.optString("match") + "\u201D");
                return n == 0 ? "I had nothing saved about that." : "Forgotten.";
            }
            if (CREATE_ROUTINE.equals(name)) return createRoutine(c, a);
            if (DELETE_ROUTINE.equals(name)) {
                Routines.Routine r = Routines.findByName(c, a.optString("name"));
                if (r == null) return "I found no routine with that name.";
                if (r.id == Routines.BRIEF_ID) Routines.setBriefing(c, false, r.minutes);
                else Routines.delete(c, r.id);
                ActivityLog.add(c, "routine", "Removed routine: " + r.name);
                return "Routine removed.";
            }
        } catch (Exception e) {
            return "That did not work: " + e.getMessage();
        }
        return null;
    }

    private static String createRoutine(Context c, JSONObject a) {
        String kind = a.optString("kind", "ask").trim().toLowerCase(java.util.Locale.ROOT);
        int min = Routines.parseTime(a.optString("time"));
        if (min < 0) return "I did not understand the time. Say it like 07:30.";
        int days = Routines.parseDays(a.optString("days"));
        if ("brief".equals(kind)) {
            Routines.setBriefing(c, true, min);
            if (!AssistantPrefs.on(c)) return "Briefing set for " + AssistantPrefs.hhmm(min)
                + ", but you must switch on duty mode in Settings, Assistant, for it to run.";
            ActivityLog.add(c, "routine", "Morning briefing at " + AssistantPrefs.hhmm(min));
            return "Briefing set for " + AssistantPrefs.hhmm(min) + ".";
        }
        String what = a.optString("what").trim();
        if (what.length() == 0) return "What should I do each time?";
        if (!"ask".equals(kind) && !"phone".equals(kind)) return "A routine is either ask, brief or phone.";
        if ("phone".equals(kind) && !Approvals.allowed(what)) {
            return "I will not schedule payments, deletions, calls or anything involving passwords or codes.";
        }
        Routines.Routine r = new Routines.Routine();
        r.id = System.currentTimeMillis();
        String nm = a.optString("name").trim();
        r.name = nm.length() == 0 ? what : nm;
        r.prompt = what;
        r.kind = kind;
        r.minutes = min;
        r.days = days;
        Routines.put(c, r);
        ActivityLog.add(c, "routine", "New routine \u201C" + r.name + "\u201D at " + AssistantPrefs.hhmm(min)
            + ", " + Routines.describeDays(days));
        String tail = AssistantPrefs.on(c) ? "" : " Switch on duty mode in Settings, Assistant, so it can run.";
        if ("phone".equals(kind) && !AgentService.running) tail += " Phone Control is off right now.";
        return "Routine set for " + AssistantPrefs.hhmm(min) + ", " + Routines.describeDays(days) + "." + tail;
    }
}
