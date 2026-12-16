package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/**
 * The company at work. Owner (you) -> Ultron (manager) -> HR heads -> team leaders -> workers.
 *   Ultron splits your goal into departments. Each HR splits its department into steps (max 14).
 *   Each team leader splits its step into sections (max 6). Each worker writes one section and a tester
 *   checks it. Leaders confirm their sections, HR confirms its steps, Ultron confirms the departments
 *   and sends you the final report. The whole tree is saved, so it resumes after a stop or a restart.
 */

final class OrgEngine extends OrgEngineP1 {
    /** A worker whose section must be done on the phone itself: it hands the job to Phone Control and waits. */
    static void phoneWork(Context c, OrgNode n, String me) throws Exception {
        doing = "Worker on phone \u00B7 " + me;
        OrgService.note(c, doing);
        if (!Store.phoneControl(c) || !AgentService.running) {
            n.report = "FAIL: Phone Control is off";
            n.result = "Not done. Turn on Phone Control in Settings > Manage Apps, then resume the project.";
            n.status = OrgNode.FAILED;
            OrgStore.save(c);
            return;
        }
        int before = AgentService.tasksDone;
        AgentService.submit(n.brief.substring(PHONE_TAG.length()).trim(), false);
        n.status = OrgNode.TESTING;
        OrgStore.save(c);
        long end = System.currentTimeMillis() + 6 * 60 * 1000L;
        while (System.currentTimeMillis() < end) {
            check();
            if (AgentService.tasksDone > before && !AgentService.busy) break;
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                throw new Stopped();
            }
        }
        boolean finished = AgentService.tasksDone > before;
        String res = finished ? AgentService.lastResult : "The phone job did not finish in 6 minutes.";
        boolean ok = finished && !PageGuard.isFailure(res);
        n.result = clip(res, 600);
        n.report = ok ? "PASS (phone)" : "FAIL: " + clip(res, 160);
        n.status = ok ? OrgNode.DONE : OrgNode.FAILED;
        OrgStore.save(c);
    }

    static void work(Context c, OrgNode n, String here, String me) throws Exception {
        String feedback = n.report.startsWith("Leader feedback:") ? n.report : "";
        for (int attempt = 0; attempt < 2; attempt++) {
            check();
            n.status = OrgNode.WORKING;
            if (n.brief.startsWith(PHONE_TAG)) {
                phoneWork(c, n, me);
                return;
            }
            doing = "Worker \u00B7 " + me;
            OrgService.note(c, doing);
            String out = ask(c, WORKER_SYS, here + (feedback.isEmpty() ? "" : "\nFIX THIS FIRST: " + feedback)
                + "\n\nWrite the section now.");
            n.result = clip(out, 1800);
            n.status = OrgNode.TESTING;
            OrgStore.save(c);
            doing = "Tester \u00B7 " + me;
            OrgService.note(c, doing);
            String t = ask(c, TESTER_SYS, here + "\n\nDELIVERABLE:\n" + n.result);
            String[] lines = t.split("\n", 2);
            String first = lines[0].toUpperCase(Locale.ROOT);
            String reason = lines.length > 1 ? lines[1].trim() : "";
            if (first.contains("PASS") && !first.contains("FAIL")) {
                n.report = "PASS" + (attempt > 0 ? " (after fix)" : "");
                n.status = OrgNode.DONE;
                OrgStore.save(c);
                return;
            }
            feedback = "The tester said: " + (reason.isEmpty() ? "incomplete" : reason);
            n.report = "FAIL: " + (reason.isEmpty() ? "incomplete" : clip(reason, 200));
        }
        n.status = OrgNode.FAILED;
        OrgStore.save(c);
    }

    static String summary(OrgNode n) {
        StringBuilder s = new StringBuilder();
        for (OrgNode k : n.kids) {
            s.append("- ").append(k.title).append(" [").append(STATE[k.status]).append("]: ");
            if (k.level == OrgNode.WORKER) s.append("test ").append(k.report).append(". ").append(clip(k.result, 140));
            else s.append(clip(k.report, 200));
            s.append('\n');
        }
        return s.toString();
    }

    static Verdict verdict(String raw) {
        Verdict v = new Verdict();
        try {
            String s = strip(raw);
            int a = s.indexOf('{');
            int b = s.lastIndexOf('}');
            JSONObject o = new JSONObject(s.substring(a, b + 1));
            v.ok = o.optBoolean("ok", true);
            v.report = o.optString("report", "").trim();
            JSONArray r = o.optJSONArray("redo");
            if (r != null) for (int i = 0; i < r.length(); i++) v.redo.add(r.optString(i));
        } catch (Exception e) {
            v.report = clip(raw.trim(), 300);
        }
        if (v.report.isEmpty()) v.report = v.ok ? "Confirmed." : "Needs attention.";
        v.report = clip(v.report, 600);
        return v;
    }

    static void review(Context c, OrgNode n, String here, String me) throws Exception {
        check();
        n.status = OrgNode.TESTING;
        doing = OrgNode.role(n.level) + " confirming" + (me.isEmpty() ? " the whole project" : " \u00B7 " + me);
        OrgService.note(c, doing);
        if (n.level == OrgNode.MANAGER) {
            int total = n.leavesFinished();
            int bad = n.leavesFailed();
            n.report = clip(ask(c, BASE + "You are Ultron, the manager. You report to the owner.",
                here + "\n\nDepartments:\n" + summary(n) + "\nSections finished: " + total + ", failed testing: " + bad
                    + ".\n\nWrite the final report for the owner in under 180 words: what each department delivered, "
                    + "whether testing passed at every step, what needs attention, and the next recommended action."), 1500);
            n.status = OrgNode.DONE;
            OrgStore.save(c);
            return;
        }
        String who = n.level == OrgNode.HR
            ? "You are the HR head. Confirm that every step of your department is complete and tested."
            : "You are the team leader. Confirm that every section of your step is complete and passed testing.";
        String ask = here + "\n\nYour team reports:\n" + summary(n)
            + "\nReply ONLY with JSON: {\"ok\":true or false,\"report\":\"two short sentences confirming, or explaining the problem\","
            + "\"redo\":[titles that must be redone, only if ok is false]}";
        Verdict v = verdict(ask(c, BASE + who, ask));
        if (n.level == OrgNode.LEAD && !v.ok && n.tries == 0) {
            ArrayList<OrgNode> redo = new ArrayList<OrgNode>();
            for (OrgNode k : n.kids) {
                boolean named = false;
                for (String r : v.redo) if (r.equalsIgnoreCase(k.title)) named = true;
                if (named || k.status == OrgNode.FAILED) redo.add(k);
            }
            if (!redo.isEmpty()) {
                n.tries++;
                for (OrgNode k : redo) {
                    k.status = OrgNode.PENDING;
                    k.report = "Leader feedback: " + v.report;
                }
                for (OrgNode k : redo) run(c, k, here, me);
                v = verdict(ask(c, BASE + who, here + "\n\nYour team reports after rework:\n" + summary(n)
                    + "\nReply ONLY with JSON: {\"ok\":true or false,\"report\":\"two short sentences\",\"redo\":[]}"));
            }
        }
        n.report = v.report;
        n.status = n.leavesFailed() > 0 && n.level == OrgNode.LEAD ? OrgNode.FAILED : OrgNode.DONE;
        OrgStore.save(c);
        if (n.level == OrgNode.HR) {
            say(c, "\u2705 " + n.title + " finished: " + n.kidsFinished() + "/" + n.kids.size() + " steps confirmed.\n" + n.report);
            WorkerNotify.post(c, 7451, n.title + " finished", clip(n.report, 160));
        }
    }

    // ---------- the tree walk ----------

    static void run(Context c, OrgNode n, String ctx, String trail) throws Exception {
        check();
        if (n.finished()) return;
        String me = n.level == OrgNode.MANAGER ? "" : (trail.isEmpty() ? n.title : trail + " > " + n.title);
        String own = LABEL[n.level] + ": " + n.title
            + (n.brief.isEmpty() || n.brief.equals(n.title) ? "" : " - " + n.brief);
        String here = ctx.isEmpty() ? own : ctx + "\n" + own;
        if (n.level == OrgNode.WORKER) {
            work(c, n, here, me);
            return;
        }
        n.status = OrgNode.WORKING;
        if (!n.planned) plan(c, n, here, me);
        for (OrgNode k : new ArrayList<OrgNode>(n.kids)) run(c, k, here, me);
        review(c, n, here, me);
    }

    // ---------- entry ----------

    /** Blocking. Runs on the service thread until the project is finished, paused, or hits a hard error. */
    static void runProject(Context c) {
        if (running) return;
        running = true;
        stop = false;
        try {
            if (Store.key(c).isEmpty()) {
                throw new IllegalStateException("No AI key connected. Add it in Settings > API & Connection.");
            }
            OrgNode root = OrgStore.root(c);
            if (root == null) return;
            run(c, root, "", "");
            String path = OrgStore.exportMarkdown(c);
            int bad = root.leavesFailed();
            String msg = "\uD83D\uDCCA Final report\n\n" + root.report
                + (bad > 0 ? "\n\n" + bad + " section(s) did not pass testing and need attention." : "")
                + (path.isEmpty() ? "" : "\n\nFull document with every section and test result:\n" + path);
            say(c, msg);
            WorkerNotify.post(c, 7450, "Project finished", clip(root.report, 200));
        } catch (Stopped s) {
            say(c, "\u23F8 Paused. Say \"resume\" and I will continue where we stopped.");
        } catch (Throwable t) {
            OrgStore.setPaused(c, true);
            WorkerLog.err(c, "company run", t);
            String m = t.getMessage();
            say(c, "\u26A0\uFE0F I had to stop: " + (m == null || m.isEmpty() ? "unknown error" : m)
                + "\nFix it, then say \"resume\".");
        } finally {
            running = false;
            doing = "";
        }
    }

    /** A short readable status, used when you say "status". */
    static String statusText(Context c) {
        OrgNode r = OrgStore.root(c);
        if (r == null) return "No project yet. Tell me a goal and I will run it with my team.";
        String state = r.status == OrgNode.DONE ? "finished" : running ? "working" : OrgStore.paused(c) ? "paused" : "waiting";
        StringBuilder s = new StringBuilder("Project: " + r.title + "\nState: " + state);
        s.append("\nSections tested: ").append(r.leavesFinished()).append(" of about ").append(r.estLeaves());
        for (OrgNode d : r.kids) {
            s.append("\n\u2022 ").append(d.title).append(": ");
            if (d.planned) s.append(d.kidsFinished()).append("/").append(d.kids.size()).append(" steps");
            else s.append("planning");
        }
        if (running && !doing.isEmpty()) s.append("\nNow: ").append(doing);
        return s.toString();
    }

    OrgEngine() {
    }
}
