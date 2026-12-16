package com.ultron.app;

import android.app.Activity;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.TimeZone;

/** Lets Ultron create tasks from chat/voice, ring the alarm, and answer the task's question when it rings. */

abstract class TaskAIP1 {
    static final String TAG = "[[TASK";

    static final HashSet<Long> RUNNING = new HashSet<Long>();

    static final String SCHEMA =
        "{\"title\": short imperative string, \"notes\": string (may be empty), "
        + "\"due\": \"yyyy-MM-dd HH:mm\" in the user's local time, or \"\" if no time was given, "
        + "\"ask\": the exact question or job the user wants answered when the alarm rings "
        + "(e.g. \"What is the capital of France?\", \"Give me 3 tips for my interview\"), or \"\" for a plain reminder}. "
        + "If only a date is given use 09:00. If only a time is given use its next occurrence. "
        + "Resolve words like today, tomorrow, next Monday, in 2 hours. Write in the user's language." + LiveTasks.SCHEMA_EXTRA;

    static String now() {
        return new SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm", Locale.US).format(new Date())
            + " (" + TimeZone.getDefault().getID() + ")";
    }

    /** Used by the Tasks page: always makes one task. */
    static String parserPrompt() {
        return "You are the task parser inside a personal assistant app. Convert the user's message into ONE task. "
            + "Reply with ONLY a JSON object, no markdown fences. Schema: " + SCHEMA
            + " Current local date and time: " + now() + ".";
    }

    /** Backup judge for chat: says {"none":true} when the message is not a task request. */
    static String fallbackPrompt() {
        return "You are the intent judge inside a personal assistant app. Decide if the message is a TASK: the user wants "
            + "something done, remembered or delivered LATER or on a schedule (remind me, remember me, remember to, "
            + "don't let me forget, set an alarm, wake me, timer, schedule, add a task or to-do, note to self, "
            + "answer or tell me something at a given time). If it is a TASK reply with ONLY a JSON object with this schema: "
            + SCHEMA + " If it is a QUESTION or normal chat (explain, what, why, how, write, translate, calculate, advice) "
            + "reply with ONLY {\"none\":true}. A time, a date or the word task inside a question does NOT make it a task. "
            + "No markdown fences. Current local date and time: " + now() + ".";
    }

    /** Added to the chat system prompt so Ultron routes every message like an agent. */
    static String chatRules() {
        return "\n\nTASK ROUTING (decide silently for every message, like an agent):\n"
            + "A message is a TASK when the user wants something done, remembered or delivered LATER or on a schedule: "
            + "remind me, remember me, remember to, don't let me forget, set an alarm, wake me, timer, schedule, "
            + "add a task or to-do, note to self, ping me, tell me or answer something at a given time, every day, "
            + "tomorrow, at 5 pm, in 10 minutes.\n"
            + "A message is a QUESTION when the user wants an answer or help right now: explain, what, why, how, write, "
            + "translate, calculate, chat, opinions, advice. A time, a date, a deadline or the word task inside a question "
            + "does NOT make it a task (for example 'what is a task scheduler', 'how long is a 5 minute timer').\n"
            + "If it is a TASK: create it and confirm in one short sentence, then add as the very last line exactly: "
            + TAG + " {json}]] where json follows this schema: " + SCHEMA + "\n"
            + "If it is a QUESTION: just answer it and add no task line. If unsure, answer and create nothing. "
            + "Never say you cannot set reminders or alarms. Current local date and time: " + now() + ".";
    }

    static String clean(String s) {
        if (s == null) return "";
        String t = s.trim();
        return "null".equalsIgnoreCase(t) ? "" : t;
    }

    static Task parse(String raw) {
        if (raw == null) return null;
        int a = raw.indexOf('{');
        int b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JSONObject o = new JSONObject(raw.substring(a, b + 1));
            if (o.optBoolean("none", false)) return null;
            Task t = new Task();
            t.title = clean(o.optString("title"));
            if (t.title.isEmpty()) return null;
            t.notes = clean(o.optString("notes"));
            t.question = clean(o.optString("ask"));
            String due = clean(o.optString("due"));
            if (!due.isEmpty()) {
                try {
                    t.due = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(due).getTime();
                } catch (Exception e) {
                    t.due = 0;
                }
            }
            t.remind = t.due > System.currentTimeMillis();
            LiveTasks.read(o, t);
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean looksLikeTask(String s) {
        return s != null && s.toLowerCase(Locale.ROOT).matches(
            "(?s).*(remind|remember (me|to)|don'?t (let me )?forget|note to self|alarm|wake me|wake up|timer|schedule|"
            + "to-?do|task|ping me|alert me|notify|every (day|morning|night|week)|tonight|tomorrow|"
            + "\\d\\s?(am|pm)|at \\d{1,2}([:.]\\d\\d)?|in \\d+ ?(min|hour|sec|day)).*");
    }

    static void askPermission(Activity a) {
        Reminders.ensureChannel(a);
        if (Build.VERSION.SDK_INT >= 33
            && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7101);
        }
    }

    /**
     * Chat hook (call on a background thread). Removes the hidden task line from the reply, creates the task
     * and returns the text to show. If the model forgot the line, a second quick call parses the request.
     */
    static String process(final Activity a, String key, String model, String userText, String reply) {
        String original = reply == null ? "" : reply;
        String shown = original;
        Task t = null;
        int i = original.lastIndexOf(TAG);
        if (i >= 0) {
            int j = original.indexOf("]]", i);
            String json = j > i ? original.substring(i + TAG.length(), j) : original.substring(i + TAG.length());
            String rest = j > i ? original.substring(j + 2) : "";
            shown = (original.substring(0, i) + rest).trim();
            t = parse(json);
        }
        if (t == null && looksLikeTask(userText)) {
            try {
                t = parse(Api.generate(key, model, Api.single(userText), fallbackPrompt(), 0.2f));
            } catch (Exception e) {
                t = null;
            }
        }
        if (t == null) return shown.isEmpty() ? original : shown;
        TaskStore.add(a, t);
        if (t.remind) {
            a.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    askPermission(a);
                }
            });
        }
        String line = (t.remind ? "⏰ Alarm set: " : "✓ Task added: ") + t.title
            + " · " + TaskStore.describe(t.due);
        if (!t.question.isEmpty()) line += "\nI will answer at that time: " + t.question;
        return shown.isEmpty() ? line : shown + "\n\n" + line;
    }

    static String confirm(Task t) {
        String line = (t.remind ? "\u23F0 Alarm set: " : "\u2713 Task added: ") + t.title
            + " \u00B7 " + TaskStore.describe(t.due);
        if (!t.question.isEmpty()) line += "\nI will answer aloud at that time: " + t.question;
        if (t.every > 0) line = LiveTasks.confirm(t);
        return line;
    }
}
