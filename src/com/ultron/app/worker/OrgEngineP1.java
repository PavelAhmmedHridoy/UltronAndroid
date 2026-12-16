package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The company at work. Owner (you) -> Ultron (manager) -> HR heads -> team leaders -> workers.
 *   Ultron splits your goal into departments. Each HR splits its department into steps (max 14).
 *   Each team leader splits its step into sections (max 6). Each worker writes one section and a tester
 *   checks it. Leaders confirm their sections, HR confirms its steps, Ultron confirms the departments
 *   and sends you the final report. The whole tree is saved, so it resumes after a stop or a restart.
 */

abstract class OrgEngineP1 {
    static volatile boolean running;

    static volatile boolean stop;

    static volatile String doing = "";

    static final int MAX_DEPTS = 5, MAX_STEPS = 14, MAX_SECTIONS = 6;

    static final long PACE_MS = 2500;

    static final String PHONE_TAG = "PHONE:";

    static final String[] LABEL = {"OWNER GOAL", "DEPARTMENT", "STEP", "SECTION"};

    static final String[] STATE = {"waiting", "working", "testing", "done", "failed"};

    static final String BASE =
        "You work inside a company. The owner is the user. The chain is: owner, Ultron (manager), HR heads of "
            + "departments, team leaders, workers. Answer in the language of the owner's goal. Plain text, no markdown symbols. ";

    static final String WORKER_SYS = BASE
        + "You are a specialist worker. Write your assigned section completely and concretely, like a part of a "
        + "professional procedure document: real details, steps, materials, settings and checks someone could follow. "
        + "No filler, no headings, at most 220 words. If a number depends on the company's own data, say what must be "
        + "measured or decided instead of inventing a statistic.";

    static final String TESTER_SYS = BASE
        + "You are the quality tester. Check the deliverable against its section brief. The first line must be exactly "
        + "PASS or FAIL. The second line is one short reason. Say FAIL only if it is off-topic, missing key parts, vague, "
        + "contradicts the brief, or presents invented hard numbers as facts.";

    static final class Stopped extends RuntimeException {
    }

    static final class Verdict {
        boolean ok = true;
        String report = "";
        final ArrayList<String> redo = new ArrayList<String>();
    }

    static void check() {
        if (stop) throw new Stopped();
    }

    static void pace(long ms) {
        long end = System.currentTimeMillis() + ms;
        try {
            while (System.currentTimeMillis() < end) {
                if (stop) throw new Stopped();
                Thread.sleep(250);
            }
        } catch (InterruptedException e) {
            throw new Stopped();
        }
    }

    // ---------- helpers ----------

    static void say(Context c, String text) {
        OrgStore.post(c, "model", text);
    }

    // ---------- talking to the AI ----------

    static String ask(Context c, String system, String prompt) throws Exception {
        long[] waits = {8000, 20000, 45000, 90000, 180000};
        int round = 0;
        int empties = 0;
        while (true) {
            check();
            try {
                OrgService.hold(c);
                String r = Api.generate(Store.key(c), Store.model(c), Api.single(prompt), system, 0.4f);
                if (r != null && r.trim().length() > 0 && !r.startsWith("(No reply")) {
                    pace(PACE_MS);
                    return r.trim();
                }
                if (++empties >= 3) {
                    throw new IllegalStateException("The AI keeps sending empty replies. Try another model in Settings.");
                }
            } catch (Api.ApiException e) {
                if (!WorkerBrain.transientCode(e.code)) throw e;
            } catch (IOException e) {
                // offline: wait and try again
            }
            long w = round < waits.length ? waits[round] : 1800000L;
            if (round == waits.length) {
                say(c, "\u23F3 The AI is busy or offline. I will retry every 30 minutes and continue by myself.");
            }
            round++;
            String keep = doing;
            doing = "Waiting " + (w / 1000) + "s for the AI (limit or connection)";
            OrgService.note(c, doing);
            pace(w);
            doing = keep;
        }
    }

    // ---------- reading replies ----------

    static String strip(String raw) {
        return raw.replace("```json", "").replace("```", "").trim();
    }

    static String clip(String s, int n) {
        return s.length() > n ? s.substring(0, n) + "..." : s;
    }

    static List<String[]> items(String raw, int max) {
        try {
            String s = strip(raw);
            JSONArray arr = null;
            if (s.startsWith("[")) {
                arr = new JSONArray(s.substring(0, s.lastIndexOf(']') + 1));
            } else {
                int a = s.indexOf('{');
                int b = s.lastIndexOf('}');
                if (a >= 0 && b > a) arr = new JSONObject(s.substring(a, b + 1)).optJSONArray("items");
            }
            if (arr == null) return null;
            ArrayList<String[]> out = new ArrayList<String[]>();
            for (int i = 0; i < arr.length() && out.size() < max; i++) {
                Object o = arr.get(i);
                String t = "";
                String b = "";
                if (o instanceof JSONObject) {
                    t = ((JSONObject) o).optString("title").trim();
                    b = ((JSONObject) o).optString("brief").trim();
                } else if (o instanceof String) {
                    t = ((String) o).trim();
                }
                if (t.isEmpty()) continue;
                out.add(new String[]{clip(t, 80), clip(b.isEmpty() ? t : b, 300)});
            }
            return out.isEmpty() ? null : out;
        } catch (Exception e) {
            return null;
        }
    }

    static List<String[]> fallback(OrgNode n) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        if (n.level == OrgNode.LEAD) {
            out.add(new String[]{"Definition", "What this step is and why it exists."});
            out.add(new String[]{"Process", "How the step is carried out, in order."});
            out.add(new String[]{"Result", "What must be true when the step is finished."});
        } else if (n.level == OrgNode.HR) {
            out.add(new String[]{n.title, n.brief});
        } else {
            out.add(new String[]{"Execution", n.brief});
        }
        return out;
    }

    static void plan(Context c, OrgNode n, String here, String me) throws Exception {
        int max;
        String sys;
        String job;
        if (n.level == OrgNode.MANAGER) {
            max = MAX_DEPTS;
            sys = BASE + "You are Ultron, the manager. You turn the owner's goal into departments.";
            job = "Split this goal into the departments that must work on it (2 to " + MAX_DEPTS
                + "). Example for launching a product: supply, production, delivery.";
        } else if (n.level == OrgNode.HR) {
            max = MAX_STEPS;
            sys = BASE + "You are the HR head of this department. You break the department's job into ordered steps, "
                + "and each step is owned by one team leader.";
            job = "Split this department's job into ordered, concrete steps (at most " + MAX_STEPS + ").";
        } else {
            max = MAX_SECTIONS;
            sys = BASE + "You are the team leader of this step. You split it into sections, and each section is "
                + "written by one worker.";
            job = "Split this step into at most " + MAX_SECTIONS + " sections. Good sections look like: definition, "
                + "main purposes, process, equipment or tools, important parameters, final result. Adapt them to this step. "
                + "If a section must be carried out on the phone itself (open an app, tap, type, search inside an app), "
                + "start its brief with PHONE: followed by the exact actions in order.";
        }
        doing = OrgNode.role(n.level) + " planning" + (me.isEmpty() ? "" : " \u00B7 " + me);
        OrgService.note(c, doing);
        String fmt = "\nReply ONLY with JSON: {\"items\":[{\"title\":\"short name\",\"brief\":\"what must be delivered\"}]}";
        List<String[]> items = null;
        for (int i = 0; i < 3 && items == null; i++) {
            items = items(ask(c, sys, here + "\n\n" + job + fmt + (i > 0 ? "\nIMPORTANT: only the JSON object." : "")), max);
        }
        if (items == null) items = fallback(n);
        for (String[] it : items) n.kids.add(new OrgNode(n.level + 1, it[0], it[1]));
        n.planned = true;
        OrgStore.save(c);
        if (n.level == OrgNode.MANAGER) {
            StringBuilder names = new StringBuilder();
            for (OrgNode k : n.kids) names.append(names.length() > 0 ? ", " : "").append(k.title);
            say(c, "\uD83D\uDCCB Plan ready. I split this into " + n.kids.size() + " departments: " + names
                + ".\nEach HR now plans the steps, team leaders split them into sections, and workers write and test "
                + "every section. I will report when each department is done.");
        } else if (n.level == OrgNode.HR) {
            say(c, "\uD83D\uDC54 HR " + n.title + " planned " + n.kids.size() + " step" + (n.kids.size() == 1 ? "" : "s") + ".");
        }
    }
}
