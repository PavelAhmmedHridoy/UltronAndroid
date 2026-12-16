package com.ultron.app;

import android.content.Context;

import java.util.ArrayList;

/** Builds the morning briefing from the owner's own data: tasks, what was held back overnight, memory. */
final class Briefing {
    private Briefing() {
    }

    static String build(Context c) throws Exception {
        StringBuilder in = new StringBuilder();
        in.append("Current time: ").append(TaskAI.now()).append('\n');
        in.append(Memory.block(c));
        if (EmailConfig.configured(c) && EmailConfig.share(c)) EmailReader.refreshNow(c);
        in.append(CalendarReader.block(c));
        in.append(EmailReader.block(c));

        long end = TaskStore.dayStart(System.currentTimeMillis()) + 24L * 3600 * 1000;
        ArrayList<Task> tasks = TaskStore.load(c);
        StringBuilder t = new StringBuilder();
        for (Task k : tasks) {
            if (k.done) continue;
            if (k.due == 0 || k.due < end) {
                t.append("- ").append(k.title);
                if (k.due > 0) t.append(" (").append(TaskStore.describe(k.due)).append(')');
                t.append('\n');
            }
        }
        in.append("\nOPEN TASKS DUE TODAY OR OVERDUE OR UNDATED:\n").append(t.length() == 0 ? "(none)\n" : t.toString());

        ArrayList<String> held = Digest.items(c);
        in.append("\nHELD BACK SINCE THE LAST BRIEFING (notifications that could wait):\n");
        if (held.isEmpty()) in.append("(none)\n");
        for (String s : held) in.append("- ").append(s).append('\n');

        String sys = Persona.system(c) + "\n\nWrite the owner's morning briefing as a phone notification: plain text, no "
            + "markdown, at most 90 words. Start with the single most important thing. Mention only what is in the "
            + "data above; never invent meetings, weather or news. If there is nothing, say the day is clear.";
        String r = Api.generate(Store.key(c), Store.model(c), Api.single(in.toString()), sys, 0.5f);
        if (r.startsWith("(No reply")) throw new Exception("empty reply");
        r = r.replace("**", "").replace("##", "").trim();
        Digest.clear(c);
        return r;
    }
}
