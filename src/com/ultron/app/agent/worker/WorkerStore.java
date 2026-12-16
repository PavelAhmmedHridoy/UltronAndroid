package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Saves the worker's switch and jobs. All access goes through here, so the UI and the service never clash. */
final class WorkerStore {
    static final int MAX_JOBS = 12;
    static final int AI_PER_HOUR = 30;

    private WorkerStore() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_worker", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return sp(c).getBoolean("on", false);
    }

    static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("on", v).commit();
    }

    static synchronized List<WorkerJob> all(Context c) {
        List<WorkerJob> out = new ArrayList<WorkerJob>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("jobs", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(WorkerJob.fromJson(a.getJSONObject(i)));
        } catch (Exception e) {
            WorkerLog.err(c, "read jobs", e);
        }
        return out;
    }

    private static void write(Context c, List<WorkerJob> jobs) {
        try {
            JSONArray a = new JSONArray();
            for (WorkerJob j : jobs) a.put(j.toJson());
            sp(c).edit().putString("jobs", a.toString()).commit();
        } catch (Exception e) {
            WorkerLog.err(c, "save jobs", e);
        }
    }

    static synchronized WorkerJob get(Context c, long id) {
        for (WorkerJob j : all(c)) if (j.id == id) return j;
        return null;
    }

    /** Adds the job, or replaces the one with the same id. */
    static synchronized void save(Context c, WorkerJob job) {
        List<WorkerJob> jobs = all(c);
        boolean found = false;
        for (int i = 0; i < jobs.size(); i++) {
            if (jobs.get(i).id == job.id) {
                jobs.set(i, job);
                found = true;
            }
        }
        if (!found) jobs.add(job);
        write(c, jobs);
    }

    static synchronized void delete(Context c, long id) {
        List<WorkerJob> jobs = all(c);
        for (int i = jobs.size() - 1; i >= 0; i--) if (jobs.get(i).id == id) jobs.remove(i);
        write(c, jobs);
    }

    /** Stores only what a run changed, so a pause or edit made meanwhile in the UI is never overwritten. */
    static synchronized void record(Context c, WorkerJob r, boolean pauseNow) {
        List<WorkerJob> jobs = all(c);
        for (WorkerJob j : jobs) {
            if (j.id != r.id) continue;
            j.lastRun = r.lastRun;
            j.runs = r.runs;
            j.fails = r.fails;
            j.lastResult = r.lastResult;
            j.lastError = r.lastError;
            j.lastHash = r.lastHash;
            j.lastText = r.lastText;
            if (pauseNow) j.on = false;
            write(c, jobs);
            return;
        }
    }

    /** Free-tier protection: at most AI_PER_HOUR worker calls per clock hour. */
    static synchronized boolean takeAiSlot(Context c) {
        long hour = System.currentTimeMillis() / 3600000L;
        SharedPreferences p = sp(c);
        int n = p.getLong("cap_h", 0) == hour ? p.getInt("cap_n", 0) : 0;
        if (n >= AI_PER_HOUR) return false;
        p.edit().putLong("cap_h", hour).putInt("cap_n", n + 1).apply();
        return true;
    }

    static int aiUsed(Context c) {
        long hour = System.currentTimeMillis() / 3600000L;
        SharedPreferences p = sp(c);
        return p.getLong("cap_h", 0) == hour ? p.getInt("cap_n", 0) : 0;
    }
}
