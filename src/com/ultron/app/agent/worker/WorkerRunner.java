package com.ultron.app;

import android.content.Context;

import java.io.IOException;

/** Child component: runs jobs one by one. One bad job can never stop the others. */
final class WorkerRunner {
    private static final int PAUSE_AFTER_FAILS = 5;

    private WorkerRunner() {
    }

    /** onlyId 0 runs every job that is due; otherwise just that job, right now. */
    static void runDue(Context c, long onlyId) {
        if (onlyId == 0) {
            try {
                EmailAuto.tick(c); // auto-reply: check the inbox, answer what needs it
            } catch (Throwable t) {
                WorkerLog.err(c, "email auto", t);
            }
        }
        long now = System.currentTimeMillis();
        for (WorkerJob j : WorkerStore.all(c)) {
            boolean pick = onlyId != 0 ? j.id == onlyId : j.due(now);
            if (!pick) continue;
            if (!WorkerStore.enabled(c)) return;
            WorkerService.working = j.title;
            WorkerService.update(c, "Working: " + j.title);
            try {
                runOne(c, j);
            } finally {
                WorkerService.working = "";
            }
        }
    }

    private static void runOne(Context c, WorkerJob j) {
        long t0 = System.currentTimeMillis();
        WorkerJob r = new WorkerJob();
        r.id = j.id;
        r.lastRun = t0;
        r.runs = j.runs + 1;
        r.fails = j.fails;
        r.lastHash = j.lastHash;
        r.lastText = j.lastText;
        r.lastResult = j.lastResult;
        WorkerLog.info(c, "run: " + j.title);
        try {
            WorkerWeb.Page page = null;
            if (!j.url.isEmpty()) {
                page = WorkerWeb.fetch(j.url);
                if (page.text.length() < 20) {
                    throw new IllegalStateException("The page has almost no readable text (needs login or JavaScript?)");
                }
                if (j.important && !j.lastHash.isEmpty() && page.hash.equals(j.lastHash)) {
                    r.lastResult = "No change";
                    r.lastError = "";
                    r.fails = 0;
                    WorkerStore.record(c, r, false);
                    WorkerLog.info(c, j.title + ": page unchanged, AI not used");
                    return;
                }
            }
            if (!WorkerStore.takeAiSlot(c)) {
                r.runs = j.runs;
                r.lastError = "Skipped: hourly AI limit (" + WorkerStore.AI_PER_HOUR + ") reached";
                WorkerStore.record(c, r, false);
                WorkerLog.warn(c, j.title + ": " + r.lastError);
                return;
            }
            WorkerBrain.Verdict v = WorkerBrain.think(c, j, page);
            r.lastResult = v.text;
            r.lastError = "";
            r.fails = 0;
            if (page != null) {
                r.lastHash = page.hash;
                r.lastText = page.text.length() > 3000 ? page.text.substring(0, 3000) : page.text;
            }
            WorkerStore.record(c, r, false);
            if (v.notify) WorkerNotify.post(c, 7000 + (int) (j.id % 900), j.title, v.text);
            WorkerLog.info(c, j.title + ": " + (v.notify ? "alert sent" : "nothing important"));
        } catch (Throwable t) {
            boolean soft = t instanceof IOException
                || (t instanceof Api.ApiException && WorkerBrain.transientCode(((Api.ApiException) t).code));
            r.runs = j.runs;
            r.lastError = clip(String.valueOf(t.getMessage()), 160);
            boolean pause = false;
            if (soft) {
                r.lastError = "Offline or busy, trying again soon (" + r.lastError + ")";
                r.lastRun = t0 - j.everyMin * 60000L + 5 * 60000L; // retry in 5 minutes
            } else {
                r.fails = j.fails + 1;
                pause = r.fails >= PAUSE_AFTER_FAILS;
            }
            WorkerStore.record(c, r, pause);
            WorkerLog.err(c, j.title, t);
            if (pause) {
                WorkerNotify.post(c, 7000 + (int) (j.id % 900), j.title + " paused",
                    "It failed " + PAUSE_AFTER_FAILS + " times in a row: " + r.lastError);
            }
        }
    }

    private static String clip(String s, int n) {
        return s.length() > n ? s.substring(0, n) + "..." : s;
    }
}
