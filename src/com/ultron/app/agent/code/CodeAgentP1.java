package com.ultron.app;

import android.content.Context;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

/**
 * Autonomous coding agent built on Gemini native function calling.
 * - The model answers with structured tool calls (no text format to break) and may call several tools per turn.
 * - It keeps its own conversation (tool calls + results, thought signatures untouched) inside a sliding window,
 *   plus a rebuilt "state" message each turn: goal, plan, notes, journal, file list. So it never loses the thread.
 * - It can RUN what it builds (test_page: real browser engine, console errors, blank-page detection, own JS tests).
 * - finish is verified: files must exist and the web page must pass a test after the last change.
 * - Everything is saved after each step: stop, kill, reboot and press Resume.
 */

abstract class CodeAgentP1 {
    abstract String delete(String path) throws Exception;
    abstract String read(String path, int start, int end) throws Exception;
    abstract String write(String path, String body, boolean append) throws Exception;

    interface Host {
        boolean halted();

        void log(String line);

        void status(String text);
    }

    static final int MAX_STEPS = 5000;

    static final int READ_CAP = 14000;

    static final int WRITE_CAP = 400000;

    static final int MAX_NOTES = 40;

    static final int MAX_JOURNAL = 25;

    static final int TAIL_CHARS = 140000;

    static final long[] WAIT_MS = {3000, 8000, 20000, 45000, 90000, 180000, 300000, 300000};

    static final HashSet<String> SKIP = new HashSet<String>(Arrays.asList(
        ".git", "node_modules", "build", "__pycache__", ".gradle"));

    static final String SYSTEM =
        "You are Ultron Agent: an autonomous senior full-stack engineer running on a phone. You work alone, for hours "
        + "or days, on ONE goal, until it is finished and verified. Nobody answers questions during the job, so decide "
        + "sensibly and keep going.\n\n"
        + "You work inside a project folder using tools. You can create, read, search, edit and delete files, and you can "
        + "RUN web pages: test_page opens a page in a real browser engine and reports console errors, failed loads, blank "
        + "pages and the visible text, and it can run your own JavaScript (click buttons, read results). Use it. "
        + "A feature is not done until you have seen it work.\n\n"
        + "METHOD\n"
        + "1. Plan first with make_plan: milestones, then 8-40 small tasks. Always build the smallest runnable version first "
        + "(a page that loads and shows real content), then grow it feature by feature. The project must work after every milestone.\n"
        + "2. Work on the CURRENT task. Call several tools in ONE turn when they are independent "
        + "(for example write index.html, style.css and app.js together).\n"
        + "3. After you write or change a web page, call test_page and read the report. If it shows problems, fix the ROOT CAUSE: "
        + "read the file, search_code for the symbol, form a hypothesis, edit, test again. Never repeat a failed action unchanged.\n"
        + "4. Test behaviour, not only loading. Use the script argument, for example: "
        + "document.querySelector('#add').click(); return document.querySelectorAll('li').length\n"
        + "5. Keep files focused (under about 300 lines; split big ones into modules, or use write_file then append_file). "
        + "Every file complete and working: no placeholders, no TODO, no '...'.\n"
        + "6. You forget old turns. Your memory is the plan, your notes, the journal and the file list shown to you each turn. "
        + "Save anything needed later with note (file names, function names, data shapes, design rules).\n"
        + "7. Website quality bar: clean modern responsive design (mobile first), real content, working interactions, "
        + "accessible labels, no external libraries or network needed unless the goal asks for them, no missing files or dead links.\n"
        + "8. Mark progress with task_done. If the plan turns out wrong, call make_plan again (finished tasks are kept).\n"
        + "9. Call finish only when every task is done, the main page got a CLEAN test_page verdict after your last change, "
        + "and the goal is truly met. finish is checked and rejected otherwise.";

    static JSONArray TOOLS;

    static final class Turn {
        JSONObject content;
        ArrayList<JSONObject> calls = new ArrayList<JSONObject>();
        String text = "";
        String finish = "";
        boolean empty = false;
    }

    Context ctx;

    Host host;

    File base;

    File project;

    File stateFile;

    String goal = "";

    String state = "idle";

    String summary = "";

    int steps = 0;

    int seq = 0;

    int lastWriteSeq = 0;

    int lastTestSeq = -1;

    boolean lastTestClean = false;

    int rejected = 0;

    boolean finished = false;

    boolean anyMode = true;

    ArrayList<String> tasks = new ArrayList<String>();

    ArrayList<Boolean> done = new ArrayList<Boolean>();

    ArrayList<String> notes = new ArrayList<String>();

    ArrayList<String> journal = new ArrayList<String>();

    ArrayList<JSONObject> tail = new ArrayList<JSONObject>();

    // ---------------------------------------------------------------- places and saved state

    /** /sdcard/UltronAgent when the app may write there (Termux can reach it), otherwise app-private storage. */
    static File base(Context c) {
        try {
            File ext = new File(Environment.getExternalStorageDirectory(), "UltronAgent");
            if ((ext.isDirectory() || ext.mkdirs()) && ext.canWrite()) return ext;
        } catch (Exception e) {
            // fall through
        }
        File in = new File(c.getFilesDir(), "UltronAgent");
        in.mkdirs();
        return in;
    }

    static boolean onSdcard(Context c) {
        return base(c).getAbsolutePath().startsWith(Environment.getExternalStorageDirectory().getAbsolutePath());
    }

    static File projectDir(Context c) {
        return new File(base(c), "project");
    }

    // ---------------------------------------------------------------- small helpers

    static byte[] bytes(File f, int max) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while (out.size() < max && (n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static JSONObject readState(Context c) {
        try {
            File f = new File(base(c), "state.json");
            if (!f.isFile()) return null;
            return new JSONObject(new String(bytes(f, 4000000), "UTF-8"));
        } catch (Exception e) {
            return null;
        }
    }

    void load() {
        JSONObject j = readState(ctx);
        if (j == null) return;
        goal = j.optString("goal", "");
        steps = j.optInt("steps", 0);
        state = j.optString("state", "idle");
        summary = j.optString("summary", "");
        tasks.clear();
        done.clear();
        notes.clear();
        journal.clear();
        JSONArray t = j.optJSONArray("tasks");
        for (int i = 0; t != null && i < t.length(); i++) {
            JSONObject o = t.optJSONObject(i);
            if (o == null) continue;
            tasks.add(o.optString("t", ""));
            done.add(Boolean.valueOf(o.optBoolean("d", false)));
        }
        JSONArray n = j.optJSONArray("notes");
        for (int i = 0; n != null && i < n.length(); i++) notes.add(n.optString(i, ""));
        JSONArray r = j.optJSONArray("journal");
        for (int i = 0; r != null && i < r.length(); i++) journal.add(r.optString(i, ""));
    }

    void save() {
        try {
            JSONObject j = new JSONObject();
            j.put("goal", goal);
            j.put("steps", steps);
            j.put("state", state);
            j.put("summary", summary);
            JSONArray t = new JSONArray();
            for (int i = 0; i < tasks.size(); i++) {
                t.put(new JSONObject().put("t", tasks.get(i)).put("d", done.get(i).booleanValue()));
            }
            j.put("tasks", t);
            JSONArray n = new JSONArray();
            for (String s : notes) n.put(s);
            j.put("notes", n);
            JSONArray r = new JSONArray();
            for (String s : journal) r.put(s);
            j.put("journal", r);
            File tmp = new File(base, "state.tmp");
            FileOutputStream o = new FileOutputStream(tmp);
            try {
                o.write(j.toString().getBytes("UTF-8"));
            } finally {
                o.close();
            }
            if (!tmp.renameTo(stateFile)) {
                stateFile.delete();
                tmp.renameTo(stateFile);
            }
        } catch (Exception e) {
            host.log("! could not save progress: " + e.getMessage());
        }
    }

    static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "...";
    }
}
