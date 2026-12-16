package com.ultron.app;

import android.content.Context;

import java.io.File;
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

final class CodeAgent extends CodeAgentP4 {
    String search(String q) throws Exception {
        if (q.trim().isEmpty()) return "ERROR: query is empty";
        StringBuilder sb = new StringBuilder();
        int[] hits = {0};
        searchIn(project, "", q.toLowerCase(Locale.ROOT), sb, hits, 0);
        return hits[0] == 0 ? "no matches" : sb.toString() + (hits[0] >= 40 ? "(first 40 matches shown)\n" : "");
    }

    void searchIn(File dir, String prefix, String q, StringBuilder sb, int[] hits, int depth) throws Exception {
        File[] kids = dir.listFiles();
        if (kids == null || depth > 8) return;
        for (File k : kids) {
            if (hits[0] >= 40) return;
            if (k.isDirectory()) {
                if (!SKIP.contains(k.getName())) searchIn(k, prefix + k.getName() + "/", q, sb, hits, depth + 1);
            } else if (k.length() < 1000000) {
                String[] ln = new String(bytes(k, 1000000), "UTF-8").split("\n", -1);
                for (int i = 0; i < ln.length && hits[0] < 40; i++) {
                    if (ln[i].toLowerCase(Locale.ROOT).contains(q)) {
                        sb.append(prefix).append(k.getName()).append(':').append(i + 1).append(": ")
                            .append(clip(ln[i].trim(), 160)).append('\n');
                        hits[0]++;
                    }
                }
            }
        }
    }

    CodeAgent(Context c, Host h) {
        ctx = c.getApplicationContext();
        host = h;
        base = base(ctx);
        project = new File(base, "project");
        project.mkdirs();
        stateFile = new File(base, "state.json");
    }
}
