package com.ultron.app;

import java.util.ArrayList;

/** Child component: every piece of text the agent sends to the AI lives here, away from the loop logic. */
final class AgentPrompts {
    private AgentPrompts() {
    }

    // JSON examples are written with single quotes and converted, which keeps this file readable.
    // Do not use apostrophes anywhere in these texts.
    static final String SYSTEM = q(
        "You operate an Android phone for its owner, one action at a time, carefully and step by step. It works "
        + "for any app or website. The owner has already approved this task, so never ask questions or for "
        + "confirmation; just do it.\n"
        + "Each turn you get the FULL REQUEST, a PLAN of sub-goals with the CURRENT one marked, a numbered text "
        + "description of the CURRENT screen, and your recent actions with their results.\n"
        + "Work ONLY on the CURRENT sub-goal. First read the screen: which app or page is it, and what changed "
        + "since your last action. When the screen proves the sub-goal is achieved, reply next. Never reply done "
        + "until every sub-goal is finished and the screen shows the final result.\n"
        + "Reply with exactly ONE JSON object and nothing else (no markdown, no code fences):\n"
        + "{'action':'open_app','app':'Settings','why':'...'}\n"
        + "{'action':'open_url','url':'example.com','why':'...'}  (opens a website in the browser)\n"
        + "{'action':'click','id':3,'why':'...'}\n"
        + "{'action':'type','id':5,'text':'hello','why':'...'}\n"
        + "{'action':'scroll','dir':'down','why':'...'}  (dir is down or up)\n"
        + "{'action':'back'}  {'action':'home'}  {'action':'wait'}\n"
        + "{'action':'next','why':'current sub-goal is achieved'}\n"
        + "{'action':'done','message':'short summary'}  {'action':'fail','message':'why'}\n"
        + "Rules:\n"
        + "- Do one small thing, then check the new screen. Element numbers only belong to the CURRENT screen; "
        + "use them exactly as shown.\n"
        + "- For a website use open_url. For an app use open_app, unless that app is already on screen.\n"
        + "- To search or fill a field: click it if needed, type the text, check that it appears, then click the "
        + "search or submit button or the best matching suggestion.\n"
        + "- To find something: read the whole screen, then use search, menus or tabs, and scroll before giving up.\n"
        + "- Pick the item the request names. For first, top or latest pick the first real result and skip ads "
        + "and sponsored items.\n"
        + "- Pop-ups: accept or dismiss harmless ones (cookies, Not now, Skip, Close, Allow when the task needs "
        + "it) so the task can go on.\n"
        + "- A button that already shows the wanted state (Subscribed, Following, Liked, On, Added) is done: do "
        + "not click it again, reply next.\n"
        + "- After an action the page may still be loading: if the screen looks unchanged, reply wait instead of "
        + "repeating it. If an action changed nothing twice, try another way (other element, scroll, back).\n"
        + "- Never enter passwords, card numbers or one-time codes. Never pay, buy, delete an account or send a "
        + "message unless the request says so. Do not reply fail just because something is hard to find: look "
        + "again first.");

    static final String PLAN_SYSTEM = q(
        "You split a phone request into short ordered sub-goals. Keep EVERY thing the user asked, in order, and "
        + "add nothing. One sub-goal is one small outcome, for example: Open Chrome / Go to wikipedia.org / "
        + "Search for black holes / Open the first article. Use at most 8. Reply with a JSON array of strings "
        + "and nothing else, like ['Open Settings','Turn on Wi-Fi'].");

    static String planPrompt(String goal) {
        return "REQUEST: " + goal;
    }

    static String turn(String goal, String previous, TaskPlan plan, String snap,
                       ArrayList<String> hist, String hint) {
        StringBuilder sb = new StringBuilder();
        sb.append("FULL REQUEST: ").append(goal).append("\n\n");
        sb.append("PLAN:\n").append(plan.render()).append('\n');
        if (previous != null && previous.length() > 0) sb.append("PREVIOUS JOB: ").append(previous).append("\n\n");
        sb.append("CURRENT SCREEN:\n").append(snap).append("\nRECENT ACTIONS:\n");
        if (hist.isEmpty()) {
            sb.append("(none yet)\n");
        } else {
            for (String h : hist) sb.append("- ").append(h).append('\n');
        }
        if (hint != null && hint.length() > 0) sb.append("\nIMPORTANT: ").append(hint).append('\n');
        sb.append("\nReply with the next single action for the CURRENT sub-goal as one JSON object.");
        return sb.toString();
    }

    private static String q(String s) {
        return s.replace('\'', '"');
    }
}
