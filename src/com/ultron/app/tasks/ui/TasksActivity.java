package com.ultron.app;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.text.format.DateFormat;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.Calendar;

/** Tasks, reminders and the work-schedule assistant. */

public class TasksActivity extends TasksActivityP3 {
    // ---------- editor ----------

    void showEditor(final Task existing) {
        final Task t = new Task();
        if (existing != null) {
            t.id = existing.id;
            t.title = existing.title;
            t.notes = existing.notes;
            t.due = existing.due;
            t.remind = existing.remind;
            t.done = existing.done;
            t.created = existing.created;
            t.question = existing.question;
            t.answer = existing.answer;
        }
        final long[] due = {t.due};
        final boolean[] remind = {t.remind};
        final Dialog[] dlg = new Dialog[1];

        LinearLayout c = Sheet.container(this);
        c.addView(Ui.title(this, existing == null ? "New task" : "Edit task", 20, Theme.TEXT));
        final EditText title = Ui.field(this, "What needs doing?", false);
        title.setSingleLine(true);
        title.setText(t.title);
        c.addView(title, Ui.lp(-1, dp(50), 0, dp(16), 0, 0));
        final EditText notes = Ui.field(this, "Notes (optional)", false);
        notes.setSingleLine(true);
        notes.setText(t.notes);
        c.addView(notes, Ui.lp(-1, dp(50), 0, dp(10), 0, 0));
        final EditText ask = Ui.field(this, "Question for Ultron to answer at that time", false);
        ask.setSingleLine(true);
        ask.setText(t.question);
        c.addView(ask, Ui.lp(-1, dp(50), 0, dp(10), 0, 0));

        final TextView when = Ui.title(this, "", 13.5f, Theme.CYAN);
        c.addView(when, Ui.lp(-2, -2, dp(2), dp(16), 0, 0));
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                when.setText(due[0] > 0 ? TaskStore.describe(due[0]) : "No date set");
            }
        };
        refresh.run();

        LinearLayout pick = new LinearLayout(this);
        Button bDate = Ui.button(this, "Pick date", Ui.GHOST, 14);
        Button bTime = Ui.button(this, "Pick time", Ui.GHOST, 14);
        Button bClear = Ui.button(this, "No date", Ui.GHOST, 14);
        pick.addView(bDate, Ui.lpw(dp(44), 0));
        pick.addView(bTime, Ui.lpw(dp(44), dp(8)));
        pick.addView(bClear, Ui.lpw(dp(44), dp(8)));
        c.addView(pick, Ui.lp(-1, -2, 0, dp(8), 0, 0));

        c.addView(Ui.toggleRow(this, "Remind me", "Ring an alarm at the due time", remind[0],
            new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    remind[0] = on;
                }
            }), Ui.lp(-1, -2, 0, dp(18), 0, 0));

        LinearLayout acts = new LinearLayout(this);
        Button save = Ui.button(this, "Save", Ui.PRIMARY, 15);
        Button side = Ui.button(this, existing == null ? "Cancel" : "Delete",
            existing == null ? Ui.GHOST : Ui.DANGER, 15);
        acts.addView(side, Ui.lpw(dp(50), 0));
        acts.addView(save, Ui.lpw(dp(50), dp(10)));
        c.addView(acts, Ui.lp(-1, -2, 0, dp(20), 0, 0));

        bDate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Calendar cal = Calendar.getInstance();
                if (due[0] > 0) cal.setTimeInMillis(due[0]);
                new DatePickerDialog(TasksActivity.this, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker view, int y, int m, int d) {
                        Calendar x = Calendar.getInstance();
                        if (due[0] > 0) {
                            x.setTimeInMillis(due[0]);
                        } else {
                            x.set(Calendar.HOUR_OF_DAY, 9);
                            x.set(Calendar.MINUTE, 0);
                        }
                        x.set(y, m, d);
                        x.set(Calendar.SECOND, 0);
                        x.set(Calendar.MILLISECOND, 0);
                        due[0] = x.getTimeInMillis();
                        refresh.run();
                    }
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
            }
        });
        bTime.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Calendar cal = Calendar.getInstance();
                if (due[0] > 0) cal.setTimeInMillis(due[0]);
                new TimePickerDialog(TasksActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int h, int min) {
                        Calendar x = Calendar.getInstance();
                        if (due[0] > 0) x.setTimeInMillis(due[0]);
                        x.set(Calendar.HOUR_OF_DAY, h);
                        x.set(Calendar.MINUTE, min);
                        x.set(Calendar.SECOND, 0);
                        x.set(Calendar.MILLISECOND, 0);
                        due[0] = x.getTimeInMillis();
                        refresh.run();
                    }
                }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE),
                    DateFormat.is24HourFormat(TasksActivity.this)).show();
            }
        });
        bClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                due[0] = 0;
                refresh.run();
            }
        });

        side.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (existing == null) {
                    dlg[0].dismiss();
                    return;
                }
                Sheet.confirm(TasksActivity.this, "Delete task?", existing.title, "Delete", true, new Runnable() {
                    @Override
                    public void run() {
                        TaskStore.delete(TasksActivity.this, existing.id);
                        dlg[0].dismiss();
                        render();
                    }
                });
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String name = title.getText().toString().trim();
                if (name.isEmpty()) {
                    say("Give the task a name");
                    return;
                }
                if (remind[0] && due[0] <= 0) {
                    say("Pick a date and time for the reminder");
                    return;
                }
                if (remind[0] && !t.done && due[0] <= System.currentTimeMillis()) {
                    say("That time has already passed");
                    return;
                }
                t.title = name;
                t.notes = notes.getText().toString().trim();
                String q = ask.getText().toString().trim();
                if (!q.equals(t.question) || t.due != due[0]) t.answer = "";
                t.question = q;
                if (!q.isEmpty() && due[0] > System.currentTimeMillis()) remind[0] = true;
                t.due = due[0];
                t.remind = remind[0];
                if (existing == null) TaskStore.add(TasksActivity.this, t);
                else TaskStore.update(TasksActivity.this, t);
                dlg[0].dismiss();
                if (t.remind) ensureNotifPermission();
                render();
            }
        });

        ScrollView sv = new ScrollView(this);
        sv.addView(c);
        dlg[0] = Sheet.show(this, sv);
        if (dlg[0].getWindow() != null) {
            dlg[0].getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        if (list != null) {
            render();
            TaskAI.catchUp(this, new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && list != null) render();
                }
            });
        }
    }

    @Override
    protected void onPause() {
        if (voice != null) {
            voice.cancelListening();
            voice.stopSpeaking();
        }
        super.onPause();
        VoiceHub.hold(false);
    }

    @Override
    protected void onDestroy() {
        if (voice != null) voice.destroy();
        super.onDestroy();
    }
}
