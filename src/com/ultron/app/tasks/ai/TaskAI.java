package com.ultron.app;

import android.app.Activity;
import android.content.Context;

import java.util.ArrayList;

/** Lets Ultron create tasks from chat/voice, ring the alarm, and answer the task's question when it rings. */

final class TaskAI extends TaskAIP2 {
    /** Answers the task's question, saves it, and updates the notification. Run on a background thread. */
    static boolean fulfil(Context c, long id, boolean loud) {
        synchronized (RUNNING) {
            if (!RUNNING.add(id)) return false;
        }
        try {
            Task t = TaskStore.find(c, id);
            if (t == null || t.done || t.question.isEmpty() || Store.key(c).isEmpty()) return false;
            String ans = answer(c, t);
            t = TaskStore.find(c, id);
            if (t == null) return false;
            t.answer = ans;
            TaskStore.update(c, t);
            if (!t.done) ring(c, t, ans, true);
            if (loud && Store.voiceReply(c)) speak(c, t.title + ". " + ans);
            return true;
        } catch (Exception e) {
            Task t = TaskStore.find(c, id);
            if (t != null && !t.done) {
                ring(c, t, "Couldn't reach Gemini just now. Open Ultron and I will answer: " + t.question, true);
            }
            return false;
        } finally {
            synchronized (RUNNING) {
                RUNNING.remove(id);
            }
        }
    }

    /** On opening the Tasks page: answer any alarm that rang while the phone was offline. */
    static void catchUp(final Activity a, final Runnable done) {
        if (Store.key(a).isEmpty()) return;
        final ArrayList<Long> ids = new ArrayList<Long>();
        long now = System.currentTimeMillis();
        for (Task t : TaskStore.load(a)) {
            if (!t.done && t.due > 0 && t.due <= now && !t.question.isEmpty() && t.answer.isEmpty()) ids.add(t.id);
        }
        if (ids.isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean any = false;
                for (long id : ids) any |= fulfil(a.getApplicationContext(), id, false);
                if (any) a.runOnUiThread(done);
            }
        }).start();
    }
}
