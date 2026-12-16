package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Runs ONE phone job. Child components: TaskPlan (sub-goals), AgentPrompts (texts), AiClient (AI calls with
 * retry), ActionParser (reads the reply), LoopGuard (stuck recovery), PageGuard (sensitive / unreadable pages).
 * Loop: read screen -> ask AI for ONE action -> do it -> repeat, until every sub-goal is finished.
 */
final class AgentLoop {
    /** What the loop needs from the service that owns it. */
    interface Host {
        boolean halted();

        void note(String text);

        void pill(int step);

        String lastSummary();
    }

    private static final int MAX_STEPS = 60;
    private static final int STEPS_PER_SUBGOAL = 18;
    private static final int HISTORY = 8;

    private final Context ctx;
    private final Host host;
    private final ArrayList<String> hist = new ArrayList<String>();
    private TaskPlan plan;

    AgentLoop(Context c, Host h) {
        ctx = c.getApplicationContext();
        host = h;
    }

    /** Returns a short result line. Never throws. */
    String run(String goal) {
        AgentService.lastOk = false;
        AgentService.liveNote = "";
        try {
            return loop(goal);
        } catch (InterruptedException e) {
            return "Stopped.";
        } catch (Api.ApiException e) {
            return "AI error: " + e.getMessage() + where();
        } catch (Exception e) {
            return "Error: " + e.getMessage() + where();
        }
    }

    private String loop(String goal) throws Exception {
        UltronAccessibilityService first = UltronAccessibilityService.instance;
        if (first == null) return "Accessibility was turned off.";
        String offApp = PageGuard.excludedMention(ctx, goal);
        if (offApp != null) return "Couldn\u2019t finish: " + PageGuard.offMessage(offApp);
        // if the user is talking to Ultron, start from the home screen instead of Ultron's own page
        if (first.snapshot().startsWith("APP: " + ctx.getPackageName() + "\n")) {
            first.home();
            Thread.sleep(600);
        }

        host.note("planning the job");
        plan = TaskPlan.build(ctx, goal, host);

        PageGuard guard = new PageGuard(ctx);
        LoopGuard stuck = new LoopGuard();
        int bad = 0, notFound = 0, doneRejected = 0, failRejected = 0, onSub = 0;

        for (int n = 1; n <= MAX_STEPS; n++) {
            if (host.halted()) return "Stopped.";
            AgentService.step = n;
            host.pill(n);
            UltronAccessibilityService svc = UltronAccessibilityService.instance;
            if (svc == null) return "Accessibility was turned off.";
            String snap = svc.snapshot();

            int gv = guard.check(snap);
            if (gv == PageGuard.STOP) return "Couldn\u2019t finish: " + guard.message + where();
            if (gv == PageGuard.HOME) {
                say(n, "leaving an app that is switched OFF");
                svc.home();
                Thread.sleep(800);
                continue;
            }
            if (gv == PageGuard.WAIT) {
                say(n, "waiting for the page");
                Thread.sleep(1000);
                continue;
            }
            if (onSub >= STEPS_PER_SUBGOAL) {
                return "Couldn\u2019t finish: no progress on \u201C" + plan.current() + "\u201D after "
                    + STEPS_PER_SUBGOAL + " tries.";
            }

            String reply = AiClient.ask(ctx,
                AgentPrompts.turn(goal, host.lastSummary(), plan, snap, hist, stuck.takeHint()),
                AgentPrompts.SYSTEM, host);
            if (host.halted()) return "Stopped.";
            JSONObject a = ActionParser.parse(reply);
            if (a == null) {
                if (++bad >= 4) return "The AI did not return a usable action." + where();
                add("(your last reply was not one valid JSON action; reply with exactly one JSON object)");
                continue;
            }
            bad = 0;
            String act = ActionParser.action(a);

            // ---- the AI says a sub-goal or the whole job is finished ----
            if ("done".equals(act) || ("next".equals(act) && plan.onLast())) {
                if (!plan.onLast() && doneRejected < 3) {
                    doneRejected++;
                    add("(you said done, but the plan is NOT finished. Still to do: " + plan.remaining()
                        + ". Continue with: " + plan.current() + ")");
                    continue;
                }
                AgentService.lastOk = true;
                String m = a.optString("message", "");
                return m.length() == 0 ? "Done." : m;
            }
            if ("next".equals(act)) {
                say(n, "finished: " + plan.current());
                plan.advance();
                add("(sub-goal finished, now working on: " + plan.current() + ")");
                onSub = 0;
                stuck.reset();
                continue;
            }
            if ("fail".equals(act)) {
                if (failRejected < 1) {
                    failRejected++;
                    add("(you said fail. Before giving up, scroll, go back or try another route. Only fail "
                        + "for passwords, captchas or a missing app.)");
                    continue;
                }
                return "Couldn\u2019t finish: " + a.optString("message", "unknown reason") + where();
            }

            // ---- a real action: guard against going in circles, then do it ----
            int lv = stuck.check(snap, a);
            if (lv == LoopGuard.GIVE_UP) return "Stuck: the screen stopped changing." + where();
            if (lv == LoopGuard.RECOVER) {
                say(n, "unsticking by " + stuck.recoveryName());
                add("(nothing changed, so Ultron tried: " + stuck.recover(svc) + ")");
                ScreenSettle.after(svc, snap, 300, 1000, 2500, host);
                onSub++;
                continue;
            }
            say(n, a.optString("why", act));
            String res = execute(svc, act, a);
            if ("open_app".equals(act)) {
                String failMsg = PageGuard.openFailure(res, a.optString("app", ""));
                if (failMsg != null && !(res.startsWith("error: no installed app") && ++notFound < 2)) {
                    return "Couldn\u2019t finish: " + failMsg;
                }
            }
            if ("open_url".equals(act) && res.startsWith("blocked:")) return "Couldn\u2019t finish: " + res;
            add(a.toString() + " -> " + res);
            onSub++;
            settle(svc, act, snap);
        }
        return "Stopped after " + MAX_STEPS + " steps." + where();
    }

    private String execute(UltronAccessibilityService svc, String act, JSONObject a) throws InterruptedException {
        if (host.halted()) return "stopped";
        if ("open_app".equals(act)) return svc.openApp(a.optString("app", ""));
        if ("open_url".equals(act)) return svc.openUrl(a.optString("url", ""));
        if ("click".equals(act)) return svc.click(a.optInt("id", -1));
        if ("type".equals(act)) return svc.type(a.optInt("id", -1), a.optString("text", ""));
        if ("scroll".equals(act)) return svc.scroll(!"up".equals(a.optString("dir", "down")));
        if ("back".equals(act)) return svc.back();
        if ("home".equals(act)) return svc.home();
        if ("wait".equals(act)) return "ok: waited";
        return "error: unknown action \"" + act + "\"";
    }

    /** Waits only as long as the screen needs to react to the action (no fixed sleeps). */
    private void settle(UltronAccessibilityService svc, String act, String before) throws InterruptedException {
        long min, noChange, max;
        if ("open_app".equals(act) || "open_url".equals(act)) {
            min = 800; noChange = 5000; max = 6500;
        } else if ("wait".equals(act)) {
            min = 500; noChange = 3000; max = 3000;
        } else if ("scroll".equals(act)) {
            min = 250; noChange = 700; max = 1500;
        } else if ("type".equals(act)) {
            min = 200; noChange = 600; max = 1200;
        } else {
            min = 350; noChange = 1500; max = 4000;
        }
        ScreenSettle.after(svc, before, min, noChange, max, host);
    }

    private void say(int n, String text) {
        host.note(n + " [" + (plan.index() + 1) + "/" + plan.size() + "]: " + text);
    }

    private String where() {
        if (plan == null) return "";
        return " (stopped at step " + (plan.index() + 1) + " of " + plan.size() + ": " + plan.current() + ")";
    }

    private void add(String s) {
        hist.add(s);
        while (hist.size() > HISTORY) hist.remove(0);
    }
}
