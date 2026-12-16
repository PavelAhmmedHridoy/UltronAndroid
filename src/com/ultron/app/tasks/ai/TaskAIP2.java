package com.ultron.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/** Lets Ultron create tasks from chat/voice, ring the alarm, and answer the task's question when it rings. */

abstract class TaskAIP2 extends TaskAIP1 {
    /** Chat call with real function calling, so Ultron reliably creates tasks. Run on a background thread. */
    static String chat(final Activity a, String key, String model, JSONArray contents, String system,
                       float temp, String userText) throws Exception {
        JSONObject props = new JSONObject()
            .put("title", new JSONObject().put("type", "STRING").put("description", "short imperative title"))
            .put("notes", new JSONObject().put("type", "STRING").put("description", "extra details, may be empty"))
            .put("due", new JSONObject().put("type", "STRING").put("description",
                "alarm time as yyyy-MM-dd HH:mm in the user's local time; empty if no time was given"))
            .put("ask", new JSONObject().put("type", "STRING").put("description",
                "question or job Ultron must answer aloud when the alarm rings; empty for a plain reminder"));
        LiveTasks.addProps(props);
        JSONObject decl = new JSONObject().put("name", "create_task")
            .put("description", "Create a task, reminder or alarm in the user's Ultron app. Call ONLY when the user wants "
                + "something done, remembered or delivered later or on a schedule (remind me, remember me, set an alarm, "
                + "add a task, note to self, answer X at a given time). NEVER call it for a question that merely mentions "
                + "a time or the word task. Current local time: " + now())
            .put("parameters", new JSONObject().put("type", "OBJECT").put("properties", props)
                .put("required", new JSONArray().put("title")));
        String sys = system + "\n\nIf the message is a TASK, CALL the create_task function (do not write a TASK line) "
            + "and add one short confirming sentence. If it is a QUESTION, answer it and do not call any function.";
        sys = sys + AgentService.chatRules();
        sys = sys + LiveTasks.chatHint();
        sys = sys + Lang.aiRule(a);
        JSONArray decls = new JSONArray().put(decl);
        if (AgentService.running) decls.put(AgentService.phoneDecl());
        decls.put(EmergencyCall.decl());
        AssistantTools.addDecls(decls);
        JSONObject body = new JSONObject();
        body.put("contents", contents);
        body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys))));
        body.put("generationConfig", new JSONObject().put("temperature", (double) temp));
        body.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations", decls)));
        String resp;
        try {
            resp = Api.call("POST", "models/" + model + ":generateContent", key, body.toString());
        } catch (Api.ApiException e) {
            if (e.code != 400) throw e;
            return process(a, key, model, userText, Api.generate(key, model, contents, system, temp));
        }
        StringBuilder text = new StringBuilder();
        ArrayList<Task> made = new ArrayList<Task>();
        ArrayList<String> goals = new ArrayList<String>();
        ArrayList<String> calls = new ArrayList<String>();
        ArrayList<String> toolNotes = new ArrayList<String>();
        JSONArray cands = new JSONObject(resp).optJSONArray("candidates");
        if (cands != null && cands.length() > 0) {
            JSONObject content = cands.getJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject p = parts.getJSONObject(i);
                    text.append(p.optString("text", ""));
                    JSONObject fc = p.optJSONObject("functionCall");
                    String tr = AssistantTools.handle(a, fc);
                    if (tr != null) toolNotes.add(tr);
                    if (fc != null && EmergencyCall.NAME.equals(fc.optString("name"))) {
                        JSONObject ca = fc.optJSONObject("args");
                        calls.add(ca == null ? "" : ca.optString("name", "").trim());
                    }
                    if (fc != null && "control_phone".equals(fc.optString("name"))) {
                        JSONObject pa = fc.optJSONObject("args");
                        String pg = pa == null ? "" : pa.optString("goal", "").trim();
                        if (pg.length() > 0) goals.add(pg);
                    }
                    if (fc != null && "create_task".equals(fc.optString("name"))) {
                        JSONObject args = fc.optJSONObject("args");
                        Task t = parse(args == null ? "" : args.toString());
                        if (t != null) made.add(t);
                    }
                }
            }
        }
        String said = text.toString().trim();
        if (made.isEmpty() && goals.isEmpty() && calls.isEmpty() && toolNotes.isEmpty()) {
            if (said.isEmpty()) said = Api.generate(key, model, contents, system, temp);
            return process(a, key, model, userText, said);
        }
        int k = said.indexOf(TAG);
        if (k >= 0) said = said.substring(0, k).trim();
        StringBuilder out = new StringBuilder(said.isEmpty() ? "Consider it done." : said);
        for (String n : toolNotes) out.append("\n\n\u2713 ").append(n);
        for (String g : goals) {
            if (AgentService.submit(g)) out.append("\n\n\u25B6 Working on your phone: ").append(g);
            else out.append("\n\nPhone Control is off. Turn it on in Settings \u2192 Manage Apps.");
        }
        boolean alarm = false;
        for (String w : calls) out.append("\n\n").append(EmergencyCall.place(a, w));
        for (Task t : made) {
            TaskStore.add(a, t);
            alarm |= t.remind;
            out.append("\n\n").append(confirm(t));
        }
        if (alarm) {
            a.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    askPermission(a);
                }
            });
        }
        return out.toString();
    }

    // ---------- alarm time ----------

    /** The app icon, shrunk for notifications. */
    static Bitmap largeIcon(Context c) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            Bitmap b = BitmapFactory.decodeResource(c.getResources(), R.drawable.app_icon, o);
            return b == null ? null : Bitmap.createScaledBitmap(b, 192, 192, true);
        } catch (Throwable e) {
            return null;
        }
    }

    static int nid(long id) {
        return (int) (id ^ (id >>> 32));
    }

    /** Posts (or updates) the alarm notification. quiet = update without ringing again. */
    static void ring(Context c, Task t, String text, boolean quiet) {
        Reminders.ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent open = new Intent(c, TasksActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent tap = PendingIntent.getActivity(c, nid(t.id), open, flags);
        String body = text != null ? text : (t.notes.isEmpty() ? "Reminder from Ultron" : t.notes);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, Reminders.CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_ultron)
            .setColor(Theme.CYAN)
            .setLargeIcon(largeIcon(c))
            .setContentTitle(t.title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setOnlyAlertOnce(quiet)
            .setCategory(Notification.CATEGORY_ALARM);
        if (Build.VERSION.SDK_INT < 26 && !quiet) {
            b.setPriority(Notification.PRIORITY_HIGH);
            b.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            b.setVibrate(new long[]{0, 400, 200, 400, 200, 600});
        }
        try {
            nm.notify(nid(t.id), b.build());
        } catch (Exception e) {
            // notifications blocked
        }
    }

    static String answer(Context c, Task t) throws Exception {
        String prompt = "Task: " + t.title + (t.notes.isEmpty() ? "" : " (" + t.notes + ")")
            + "\nQuestion to answer now: " + t.question + "\nCurrent time: " + now();
        String sys = Persona.system(c) + "\n\nThis answer pops up as a phone alarm notification at the time the user "
            + "chose. Answer the question directly and correctly. Plain text only, no markdown, at most 120 words.";
        String r = Api.generate(Store.key(c), Store.model(c), Api.single(prompt), sys, 0.6f);
        if (r.startsWith("(No reply")) throw new Exception("empty reply");
        return r.replace("**", "").replace("##", "").trim();
    }

    /** Reads text aloud with the voice settings from Settings. Safe to call from any thread. */
    static void speak(final Context c, String text) {
        String s = Voice.clean(text);
        if (s.isEmpty()) return;
        final String say = s.length() > 900 ? s.substring(0, 900) : s;
        final Context app = c.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                final TextToSpeech[] box = new TextToSpeech[1];
                try {
                    box[0] = new TextToSpeech(app, new TextToSpeech.OnInitListener() {
                        @Override
                        public void onInit(int status) {
                            final TextToSpeech t = box[0];
                            if (t == null) return;
                            if (status != TextToSpeech.SUCCESS) {
                                t.shutdown();
                                return;
                            }
                            if (t.setLanguage(Locale.getDefault()) < 0) t.setLanguage(Locale.US);
                            t.setPitch(Store.pitch(app));
                            t.setSpeechRate(Store.rate(app));
                            t.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                @Override
                                public void onStart(String id) {
                                }

                                @Override
                                public void onDone(String id) {
                                    t.shutdown();
                                }

                                @Override
                                public void onError(String id) {
                                    t.shutdown();
                                }
                            });
                            t.speak(say, TextToSpeech.QUEUE_FLUSH, null, "ultron_alarm");
                        }
                    });
                } catch (Exception e) {
                    // no speech engine
                }
            }
        });
    }
}
