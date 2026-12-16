package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;

/**
 * Autonomous coding agent built on Gemini native function calling.
 * - The model answers with structured tool calls (no text format to break) and may call several tools per turn.
 * - It keeps its own conversation (tool calls + results, thought signatures untouched) inside a sliding window,
 *   plus a rebuilt "state" message each turn: goal, plan, notes, journal, file list. So it never loses the thread.
 * - It can RUN what it builds (test_page: real browser engine, console errors, blank-page detection, own JS tests).
 * - finish is verified: files must exist and the web page must pass a test after the last change.
 * - Everything is saved after each step: stop, kill, reboot and press Resume.
 */

abstract class CodeAgentP2 extends CodeAgentP1 {
    abstract String exec(String n, JSONObject a) throws Exception;
    abstract String progressText();
    abstract String stateMessage(String warn);
    abstract Turn ask(String stateText) throws Exception;
    abstract int countFiles(File dir);
    abstract void trim();

    // ---------------------------------------------------------------- the loop

    /** newGoal empty = resume the saved job. Returns a one-line result. Never throws. */
    String run(String newGoal) {
        Providers.attach(ctx);
        try {
            if (Store.geminiKey(ctx).isEmpty()) return "No Gemini API key yet. Add it in Settings.";
            load();
            if (newGoal != null && !newGoal.trim().isEmpty()) {
                goal = newGoal.trim();
                steps = 0;
                summary = "";
                tasks.clear();
                done.clear();
                notes.clear();
                journal.clear();
            } else if (goal.isEmpty()) {
                return "Nothing to resume. Describe a goal and start.";
            }
            state = "running";
            save();
            host.log("Model: " + Store.geminiModel(ctx));
            host.log("Folder: " + project.getAbsolutePath());
            if (!onSdcard(ctx)) {
                host.log("WARNING: files are saved INSIDE the app, Termux cannot see them. "
                    + "Open the Agent screen and allow access to all files.");
            }
            host.log("Goal: " + clip(goal, 300));
            String r = loop();
            save();
            return r;
        } catch (InterruptedException e) {
            state = "stopped";
            save();
            return "Stopped. Progress is saved, press Resume to continue.";
        } catch (Api.ApiException e) {
            state = "stopped";
            save();
            return "AI error: " + e.getMessage() + " (progress saved, press Resume)";
        } catch (Exception e) {
            state = "stopped";
            save();
            return "Error: " + e + " (progress saved, press Resume)";
        }
    }

    static String describe(JSONObject a) {
        String p = a.optString("path", "");
        if (!p.isEmpty()) return " " + p;
        String q = a.optString("query", "");
        return q.isEmpty() ? "" : " \"" + clip(q, 40) + "\"";
    }

    static String firstLine(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    String loop() throws Exception {
        String warn = "";
        String lastSig = "";
        int noCall = 0, repeats = 0, errStreak = 0;
        for (int n = 0; n < MAX_STEPS; n++) {
            if (host.halted()) throw new InterruptedException("stopped");
            steps++;
            host.status(progressText());
            String w = warn;
            if (steps > 8 && countFiles(project) == 0 && !tasks.isEmpty()) {
                w += "\nYou have not created any file yet. Write real files now.";
            }
            Turn t = ask(stateMessage(w));
            warn = "";
            if (t.calls.isEmpty()) {
                noCall++;
                if (t.text.length() > 0) host.log("   model said: " + clip(firstLine(t.text), 140));
                host.log("! no tool call (" + noCall + "/8) " + t.finish);
                if (noCall >= 8) {
                    state = "stopped";
                    return "Stopped: the AI keeps answering without using tools. Try another Gemini model and press Resume.";
                }
                warn = "You must reply by calling a tool.";
                if (t.finish.contains("MALFORMED") || t.finish.contains("MAX_TOKENS")) {
                    warn += " Your last call was cut off or malformed: write big files in smaller parts "
                        + "(write_file with the first part, then append_file).";
                }
                save();
                continue;
            }
            noCall = 0;

            StringBuilder sg = new StringBuilder();
            for (JSONObject c : t.calls) {
                JSONObject a = c.optJSONObject("args");
                sg.append(c.optString("name", "")).append(a == null ? 0 : a.toString().hashCode()).append(';');
            }
            String sig = sg.toString();
            repeats = sig.equals(lastSig) ? repeats + 1 : 0;
            lastSig = sig;
            if (repeats >= 9) {
                state = "stopped";
                return "Stopped: the AI repeated the same action 10 times (stuck). Change the goal and press Resume.";
            }
            if (repeats >= 2) {
                warn = "WARNING: you sent the same call " + (repeats + 1) + " times. It is not working. "
                    + "Find the cause or change your approach.";
            }
            if (t.text.length() > 0) host.log("   " + clip(firstLine(t.text), 140));

            JSONArray replies = new JSONArray();
            int errs = 0;
            for (JSONObject c : t.calls) {
                String name = c.optString("name", "");
                JSONObject args = c.optJSONObject("args");
                if (args == null) args = new JSONObject();
                host.log("#" + steps + " " + name + describe(args));
                String result;
                try {
                    result = exec(name, args);
                } catch (Exception e) {
                    result = "ERROR: " + e.getMessage();
                }
                if (result.startsWith("ERROR")) errs++;
                host.log("   -> " + clip(firstLine(result), 150));
                addJournal("step " + steps + ": " + name + describe(args) + " -> " + clip(firstLine(result), 120));
                JSONObject fr = new JSONObject().put("name", name)
                    .put("response", new JSONObject().put("result", clip(result, 30000)));
                if (c.has("id")) fr.put("id", c.optString("id"));
                replies.put(new JSONObject().put("functionResponse", fr));
            }
            tail.add(t.content);
            tail.add(new JSONObject().put("role", "user").put("parts", replies));
            trim();

            errStreak = errs == t.calls.size() ? errStreak + 1 : 0;
            if (errStreak >= 15) {
                state = "stopped";
                return "Stopped: 15 failing steps in a row. Check the log, then press Resume.";
            }
            if (errStreak >= 4 && warn.isEmpty()) {
                warn = "Several steps in a row failed. Stop and re-think: list_files, read the relevant file, "
                    + "or call make_plan with a better approach.";
            }
            if (finished) {
                state = "done";
                save();
                return "Done: " + summary;
            }
            save();
        }
        state = "stopped";
        return "Reached " + MAX_STEPS + " steps in this run. Press Resume to keep going.";
    }

    void addJournal(String s) {
        journal.add(s);
        while (journal.size() > MAX_JOURNAL) journal.remove(0);
    }

    static Turn parseTurn(String resp) throws JSONException {
        Turn t = new Turn();
        JSONObject root = new JSONObject(resp);
        JSONArray cands = root.optJSONArray("candidates");
        if (cands == null || cands.length() == 0) {
            t.empty = true;
            return t;
        }
        JSONObject cand = cands.getJSONObject(0);
        t.finish = cand.optString("finishReason", "");
        JSONObject content = cand.optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        if (parts == null) return t;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p == null) continue;
            if (p.has("text") && !p.optBoolean("thought", false)) sb.append(p.optString("text", ""));
            JSONObject fc = p.optJSONObject("functionCall");
            if (fc != null) t.calls.add(fc);
        }
        t.text = sb.toString().trim();
        if (!t.calls.isEmpty()) {
            if (!content.has("role")) content.put("role", "model");
            t.content = content;
        }
        return t;
    }

    static boolean retryable(int c) {
        return c == 429 || c == 408 || c == 500 || c == 502 || c == 503 || c == 504;
    }

    // ---------------------------------------------------------------- tool declarations

    static JSONObject str(String d) throws JSONException {
        return new JSONObject().put("type", "STRING").put("description", d);
    }

    static JSONObject integer(String d) throws JSONException {
        return new JSONObject().put("type", "INTEGER").put("description", d);
    }

    static JSONObject decl(String name, String desc, JSONObject props, String... required) throws JSONException {
        JSONObject params = new JSONObject().put("type", "OBJECT").put("properties", props);
        if (required.length > 0) {
            JSONArray r = new JSONArray();
            for (String s : required) r.put(s);
            params.put("required", r);
        }
        return new JSONObject().put("name", name).put("description", desc).put("parameters", params);
    }
}
