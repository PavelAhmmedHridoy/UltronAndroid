package com.ultron.app;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/**
 * Autonomous coding agent built on Gemini native function calling.
 * - The model answers with structured tool calls (no text format to break) and may call several tools per turn.
 * - It keeps its own conversation (tool calls + results, thought signatures untouched) inside a sliding window,
 *   plus a rebuilt "state" message each turn: goal, plan, notes, journal, file list. So it never loses the thread.
 * - It can RUN what it builds (test_page: real browser engine, console errors, blank-page detection, own JS tests).
 * - finish is verified: files must exist and the web page must pass a test after the last change.
 * - Everything is saved after each step: stop, kill, reboot and press Resume.
 */

abstract class CodeAgentP4 extends CodeAgentP3 {
    String doPlan(Object raw) {
        ArrayList<String> fresh = new ArrayList<String>();
        ArrayList<String> lines = new ArrayList<String>();
        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) lines.add(arr.optString(i, ""));
        } else if (raw != null) {
            lines.addAll(Arrays.asList(String.valueOf(raw).split("\n")));
        }
        for (String l : lines) {
            String t = l.trim().replaceFirst("^(\\d+[.)]|[-*])\\s*", "").trim();
            if (t.isEmpty()) continue;
            fresh.add(clip(t, 200));
            if (fresh.size() >= 60) break;
        }
        if (fresh.isEmpty()) return "ERROR: the plan is empty. Pass tasks as a list of strings.";
        ArrayList<String> keep = new ArrayList<String>();
        for (int i = 0; i < tasks.size(); i++) if (done.get(i).booleanValue()) keep.add(tasks.get(i));
        tasks.clear();
        done.clear();
        for (String t : keep) {
            tasks.add(t);
            done.add(Boolean.TRUE);
        }
        for (String t : fresh) {
            tasks.add(t);
            done.add(Boolean.FALSE);
        }
        return "plan saved: " + fresh.size() + " new task(s), " + keep.size() + " already done. Start on the CURRENT task.";
    }

    String doTaskDone(int number) {
        int i = number - 1;
        if (i < 0 || i >= tasks.size()) return "ERROR: there is no task " + number;
        done.set(i, Boolean.TRUE);
        int left = remaining();
        return "task " + number + " marked done. " + left + " task(s) left."
            + (left == 0 ? " If the goal is really complete and tested, call finish." : "");
    }

    boolean hasHtml(File dir, int depth) {
        File[] kids = dir.listFiles();
        if (kids == null || depth > 6) return false;
        for (File k : kids) {
            if (k.isDirectory()) {
                if (!SKIP.contains(k.getName()) && hasHtml(k, depth + 1)) return true;
            } else {
                String n = k.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".html") || n.endsWith(".htm")) return true;
            }
        }
        return false;
    }

    String doFinish(String text) {
        int files = countFiles(project);
        if (files == 0) return "ERROR: REJECTED - the project folder is empty. Build the project first.";
        int left = remaining();
        boolean web = hasHtml(project, 0);
        boolean tested = lastTestClean && lastTestSeq > lastWriteSeq;
        if (rejected < 3) {
            if (left > 0) {
                rejected++;
                return "ERROR: REJECTED - " + left + " task(s) are not marked done. Finish them or mark them with task_done.";
            }
            if (web && !tested) {
                rejected++;
                return "ERROR: REJECTED - run test_page on your main page after the last change and fix every problem "
                    + "until the verdict is CLEAN.";
            }
        }
        finished = true;
        summary = text.isEmpty() ? "goal complete" : text;
        return "FINISHED";
    }

    String testPage(String path, String script) throws Exception {
        File f = safe(path);
        if (!f.isFile()) return "ERROR: not a file: " + path;
        PageTester.Report r = PageTester.test(ctx, f, script);
        lastTestSeq = ++seq;
        lastTestClean = r.clean;
        return r.text;
    }

    File safe(String rel) throws Exception {
        if (rel == null || rel.trim().isEmpty()) throw new Exception("path is missing");
        File f = new File(project, rel.trim());
        String a = f.getCanonicalPath();
        String r = project.getCanonicalPath();
        if (!a.equals(r) && !a.startsWith(r + File.separator)) throw new Exception("path is outside the project folder");
        return f;
    }

    String list(String path) throws Exception {
        File dir = (path == null || path.trim().isEmpty() || path.trim().equals(".")) ? project : safe(path);
        if (!dir.exists()) return "ERROR: not found: " + path;
        if (dir.isFile()) return dir.getName() + " is a file (" + dir.length() + " bytes)";
        String t = tree(dir, 300);
        return t.isEmpty() ? "(empty folder)" : t;
    }

    String tree(File dir, int cap) {
        StringBuilder sb = new StringBuilder();
        int[] n = {0};
        String rel = "";
        try {
            String r = project.getCanonicalPath();
            String d = dir.getCanonicalPath();
            if (d.length() > r.length()) rel = d.substring(r.length() + 1) + "/";
        } catch (IOException e) {
            rel = "";
        }
        walk(dir, rel, 0, cap, n, sb);
        if (n[0] > cap) sb.append("... ").append(n[0] - cap).append(" more entries (use list_files with a path)\n");
        return sb.toString();
    }

    void walk(File dir, String prefix, int depth, int cap, int[] n, StringBuilder sb) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        Arrays.sort(kids, new Comparator<File>() {
            @Override
            public int compare(File x, File y) {
                if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
                return x.getName().compareToIgnoreCase(y.getName());
            }
        });
        for (File k : kids) {
            if (k.isDirectory()) {
                if (SKIP.contains(k.getName())) continue;
                n[0]++;
                if (n[0] <= cap) sb.append(prefix).append(k.getName()).append("/\n");
                if (depth < 6) walk(k, prefix + k.getName() + "/", depth + 1, cap, n, sb);
            } else {
                n[0]++;
                if (n[0] <= cap) sb.append(prefix).append(k.getName()).append(" (").append(k.length()).append(" B)\n");
            }
        }
    }

    int countFiles(File dir) {
        File[] kids = dir.listFiles();
        if (kids == null) return 0;
        int n = 0;
        for (File k : kids) {
            if (k.isDirectory()) {
                if (!SKIP.contains(k.getName())) n += countFiles(k);
            } else {
                n++;
            }
        }
        return n;
    }

    String read(String path, int start, int end) throws Exception {
        File f = safe(path);
        if (!f.isFile()) return "ERROR: not a file: " + path;
        String[] ln = new String(bytes(f, 900000), "UTF-8").split("\n", -1);
        int from = Math.max(1, start);
        int to = end <= 0 ? ln.length : Math.min(ln.length, end);
        StringBuilder sb = new StringBuilder();
        int i = from;
        for (; i <= to; i++) {
            if (sb.length() + ln[i - 1].length() > READ_CAP) break;
            sb.append(ln[i - 1]).append('\n');
        }
        String head = "(" + path + ", lines " + from + "-" + (i - 1) + " of " + ln.length + ")\n";
        if (i <= to) head += "(cut here: read again with start_line " + i + " for the rest)\n";
        return head + sb;
    }

    String write(String path, String body, boolean append) throws Exception {
        File f = safe(path);
        if (f.isDirectory()) return "ERROR: " + path + " is a folder";
        if (body.length() > WRITE_CAP) return "ERROR: too large. Split it into several files or use append_file in parts.";
        File p = f.getParentFile();
        if (p != null && !p.isDirectory() && !p.mkdirs()) return "ERROR: cannot create the folder for " + path;
        String data = body.endsWith("\n") ? body : body + "\n";
        FileOutputStream o = new FileOutputStream(f, append);
        try {
            o.write(data.getBytes("UTF-8"));
        } finally {
            o.close();
        }
        lastWriteSeq = ++seq;
        return (append ? "appended to " : "wrote ") + path + " (" + (data.split("\n", -1).length - 1) + " lines)";
    }

    String edit(String path, String old, String neu) throws Exception {
        File f = safe(path);
        if (!f.isFile()) return "ERROR: not a file: " + path;
        if (old.isEmpty()) return "ERROR: old_text is empty";
        String s = new String(bytes(f, 2000000), "UTF-8");
        int i = s.indexOf(old);
        if (i < 0) return "ERROR: old_text was not found in " + path + ". Read the file again and copy the exact text.";
        if (s.indexOf(old, i + 1) >= 0) return "ERROR: old_text appears more than once. Include more surrounding lines so it is unique.";
        s = s.substring(0, i) + neu + s.substring(i + old.length());
        FileOutputStream o = new FileOutputStream(f, false);
        try {
            o.write(s.getBytes("UTF-8"));
        } finally {
            o.close();
        }
        lastWriteSeq = ++seq;
        return "edited " + path;
    }

    String delete(String path) throws Exception {
        File f = safe(path);
        if (!f.exists()) return "ERROR: not found: " + path;
        if (f.getCanonicalPath().equals(project.getCanonicalPath())) return "ERROR: cannot delete the project root";
        deleteRec(f);
        lastWriteSeq = ++seq;
        return "deleted " + path;
    }

    void deleteRec(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        f.delete();
    }
}
