package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;

/**
 * Autonomous coding agent built on Gemini native function calling.
 * - The model answers with structured tool calls (no text format to break) and may call several tools per turn.
 * - It keeps its own conversation (tool calls + results, thought signatures untouched) inside a sliding window,
 *   plus a rebuilt "state" message each turn: goal, plan, notes, journal, file list. So it never loses the thread.
 * - It can RUN what it builds (test_page: real browser engine, console errors, blank-page detection, own JS tests).
 * - finish is verified: files must exist and the web page must pass a test after the last change.
 * - Everything is saved after each step: stop, kill, reboot and press Resume.
 */

abstract class CodeAgentP3 extends CodeAgentP2 {
    abstract String doFinish(String text);
    abstract String doPlan(Object raw);
    abstract String doTaskDone(int number);
    abstract String edit(String path, String old, String neu) throws Exception;
    abstract String list(String path) throws Exception;
    abstract String search(String q) throws Exception;
    abstract String testPage(String path, String script) throws Exception;
    abstract String tree(File dir, int cap);

    static synchronized JSONArray tools() {
        if (TOOLS != null) return TOOLS;
        try {
            JSONArray d = new JSONArray();
            d.put(decl("make_plan", "Create or replace the plan: a list of small tasks in build order. "
                + "Finished tasks are kept, only unfinished ones are replaced.",
                new JSONObject().put("tasks", new JSONObject().put("type", "ARRAY")
                    .put("items", new JSONObject().put("type", "STRING"))
                    .put("description", "Tasks in order, each finishable in 1-6 steps")), "tasks"));
            d.put(decl("write_file", "Create or overwrite a file with the COMPLETE content. Folders are created automatically.",
                new JSONObject().put("path", str("Relative path, e.g. index.html or js/app.js"))
                    .put("content", str("The complete file text")), "path", "content"));
            d.put(decl("append_file", "Add text to the end of a file (use for very large files, written in parts).",
                new JSONObject().put("path", str("Relative path")).put("content", str("Text to append")), "path", "content"));
            d.put(decl("edit_file", "Replace one exact piece of text in a file. old_text must match exactly and appear once.",
                new JSONObject().put("path", str("Relative path")).put("old_text", str("Exact existing text, unique in the file"))
                    .put("new_text", str("Replacement text (empty to delete)")), "path", "old_text"));
            d.put(decl("read_file", "Read a file (optionally a line range).",
                new JSONObject().put("path", str("Relative path")).put("start_line", integer("First line, 1-based"))
                    .put("end_line", integer("Last line")), "path"));
            d.put(decl("list_files", "List files and folders. Leave path empty for the whole project.",
                new JSONObject().put("path", str("Folder, or empty"))));
            d.put(decl("search_code", "Find text in all project files (case-insensitive). Returns file:line: text.",
                new JSONObject().put("query", str("Text to find")), "query"));
            d.put(decl("delete_file", "Delete a file or a folder from the project.",
                new JSONObject().put("path", str("Relative path")), "path"));
            d.put(decl("test_page", "Run an HTML page in a real browser engine and get a report: console errors, failed loads, "
                + "blank-page check, visible text, and the result of your own JavaScript test.",
                new JSONObject().put("path", str("HTML file, e.g. index.html"))
                    .put("script", str("Optional JavaScript function body to run after load; use return to give back a value. "
                        + "Example: document.querySelector('button').click(); return document.body.innerText.length")), "path"));
            d.put(decl("note", "Save a fact you will need later (file names, function names, decisions, design rules).",
                new JSONObject().put("text", str("The note")), "text"));
            d.put(decl("task_done", "Mark a plan task as finished.",
                new JSONObject().put("number", integer("Task number from the plan")), "number"));
            d.put(decl("finish", "Declare the whole goal complete. Rejected unless all tasks are done, files exist and the web page passed test_page.",
                new JSONObject().put("summary", str("One-line summary of what was built")), "summary"));
            TOOLS = new JSONArray().put(new JSONObject().put("functionDeclarations", d));
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return TOOLS;
    }

    // ---------------------------------------------------------------- talking to Gemini

    Turn ask(String stateText) throws Exception {
        String key = Store.geminiKey(ctx);
        String model = Store.geminiModel(ctx);
        for (int attempt = 0; ; attempt++) {
            if (host.halted()) throw new InterruptedException("stopped");
            boolean last = attempt >= WAIT_MS.length;
            try {
                JSONArray contents = new JSONArray();
                contents.put(new JSONObject().put("role", "user")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", stateText))));
                for (JSONObject c : tail) contents.put(c);
                JSONObject body = new JSONObject();
                body.put("contents", contents);
                body.put("systemInstruction", new JSONObject().put("parts",
                    new JSONArray().put(new JSONObject().put("text", Profile.addTo(ctx, SYSTEM)))));
                body.put("tools", tools());
                if (anyMode) {
                    body.put("toolConfig", new JSONObject().put("functionCallingConfig",
                        new JSONObject().put("mode", "ANY")));
                }
                String resp = Api.callGemini("POST", "models/" + model + ":generateContent", key, body.toString());
                Turn t = parseTurn(resp);
                if (!t.empty) return t;
                if (last) throw new Exception("the AI keeps sending empty replies");
                host.log("! empty reply from the AI, retrying");
            } catch (Api.ApiException e) {
                if (e.code == 400 && anyMode) {
                    anyMode = false;
                    host.log("! API said: " + clip(e.getMessage(), 220) + " - retrying without forced tool mode");
                    continue;
                }
                if (!retryable(e.code) || last) throw e;
                host.log("! AI busy (" + e.code + "), waiting, then retrying");
            } catch (IOException e) {
                if (last) throw e;
                host.log("! no connection, waiting, then retrying");
            }
            pause(WAIT_MS[Math.min(attempt, WAIT_MS.length - 1)]);
        }
    }

    /** Sleeps in small slices so Stop still works while waiting. */
    void pause(long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (host.halted()) throw new InterruptedException("stopped");
            Thread.sleep(250);
        }
    }

    /** Sliding window: old tool results shrink, the oldest pairs of turns drop out when the window is too big. */
    void trim() {
        int n = tail.size();
        for (int i = 0; i < n - 6; i++) {
            JSONObject c = tail.get(i);
            if (!"user".equals(c.optString("role"))) continue;
            JSONArray parts = c.optJSONArray("parts");
            for (int k = 0; parts != null && k < parts.length(); k++) {
                JSONObject fr = parts.optJSONObject(k) == null ? null : parts.optJSONObject(k).optJSONObject("functionResponse");
                JSONObject resp = fr == null ? null : fr.optJSONObject("response");
                if (resp == null) continue;
                String r = resp.optString("result", "");
                if (r.length() > 400) {
                    try {
                        resp.put("result", r.substring(0, 400) + "...(old result shortened)");
                    } catch (JSONException e) {
                        // keep as is
                    }
                }
            }
        }
        while (tail.size() > 4 && tailChars() > TAIL_CHARS) {
            tail.remove(0);
            tail.remove(0);
        }
    }

    int tailChars() {
        int n = 0;
        for (JSONObject c : tail) n += c.toString().length();
        return n;
    }

    // ---------------------------------------------------------------- what the AI sees every turn

    int remaining() {
        int n = 0;
        for (Boolean b : done) if (!b.booleanValue()) n++;
        return n;
    }

    int current() {
        for (int i = 0; i < done.size(); i++) if (!done.get(i).booleanValue()) return i;
        return -1;
    }

    String progressText() {
        return "Task " + (tasks.size() - remaining()) + "/" + tasks.size() + " - step " + steps
            + " - " + countFiles(project) + " files";
    }

    String stateMessage(String warn) {
        StringBuilder sb = new StringBuilder();
        sb.append("GOAL:\n").append(goal).append("\n\nPLAN:\n");
        if (tasks.isEmpty()) {
            sb.append("(no plan yet - call make_plan first)\n");
        } else {
            int cur = current();
            for (int i = 0; i < tasks.size(); i++) {
                sb.append(i + 1).append(". [").append(done.get(i).booleanValue() ? "x" : " ").append("] ")
                    .append(tasks.get(i)).append(i == cur ? "   <- CURRENT" : "").append('\n');
            }
        }
        sb.append("\nNOTES:\n");
        if (notes.isEmpty()) sb.append("(none yet)\n");
        for (String s : notes) sb.append("- ").append(s).append('\n');
        sb.append("\nJOURNAL (your last actions, oldest first):\n");
        if (journal.isEmpty()) sb.append("(none yet)\n");
        for (String s : journal) sb.append(s).append('\n');
        String tree = tree(project, 80);
        sb.append("\nPROJECT FILES (").append(countFiles(project)).append("):\n").append(tree.isEmpty() ? "(empty)\n" : tree);
        sb.append("\nLAST PAGE TEST: ").append(lastTestSeq < 0 ? "never run"
            : (lastTestClean ? "clean" : "had problems")).append(lastTestSeq > 0 && lastWriteSeq > lastTestSeq ? " (files changed since)" : "").append('\n');
        if (!warn.isEmpty()) sb.append('\n').append(warn).append('\n');
        sb.append("\nContinue the job: call the next tool(s).");
        return sb.toString();
    }

    // ---------------------------------------------------------------- doing the tool calls

    String exec(String n, JSONObject a) throws Exception {
        if (n.equals("make_plan")) return doPlan(a.opt("tasks"));
        if (n.equals("note")) {
            String t = a.optString("text", "").trim();
            if (t.isEmpty()) return "ERROR: the note is empty";
            notes.add(clip(t, 400));
            while (notes.size() > MAX_NOTES) notes.remove(0);
            return "note saved";
        }
        if (n.equals("task_done")) return doTaskDone(a.optInt("number", -1));
        if (n.equals("finish")) return doFinish(a.optString("summary", ""));
        if (n.equals("list_files")) return list(a.optString("path", ""));
        if (n.equals("read_file")) return read(a.optString("path", ""), a.optInt("start_line", 1), a.optInt("end_line", 0));
        if (n.equals("search_code")) return search(a.optString("query", ""));
        if (n.equals("delete_file")) return delete(a.optString("path", ""));
        if (n.equals("write_file")) return write(a.optString("path", ""), a.optString("content", ""), false);
        if (n.equals("append_file")) return write(a.optString("path", ""), a.optString("content", ""), true);
        if (n.equals("edit_file")) return edit(a.optString("path", ""), a.optString("old_text", ""), a.optString("new_text", ""));
        if (n.equals("test_page")) return testPage(a.optString("path", ""), a.optString("script", ""));
        return "ERROR: unknown tool '" + n + "'";
    }
}
