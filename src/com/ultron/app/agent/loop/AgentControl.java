package com.ultron.app;

import android.app.Activity;
import android.content.Context;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Ultron the manager reads what you wrote and picks who handles it:
 *   ask     -> Ask AI answers
 *   task    -> Task AI creates the reminder or task
 *   project -> the company (HR, team leaders, workers) takes it as long work
 * The reply is saved in the Agent chat by this class, so it is never lost if you leave the screen.
 */
final class AgentControl {
    static final String ASK = "ask";
    static final String TASK = "task";
    static final String PROJECT = "project";
    static final String DEVICE = "device";
    static final String TRADE = "trade";
    static final String EMAIL = "email";

    interface Done {
        void onDone(String route);
    }

    private static final String ROUTER =
        "You are the manager of a personal assistant app. Pick exactly one worker for the user's message.\n"
            + "ask: the user wants an answer or help right now (explain, what, why, how, write, translate, calculate, advice).\n"
            + "task: the user wants something remembered or done at a time: an alarm, a reminder, a to-do.\n"
            + "device: the user wants something DONE ON THE PHONE ITSELF: open an app, tap, scroll, type, search or play inside an app, change a setting, or create/open something inside an app on the screen.\n"
            + "trade: the user asks about stocks, shares, tickers, the stock market, a portfolio, or to analyze, buy or sell a stock.\n"
            + "email: the user wants to check, read, reply to, write or send an email.\n"
            + "project: a big goal that needs a whole team and a lot of work over time (launch a product, build an app or "
            + "game, plan a business, research a subject deeply, write a book). Project is only text/document work done inside this app, never operating the phone.\n"
            + "If unsure choose ask. Reply with ONLY a JSON object, no markdown: {\"route\":\"ask|task|device|trade|email|project\"}";

    private AgentControl() {
    }

    static void command(final Activity a, final String text, final Done cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String route = ASK;
                String reply;
                try {
                    if (Store.key(a).isEmpty()) {
                        throw new IllegalStateException("No AI key connected. Add it in Settings > API & Connection.");
                    }
                    route = route(a, text);
                    if (TASK.equals(route)) reply = addTask(a, text);
                    else if (DEVICE.equals(route)) reply = runOnPhone(a, text);
                    else if (TRADE.equals(route)) reply = TradeCommands.handle(a, text);
                    else if (EMAIL.equals(route)) reply = EmailCommands.handle(a, text);
                    else if (PROJECT.equals(route)) reply = startProject(a, text);
                    else reply = "\uD83D\uDCAC Ask AI" + (routeNote.isEmpty() ? "" : " (" + routeNote + ")") + "\n" + ask(a, text);
                } catch (Throwable t) {
                    WorkerLog.err(a, "agent command", t);
                    reply = "\u26A0\uFE0F " + friendly(t);
                }
                OrgStore.post(a, "model", reply);
                final String r = route;
                a.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!a.isFinishing()) cb.onDone(r);
                    }
                });
            }
        }).start();
    }

    static volatile String routeNote = "";

    /** Obvious phone commands never need the AI to decide. */
    static boolean looksLikePhone(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        if (t.matches("^(please |ultron |hey |can you |could you |now )*(open|launch|tap|click|press|scroll|swipe|type|"
            + "go to|go back|go home|search|play|turn on|turn off|switch on|switch off|install|uninstall|take a screenshot)\\b.*")) {
            return true;
        }
        return t.contains("on my phone") || t.contains("on the phone") || t.contains("on my screen")
            || t.contains("on my device") || t.matches(".*\\b(open|launch)\\b.*\\b(app|youtube|whatsapp|chrome|"
            + "instagram|facebook|telegram|settings|camera|gallery|termux)\\b.*");
    }

    static String route(Context c, String text) {
        routeNote = "";
        if (TradeCommands.looksLikeTrade(text)) return TRADE;
        if (EmailCommands.looksLikeEmail(text)) return EMAIL;
        if (looksLikePhone(text)) return DEVICE;
        try {
            String raw = Api.generate(Store.key(c), Store.model(c), Api.single(text), ROUTER, 0.1f);
            int i = raw.indexOf('{');
            int j = raw.lastIndexOf('}');
            if (i >= 0 && j > i) {
                String r = new JSONObject(raw.substring(i, j + 1)).optString("route", ASK).trim().toLowerCase(Locale.ROOT);
                if (TASK.equals(r) || PROJECT.equals(r) || DEVICE.equals(r) || TRADE.equals(r) || EMAIL.equals(r)) return r;
            } else {
                routeNote = "I could not read my own routing answer, so I used Ask AI.";
            }
        } catch (Exception e) {
            routeNote = "Routing failed (" + (e.getMessage() == null ? "error" : e.getMessage()) + "), so I used Ask AI.";
        }
        return ASK;
    }

    // ---------- Ask AI ----------

    static String ask(Context c, String question) throws Exception {
        String sys = Persona.system(c) + "\n\nYou are answering for Ultron, the manager, on the owner's behalf. "
            + "Answer clearly and keep it short.";
        String answer = Api.generate(Store.key(c), Store.model(c), Api.single(question), sys, Store.temp(c));
        if (answer == null || answer.startsWith("(No reply")) {
            throw new IllegalStateException("The AI sent an empty reply. Try again, or pick another model.");
        }
        return answer.trim();
    }

    // ---------- Task AI ----------

    static String addTask(final Activity a, String text) throws Exception {
        String raw = Api.generate(Store.key(a), Store.model(a), Api.single(text), TaskAI.parserPrompt(), 0.2f);
        Task t = TaskAI.parse(raw);
        if (t == null) throw new IllegalStateException("I could not turn that into a task. Try adding a time, e.g. tomorrow 8 am.");
        TaskStore.add(a, t);
        if (t.remind) {
            a.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    TaskAI.askPermission(a);
                }
            });
        }
        String line = (t.remind ? "\u23F0 Task AI set an alarm: " : "\u2713 Task AI added: ") + t.title
            + " \u00B7 " + TaskStore.describe(t.due);
        if (!t.question.isEmpty()) line += "\nI will answer at that time: " + t.question;
        return line;
    }

    // ---------- the phone ----------

    static String runOnPhone(Context c, String goal) {
        if (!Store.phoneControl(c)) {
            return "I can do that on your phone, but Phone Control is off. Turn it on in Settings > Manage Apps, "
                + "then send this again.";
        }
        if (!AgentService.running) {
            AgentService.ensure(c);
            return "Phone Control is switched on but not running yet. Make sure Accessibility and "
                + "\"Display over other apps\" are allowed for Ultron, then send this again.";
        }
        if (!AgentService.submit(goal, true)) return "I could not start that on the phone. Try again.";
        return "\u25B6 Working on your phone now. The screen will change by itself. "
            + "The red Stop pill on screen stops me any time. I will write the result here.";
    }

    // ---------- the company ----------

    static String startProject(Context c, String goal) {
        OrgNode old = OrgStore.root(c);
        if (old != null && old.status != OrgNode.DONE) {
            throw new IllegalStateException("I am already running a project: " + old.title
                + "\nSay \"pause\" to stop it, or tap + (top right) to start fresh once it is paused.");
        }
        OrgStore.create(c, goal);
        OrgService.start(c);
        return "Understood, this is a company project. I am listing what is needed and giving the parts to my HR heads. "
            + "They split the work with their team leaders, workers do it, testers check every section, and everyone "
            + "confirms upward to me. You can close the app. I will report here. Say \"status\" any time.";
    }

    private static String friendly(Throwable t) {
        if (t instanceof Api.ApiException) {
            int code = ((Api.ApiException) t).code;
            if (code == 401 || code == 403) return "Your key was rejected. Check it in Settings.";
            if (code == 429) return "Rate limit reached. Wait a moment, or pick another model.";
            if (code == 404) return "This model is not available. Pick another one in Settings.";
        }
        String m = t.getMessage();
        return m == null || m.isEmpty() ? "Something went wrong. Try again." : m;
    }
}
