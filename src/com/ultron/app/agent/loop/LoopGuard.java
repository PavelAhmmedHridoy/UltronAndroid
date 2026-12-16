package com.ultron.app;

import org.json.JSONObject;

/**
 * Child component: notices when the same action on the same screen keeps doing nothing. Instead of giving
 * up at once it first nudges the AI, then scrolls, then goes back, and only then reports "Stuck".
 */
final class LoopGuard {
    static final int OK = 0, RECOVER = 1, GIVE_UP = 2;

    private String lastSig = "";
    private int repeats = 0;
    private int recoveries = 0;
    private String hint = "";

    /** Called when the plan moves to its next sub-goal. */
    void reset() {
        lastSig = "";
        repeats = 0;
        recoveries = 0;
        hint = "";
    }

    int check(String snap, JSONObject action) {
        boolean wait = "wait".equals(action.optString("action", ""));
        String sig = snap + "|" + action.toString();
        if (sig.equals(lastSig)) repeats++;
        else {
            repeats = 0;
            lastSig = sig;
        }
        if (repeats >= (wait ? 4 : 2)) {
            repeats = 0;
            lastSig = "";
            return ++recoveries > 2 ? GIVE_UP : RECOVER;
        }
        if (repeats == 1 && !wait) {
            hint = "That exact action changed nothing last time. Try a different element, scroll, or go back.";
        }
        return OK;
    }

    /** Performs the recovery move for the current escalation level. */
    String recover(UltronAccessibilityService svc) {
        if (recoveries <= 1) return "scrolled down: " + svc.scroll(true);
        return "went back: " + svc.back();
    }

    String recoveryName() {
        return recoveries <= 1 ? "scrolling" : "going back";
    }

    /** One-shot extra instruction for the next prompt. */
    String takeHint() {
        String h = hint;
        hint = "";
        return h;
    }
}
