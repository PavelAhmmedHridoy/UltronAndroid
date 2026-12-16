package com.ultron.app;

import android.content.pm.PackageManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Tasks, reminders and the work-schedule assistant. */

abstract class TasksActivityP2 extends TasksActivityP1 {
    abstract View taskRow( Task t);

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (code == Voice.REQ_MIC) {
            if (ok) onMic();
            else say("Microphone permission denied");
        } else if (code == REQ_NOTIF && !ok) {
            say("Notifications are blocked, so reminders can't ring");
        }
    }

    // ---------- assistant ----------

    String parserPrompt() {
        return "You are the task parser inside a personal assistant app. Convert the user's message into ONE task. "
            + "Reply with ONLY a JSON object and nothing else, no markdown fences. Schema: "
            + "{\"title\": short imperative string, \"notes\": string (may be empty), "
            + "\"due\": \"yyyy-MM-dd HH:mm\" in the user's local time, or \"\" if no time was given, "
            + "\"remind\": true if a due time exists}. If only a date is given use 09:00. If only a time is given "
            + "use its next occurrence. Resolve words like today, tomorrow, next Monday, in 2 hours. "
            + "Write title and notes in the user's language. Current local date and time: " + nowString() + ".";
    }

    Task parseTask(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        int a = s.indexOf('{');
        int b = s.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JSONObject o = new JSONObject(s.substring(a, b + 1));
            Task t = new Task();
            t.title = clean(o.optString("title"));
            if (t.title.isEmpty()) return null;
            t.notes = clean(o.optString("notes"));
            String due = clean(o.optString("due"));
            if (!due.isEmpty()) {
                try {
                    Date d = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(due);
                    t.due = d.getTime();
                } catch (ParseException e) {
                    t.due = 0;
                }
            }
            t.remind = o.optBoolean("remind", t.due > 0) && t.due > System.currentTimeMillis();
            return t;
        } catch (JSONException e) {
            return null;
        }
    }

    boolean needKey() {
        if (Store.key(this).isEmpty()) {
            Ui.toast(this, "Connect your API key first");
            openPage(ApiSettingsActivity.class);
            return true;
        }
        return false;
    }

    void smartAdd(String raw) {
        final String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            Ui.toast(this, "Type or say a task first");
            return;
        }
        if (busy || needKey()) return;
        busy = true;
        setStatus("Ultron is setting it up…", Theme.MUTED, Theme.GRAY_BG);
        final String key = Store.key(this);
        final String model = Store.model(this);
        final String system = TaskAI.parserPrompt();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = null;
                String err = null;
                try {
                    reply = Api.generate(key, model, Api.single(text), system, 0.2f);
                } catch (Api.ApiException e) {
                    err = e.getMessage();
                } catch (Exception e) {
                    err = "Network error: " + e.getMessage();
                }
                final String r = reply;
                final String er = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (isFinishing()) return;
                        if (er != null) {
                            setStatus("✗ " + er, Theme.RED, Theme.RED_BG);
                            return;
                        }
                        Task t = TaskAI.parse(r);
                        if (t == null) {
                            setStatus("✗ I couldn't turn that into a task. Try: “Pay rent on Friday 6pm”.",
                                Theme.RED, Theme.RED_BG);
                            return;
                        }
                        TaskStore.add(TasksActivityP2.this, t);
                        input.setText("");
                        setStatus("✓ Added: " + t.title + "\n" + TaskStore.describe(t.due)
                            + (t.remind ? " · reminder on" : ""), Theme.GREEN, Theme.GREEN_BG);
                        if (t.remind) ensureNotifPermission();
                        render();
                    }
                });
            }
        }).start();
    }

    void planDay() {
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        int n = 0;
        for (Task t : TaskStore.load(this)) {
            if (t.done) continue;
            n++;
            sb.append("- ").append(t.due > 0 ? "[due " + iso.format(new Date(t.due)) + "] " : "[no date] ")
                .append(t.title);
            if (!t.notes.isEmpty()) sb.append(" (").append(t.notes).append(")");
            sb.append('\n');
        }
        if (n == 0) {
            Ui.toast(this, "No open tasks to plan");
            return;
        }
        if (busy || needKey()) return;
        busy = true;
        setStatus("Ultron is planning your schedule…", Theme.MUTED, Theme.GRAY_BG);
        final String key = Store.key(this);
        final String model = Store.model(this);
        final String system = Persona.system(this) + "\n\n" + PLAN_RULES;
        final String prompt = "Now: " + nowString() + "\nOpen tasks:\n" + sb;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = null;
                String err = null;
                try {
                    reply = Api.generate(key, model, Api.single(prompt), system, 0.5f);
                } catch (Api.ApiException e) {
                    err = e.getMessage();
                } catch (Exception e) {
                    err = "Network error: " + e.getMessage();
                }
                final String r = reply;
                final String er = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (isFinishing()) return;
                        if (er != null) {
                            setStatus("✗ " + er, Theme.RED, Theme.RED_BG);
                            return;
                        }
                        status.setVisibility(View.GONE);
                        planRaw = r;
                        planText.setText(r);
                        planBox.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
    }

    // ---------- list ----------

    void render() {
        list.removeAllViews();
        ArrayList<Task> all = TaskStore.load(this);
        TaskStore.sort(all);
        ArrayList<Task> overdue = new ArrayList<Task>();
        ArrayList<Task> today = new ArrayList<Task>();
        ArrayList<Task> upcoming = new ArrayList<Task>();
        ArrayList<Task> someday = new ArrayList<Task>();
        ArrayList<Task> done = new ArrayList<Task>();
        long now = System.currentTimeMillis();
        for (Task t : all) {
            if (t.done) {
                if (done.size() < 8) done.add(t);
            } else if (t.due <= 0) {
                someday.add(t);
            } else if (t.due < now) {
                overdue.add(t);
            } else if (TaskStore.dayDiff(t.due) == 0) {
                today.add(t);
            } else {
                upcoming.add(t);
            }
        }
        if (all.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.title(this, "No tasks yet", 16, Theme.TEXT));
            empty.addView(Ui.text(this, "Say or type something above, like “Team meeting Monday 10am”, "
                + "and Ultron will schedule it and remind you.", 13, Theme.MUTED), Ui.lp(-1, -2, 0, dp(4), 0, 0));
            list.addView(empty, Ui.lp(-1, -2, 0, dp(20), 0, 0));
            return;
        }
        section("Overdue", overdue, Theme.RED);
        section("Today", today, Theme.AMBER);
        section("Upcoming", upcoming, Theme.CYAN);
        section("Someday", someday, Theme.MUTED);
        section("Done", done, Theme.GREEN);
    }

    void section(String name, List<Task> items, int color) {
        if (items.isEmpty()) return;
        TextView lbl = Ui.label(this, name + " · " + items.size());
        lbl.setTextColor(color);
        list.addView(lbl, Ui.lp(-2, -2, dp(4), dp(20), 0, dp(8)));
        for (Task t : items) list.addView(taskRow(t), Ui.lp(-1, -2, 0, 0, 0, dp(8)));
    }
}
