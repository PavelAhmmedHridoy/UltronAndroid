package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;

/**
 * Child component: the job split into ordered sub-goals (e.g. open YouTube / search / play first video /
 * subscribe) with a pointer to the current one, so the AI can never forget the later parts of a long command.
 */
final class TaskPlan {
    private static final int MAX = 10;

    private final ArrayList<String> steps = new ArrayList<String>();
    private int cur = 0;

    private TaskPlan() {
    }

    static TaskPlan single(String goal) {
        TaskPlan p = new TaskPlan();
        p.steps.add(goal);
        return p;
    }

    /** Never fails the job: if the AI cannot plan, a simple split on "and / then / commas" is used. */
    static TaskPlan build(Context ctx, String goal, AgentLoop.Host host) throws InterruptedException {
        if (!looksMultiStep(goal)) return single(goal);
        try {
            String reply = AiClient.ask(ctx, AgentPrompts.planPrompt(goal), AgentPrompts.PLAN_SYSTEM, host);
            TaskPlan p = fromJson(reply);
            if (p != null) return p;
        } catch (InterruptedException e) {
            throw e;
        } catch (Exception e) {
            // planning is a bonus: fall back below instead of stopping
        }
        return split(goal);
    }

    private static boolean looksMultiStep(String g) {
        String s = " " + g.toLowerCase() + " ";
        return s.contains(" and ") || s.contains(" then ") || s.contains(" after ")
            || s.contains(",") || s.contains(";");
    }

    private static TaskPlan fromJson(String reply) {
        if (reply == null) return null;
        int a = reply.indexOf('[');
        int b = reply.lastIndexOf(']');
        if (a < 0 || b <= a) return null;
        try {
            JSONArray arr = new JSONArray(reply.substring(a, b + 1));
            TaskPlan p = new TaskPlan();
            for (int i = 0; i < arr.length() && p.steps.size() < MAX; i++) {
                String s = arr.optString(i, "").trim();
                if (s.length() > 0) p.steps.add(s);
            }
            return p.steps.isEmpty() ? null : p;
        } catch (Exception e) {
            return null;
        }
    }

    private static TaskPlan split(String goal) {
        TaskPlan p = new TaskPlan();
        for (String part : goal.split("(?i)\\s*(?:,|;|\\bthen\\b|\\band\\b)\\s*")) {
            String s = part.trim();
            if (s.length() > 0 && p.steps.size() < MAX) p.steps.add(s);
        }
        return p.steps.isEmpty() ? single(goal) : p;
    }

    String current() {
        return cur < steps.size() ? steps.get(cur) : "";
    }

    int index() {
        return cur;
    }

    int size() {
        return steps.size();
    }

    boolean onLast() {
        return cur >= steps.size() - 1;
    }

    void advance() {
        if (cur < steps.size() - 1) cur++;
    }

    /** The current sub-goal and everything after it. */
    String remaining() {
        StringBuilder sb = new StringBuilder();
        for (int i = cur; i < steps.size(); i++) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(steps.get(i));
        }
        return sb.toString();
    }

    String render() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            sb.append(i < cur ? "[x] " : (i == cur ? "[>] " : "[ ] "));
            sb.append(i + 1).append(". ").append(steps.get(i));
            if (i == cur) sb.append("   <-- CURRENT");
            sb.append('\n');
        }
        return sb.toString();
    }
}
