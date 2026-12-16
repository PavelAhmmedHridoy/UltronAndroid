package com.ultron.app;

import android.app.Service;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * Phone Control: a switch-on-and-wait session that lets Ultron's chat and voice AI operate the phone.
 *
 * While the session is ON this service sits idle (nothing is touched). When the chat or voice AI calls its
 * control_phone tool, the goal is queued here; the worker then repeats: read the screen (through
 * UltronAccessibilityService) -> ask the AI for ONE next action -> perform it, until the job is done, the
 * step limit is hit, the screen is stuck, or the user stops it. It then goes back to waiting for the next
 * command, until the user turns Phone Control off.
 *
 * Always-on safety: a Stop pill stays on screen (the session refuses to start without it). While a task
 * runs, tapping it stops the task; while idle, tapping it turns Phone Control off. The notification has
 * "Stop task" and "Turn off". Accessibility actions are only allowed while a task is actually running,
 * there is a step cap, and Ultron never types into password fields. Only the text description of the
 * screen is sent to the AI (no screenshots).
 */

abstract class AgentServiceP1 extends Service {
    static final String ACTION_STOP = "com.ultron.app.AGENT_STOP";

     // turn Phone Control off
    static final String ACTION_CANCEL = "com.ultron.app.AGENT_CANCEL";

 // stop the current task only

    /** True while Phone Control is switched on (idle or working). */
    static volatile boolean running = false;

    /** True while a task is being carried out. */
    static volatile boolean busy = false;

    static volatile int step = 0;

    /** Result of the last finished job, for App Interaction feedback. */
    static volatile String lastResult = "";

    static volatile boolean lastOk = false;

    static volatile int tasksDone = 0;

    static volatile String liveNote = "";

    static final LinkedBlockingQueue<String> QUEUE = new LinkedBlockingQueue<String>();

    static final int NOTE_ID = 7304;

    static final String CHANNEL = "ultron_agent_v1";

    static final int MAX_STEPS = 40;

    /** Lets the chat screen show what a job did, so a failure is never silent. Set by ChatActivity while open. */
    interface ResultListener {
        void onResult(String text);
    }

    static volatile ResultListener resultListener = null;

    static final String QUIET_TAG = "[[quiet]]";

    static final String ASSIST_TAG = "[[assist]]";

    boolean jobToChat = true;

    boolean jobFromAssistant = false;

    static final int HISTORY = 6;

    static final String SYSTEM =
        "You operate an Android phone for its owner, one action at a time. The owner has already approved "
        + "this task, so never ask questions or for confirmation; just do it. Each turn you get the GOAL, a "
        + "numbered text description of the CURRENT screen, and your recent actions with their results. "
        + "Reply with exactly ONE JSON object and nothing else (no markdown, no code fences):\n"
        + "{\"action\":\"open_app\",\"app\":\"YouTube\"}\n"
        + "{\"action\":\"click\",\"id\":3}\n"
        + "{\"action\":\"type\",\"id\":5,\"text\":\"hello\"}\n"
        + "{\"action\":\"scroll\",\"dir\":\"down\"}  (dir is down or up)\n"
        + "{\"action\":\"back\"}  {\"action\":\"home\"}  {\"action\":\"wait\"}\n"
        + "{\"action\":\"done\",\"message\":\"short summary\"}  {\"action\":\"fail\",\"message\":\"why\"}\n"
        + "Add a short \"why\" to every action. Element numbers are only valid for the CURRENT screen; use "
        + "them exactly as shown. Use the fewest steps. To search: click the search field if needed, type, "
        + "then click the search button or a suggestion. If the screen does not change, try another way. "
        + "Never enter passwords, card numbers or one-time codes: if the task needs them, reply fail. "
        + "Reply done as soon as the goal is achieved.";

    Handler main = new Handler(Looper.getMainLooper());

    volatile boolean sessionStop = false;

    volatile boolean taskStop = false;

    volatile String noteText = "Ready. Tell Ultron what to do in chat or by voice.";

    String lastSummary = "";

    Thread worker;

    WindowManager wm;

    TextView pill;

    WindowManager.LayoutParams pillLp;

    void postToChat(String text) {
        ResultListener l = resultListener;
        if (l == null || text == null || text.length() == 0) return;
        String icon = !PageGuard.isFailure(text) ? "\u2713 " : (text.startsWith("Stopped") ? "\u25A0 " : "\u26A0 ");
        l.onResult(icon + text);
    }

    static JSONObject phoneDecl() throws Exception {
        JSONObject props = new JSONObject().put("goal", new JSONObject().put("type", "STRING")
            .put("description", "ONE sentence with EVERY step the user asked for, in order, e.g. Open YouTube, search for lo-fi music, play the first video and subscribe to the channel"));
        return new JSONObject().put("name", "control_phone")
            .put("description", "Operate the user's phone for them: open apps, search or play things inside apps, "
                + "tap, scroll, type. Call ONLY when the user asks you to DO something on the phone. Never call "
                + "it for questions you can answer yourself.")
            .put("parameters", new JSONObject().put("type", "OBJECT").put("properties", props)
                .put("required", new JSONArray().put("goal")));
    }

    /** Tools offered to the AI: calling is always available, phone control only while it is ON. */
    static JSONArray decls() throws Exception {
        JSONArray d = new JSONArray();
        if (running) d.put(phoneDecl());
        d.put(EmergencyCall.decl());
        AssistantTools.addDecls(d);
        return d;
    }

    /** toChat=false: the caller (the App Interaction panel) shows the result itself. */
    static boolean submit(String goal, boolean toChat) {
        if (!running || goal == null || goal.trim().length() == 0) return false;
        AdSkipper.note(goal);
        QUEUE.offer((toChat ? "" : QUIET_TAG) + goal.trim());
        return true;
    }

    // ---------- what chat and voice call ----------

    /** Queues a job for the phone. Returns false when Phone Control is off. */
    static boolean submit(String goal) {
        return submit(goal, true);
    }

    static boolean submitAssistant(String goal) {
        if (!running || goal == null || goal.trim().length() == 0) return false;
        AdSkipper.note(goal);
        QUEUE.offer(ASSIST_TAG + goal.trim());
        return true;
    }

    static String phoneRules() {
        if (running) {
            return "\n\nPHONE CONTROL is ON. When the user asks you to DO something on their phone (open an app, "
                + "search or play something inside an app, tap, scroll, type, change a setting), CALL the "
                + "control_phone function with ONE sentence that includes EVERY step the user asked for, in the same order, never dropping a step, and add one short "
                + "confirming sentence. Never call it for a question you can answer yourself.";
        }
        return "\n\nPHONE CONTROL is OFF. If the user asks you to operate their phone (open apps, tap, type, "
            + "search inside apps), say you can do that once they switch on Phone Control in Settings, "
            + "Manage Apps. Do not pretend to have done it.";
    }

    /** System-prompt addition for chat and voice, depending on whether Phone Control is on. */
    static String chatRules() {
        return phoneRules() + EmergencyCall.rules() + AssistantTools.rules();
    }

    /** Chat call with only the phone tool (used by the Home voice screen). Run on a background thread. */
    static String generate(Context appCtx, String key, String model, JSONArray contents, String system, float temp) throws Exception {
        JSONObject body = new JSONObject();
        body.put("contents", contents);
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", Profile.addTo(appCtx, system)))));
        body.put("generationConfig", new JSONObject().put("temperature", (double) temp));
        body.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations",
            decls())));
        String resp;
        try {
            resp = Api.call("POST", "models/" + model + ":generateContent", key, body.toString());
        } catch (Api.ApiException e) {
            if (e.code != 400) throw e;
            return Api.generate(key, model, contents, system, temp);
        }
        StringBuilder text = new StringBuilder();
        StringBuilder toolNotes = new StringBuilder();
        boolean called = false;
        String calling = "";
        JSONArray cands = new JSONObject(resp).optJSONArray("candidates");
        if (cands != null && cands.length() > 0) {
            JSONObject content = cands.getJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject p = parts.getJSONObject(i);
                    text.append(p.optString("text", ""));
                    if (appCtx != null) {
                        String tr = AssistantTools.handle(appCtx, p.optJSONObject("functionCall"));
                        if (tr != null) toolNotes.append(tr).append(' ');
                    }
                    JSONObject cf = p.optJSONObject("functionCall");
                    if (cf != null && EmergencyCall.NAME.equals(cf.optString("name")) && appCtx != null) {
                        JSONObject ca = cf.optJSONObject("args");
                        calling = EmergencyCall.place(appCtx, ca == null ? "" : ca.optString("name", ""));
                    }
                    JSONObject fc = p.optJSONObject("functionCall");
                    if (fc != null && "control_phone".equals(fc.optString("name"))) {
                        JSONObject args = fc.optJSONObject("args");
                        if (args != null && submit(args.optString("goal", ""))) called = true;
                    }
                }
            }
        }
        String said = text.toString().trim();
        if (toolNotes.length() > 0) said = said.length() == 0 ? toolNotes.toString().trim() : said + " " + toolNotes.toString().trim();
        if (calling.length() > 0) return calling;
        if (said.length() == 0) {
            if (called) return "On it.";
            return Api.generate(key, model, contents, system, temp);
        }
        return said;
    }
}
