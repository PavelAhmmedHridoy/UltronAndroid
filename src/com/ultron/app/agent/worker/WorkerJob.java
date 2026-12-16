package com.ultron.app;

import org.json.JSONObject;

/** One standing job for the 24/7 worker: what to do, how often, and what happened last time. */
final class WorkerJob {
    long id;
    String title = "";
    String task = "";
    String url = "";
    int everyMin = 60;
    boolean important = true; // true: alert only when it matters, false: alert every run
    boolean on = true;
    long lastRun;
    int runs;
    int fails; // hard failures in a row (offline and busy errors do not count)
    String lastResult = "";
    String lastError = "";
    String lastHash = "";
    String lastText = "";

    long nextDue() {
        return lastRun + everyMin * 60000L;
    }

    boolean due(long now) {
        return on && now >= nextDue();
    }

    JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("task", task);
        o.put("url", url);
        o.put("every", everyMin);
        o.put("important", important);
        o.put("on", on);
        o.put("lastRun", lastRun);
        o.put("runs", runs);
        o.put("fails", fails);
        o.put("result", lastResult);
        o.put("error", lastError);
        o.put("hash", lastHash);
        o.put("text", lastText);
        return o;
    }

    static WorkerJob fromJson(JSONObject o) {
        WorkerJob j = new WorkerJob();
        j.id = o.optLong("id");
        j.title = o.optString("title", "");
        j.task = o.optString("task", "");
        j.url = o.optString("url", "");
        j.everyMin = Math.max(5, o.optInt("every", 60));
        j.important = o.optBoolean("important", true);
        j.on = o.optBoolean("on", true);
        j.lastRun = o.optLong("lastRun");
        j.runs = o.optInt("runs");
        j.fails = o.optInt("fails");
        j.lastResult = o.optString("result", "");
        j.lastError = o.optString("error", "");
        j.lastHash = o.optString("hash", "");
        j.lastText = o.optString("text", "");
        return j;
    }
}
