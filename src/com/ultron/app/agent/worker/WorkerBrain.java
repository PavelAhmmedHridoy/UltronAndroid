package com.ultron.app;

import android.content.Context;

import java.io.IOException;
import java.util.Date;
import java.util.Locale;

/** Child component: asks the AI what a job's result is and whether the user should be alerted. */
final class WorkerBrain {
    static final class Verdict {
        boolean notify;
        String text = "";
    }

    private static final String SYSTEM =
        "You are Ultron's background worker, running on the user's phone while they are away. "
            + "You cannot click, send, buy, delete or call anything. You only read what you are given and write a short report. "
            + "Reply in plain text without markdown. The FIRST line must be exactly NOTIFY: YES or NOTIFY: NO. "
            + "From line 2 write the report in under 400 characters, in the language of the job. "
            + "Never invent facts that are not in the page text. If the page text is missing or unreadable, say so.";

    private WorkerBrain() {
    }

    static Verdict think(Context c, WorkerJob j, WorkerWeb.Page page) throws Exception {
        StringBuilder p = new StringBuilder();
        p.append("JOB: ").append(j.task).append('\n');
        p.append("ALERT RULE: ").append(j.important
            ? "NOTIFY: YES only if something matters to this job or changed in a way the user would want to know, otherwise NOTIFY: NO."
            : "Always NOTIFY: YES and report.").append('\n');
        p.append("NOW: ").append(new Date()).append('\n');
        if (page != null) {
            p.append("PAGE: ").append(j.url).append('\n');
            if (!j.lastText.isEmpty()) {
                p.append("PAGE TEXT AT THE PREVIOUS CHECK (may be cut):\n").append(j.lastText).append('\n');
            }
            p.append("PAGE TEXT NOW:\n").append(page.text).append('\n');
        } else if (!j.lastResult.isEmpty()) {
            p.append("YOUR PREVIOUS REPORT (do not repeat it if nothing is new): ").append(j.lastResult).append('\n');
        }
        return parse(ask(c, p.toString()), j.important);
    }

    private static String ask(Context c, String prompt) throws Exception {
        if (Store.key(c).isEmpty()) {
            throw new IllegalStateException("No AI key connected. Add it in Settings > API & Connection.");
        }
        long[] wait = {0, 4000, 12000};
        Exception last = new IOException("no answer");
        for (int i = 0; i < wait.length; i++) {
            if (wait[i] > 0) Thread.sleep(wait[i]);
            try {
                String r = Api.generate(Store.key(c), Store.model(c), Api.single(prompt), SYSTEM, 0.3f);
                if (r != null && r.trim().length() > 0) return r.trim();
                last = new IOException("The AI sent an empty reply");
            } catch (Api.ApiException e) {
                last = e;
                if (!transientCode(e.code)) throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    static boolean transientCode(int code) {
        return code == 408 || code == 429 || code >= 500;
    }

    static Verdict parse(String raw, boolean important) {
        Verdict v = new Verdict();
        String[] lines = raw.split("\n", 2);
        String first = lines[0].trim().toUpperCase(Locale.ROOT);
        boolean flag = first.startsWith("NOTIFY");
        v.notify = !important || !flag || first.contains("YES");
        String body = flag ? (lines.length > 1 ? lines[1] : "") : raw;
        body = body.replace("**", "").replace("__", "").replaceAll("(?m)^#+\\s*", "").trim();
        if (body.length() > 600) body = body.substring(0, 600) + "...";
        if (body.isEmpty()) body = v.notify ? "(no details)" : "Nothing new";
        v.text = body;
        return v;
    }
}
