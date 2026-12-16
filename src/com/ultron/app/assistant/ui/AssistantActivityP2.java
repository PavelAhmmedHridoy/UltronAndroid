package com.ultron.app;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TimePicker;

import java.util.ArrayList;

/**
 * The Assistant screen: switch Ultron "on duty", pick what it may watch, set quiet hours and the morning
 * briefing, manage routines and memory, and see everything it did while you were away.
 */

abstract class AssistantActivityP2 extends AssistantActivityP1 {
    // ---------- quiet hours ----------

    void quietCard() {
        LinearLayout card = card("Quiet hours");
        card.addView(Ui.toggleRow(this, "Protect my sleep",
            "In quiet hours only critical things interrupt you; the rest waits for the briefing",
            AssistantPrefs.quietOn(this), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean on) {
                    AssistantPrefs.setQuietOn(AssistantActivityP2.this, on);
                    render();
                }
            }));
        if (!AssistantPrefs.quietOn(this)) return;
        LinearLayout row = new LinearLayout(this);
        android.widget.Button from = Ui.button(this, "From " + AssistantPrefs.hhmm(AssistantPrefs.quietStart(this)), Ui.GHOST, 13);
        android.widget.Button to = Ui.button(this, "Until " + AssistantPrefs.hhmm(AssistantPrefs.quietEnd(this)), Ui.GHOST, 13);
        from.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(AssistantPrefs.quietStart(AssistantActivityP2.this), new TimeResult() {
                    @Override
                    public void got(int minutes) {
                        AssistantPrefs.setQuiet(AssistantActivityP2.this, minutes, AssistantPrefs.quietEnd(AssistantActivityP2.this));
                        render();
                    }
                });
            }
        });
        to.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(AssistantPrefs.quietEnd(AssistantActivityP2.this), new TimeResult() {
                    @Override
                    public void got(int minutes) {
                        AssistantPrefs.setQuiet(AssistantActivityP2.this, AssistantPrefs.quietStart(AssistantActivityP2.this), minutes);
                        render();
                    }
                });
            }
        });
        row.addView(from, Ui.lp(0, dp(42), 0, 0, dp(6), 0));
        ((LinearLayout.LayoutParams) from.getLayoutParams()).weight = 1f;
        row.addView(to, Ui.lp(0, dp(42), dp(6), 0, 0, 0));
        ((LinearLayout.LayoutParams) to.getLayoutParams()).weight = 1f;
        card.addView(row, Ui.lp(-1, -2, 0, dp(12), 0, 0));
    }

    void pickTime(int minutes, final TimeResult r) {
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker view, int h, int m) {
                r.got(h * 60 + m);
            }
        }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(this)).show();
    }

    // ---------- briefing ----------

    void briefingCard() {
        LinearLayout card = card("Morning briefing");
        final Routines.Routine b = Routines.briefing(this);
        boolean on = b != null && b.on;
        card.addView(Ui.toggleRow(this, "Daily briefing",
            "Your tasks for today and what could wait overnight, as one short note",
            on, new ToggleView.OnChange() {
                @Override
                public void onChange(boolean now) {
                    Routines.Routine cur = Routines.briefing(AssistantActivityP2.this);
                    Routines.setBriefing(AssistantActivityP2.this, now, cur == null ? 7 * 60 : cur.minutes);
                    render();
                }
            }));
        if (!on) return;
        addButton(card, "Time: " + AssistantPrefs.hhmm(b.minutes), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(b.minutes, new TimeResult() {
                    @Override
                    public void got(int minutes) {
                        Routines.setBriefing(AssistantActivityP2.this, true, minutes);
                        render();
                    }
                });
            }
        });
        card.addView(Ui.toggleRow(this, "Read it aloud", "Uses your Voice settings",
            AssistantPrefs.speakBriefing(this), new ToggleView.OnChange() {
                @Override
                public void onChange(boolean s) {
                    AssistantPrefs.setSpeakBriefing(AssistantActivityP2.this, s);
                }
            }), Ui.lp(-1, -2, 0, dp(12), 0, 0));
    }

    // ---------- routines ----------

    void routinesCard() {
        LinearLayout card = card("Routines");
        ArrayList<Routines.Routine> list = Routines.load(this);
        int shown = 0;
        for (final Routines.Routine r : list) {
            if (r.id == Routines.BRIEF_ID) continue;
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(Ui.title(this, r.name, 14.5f, Theme.TEXT2));
            col.addView(Ui.text(this, AssistantPrefs.hhmm(r.minutes) + " \u00B7 " + Routines.describeDays(r.days)
                + " \u00B7 " + r.kind, 12, Theme.MUTED));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            android.widget.Button del = Ui.button(this, "Delete", Ui.DANGER, 12);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Routines.delete(AssistantActivityP2.this, r.id);
                    render();
                }
            });
            row.addView(del, Ui.lp(dp(72), dp(36)));
            card.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        }
        if (shown == 0) {
            card.addView(note("None yet. Tell Ultron in chat, for example \u201Cevery weekday at 8 give me 3 "
                + "priorities\u201D, or add one here."));
        }
        addButton(card, "Add a routine", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addRoutine();
            }
        });
    }

    void addRoutine() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText name = new EditText(this);
        name.setHint("Name");
        final EditText what = new EditText(this);
        what.setHint("What should Ultron answer or do?");
        final EditText time = new EditText(this);
        time.setHint("Time, 24 hour, like 07:30");
        final EditText days = new EditText(this);
        days.setHint("daily, weekdays, weekends, or mon, wed");
        box.addView(name);
        box.addView(what);
        box.addView(time);
        box.addView(days);
        final android.widget.RadioGroup kindGroup = new android.widget.RadioGroup(this);
        android.widget.RadioButton rbAsk = new android.widget.RadioButton(this);
        rbAsk.setId(1001);
        rbAsk.setText("Answer me (notification)");
        rbAsk.setTextColor(Theme.TEXT2);
        android.widget.RadioButton rbPhone = new android.widget.RadioButton(this);
        rbPhone.setId(1002);
        rbPhone.setText("Operate my phone (Phone Control)");
        rbPhone.setTextColor(Theme.TEXT2);
        kindGroup.addView(rbAsk);
        kindGroup.addView(rbPhone);
        kindGroup.check(1001);
        box.addView(kindGroup, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        new AlertDialog.Builder(this)
            .setTitle("New routine")
            .setView(box)
            .setPositiveButton("Add", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    int min = Routines.parseTime(time.getText().toString());
                    String goal = what.getText().toString().trim();
                    if (min < 0 || goal.length() == 0) {
                        Ui.toast(AssistantActivityP2.this, "Needs a task and a time like 07:30");
                        return;
                    }
                    if (kindGroup.getCheckedRadioButtonId() == 1002 && !Approvals.allowed(goal)) {
                        Ui.toast(AssistantActivityP2.this, "No payments, deletions, calls or passwords");
                        return;
                    }
                    Routines.Routine r = new Routines.Routine();
                    r.id = System.currentTimeMillis();
                    r.name = name.getText().toString().trim().length() == 0 ? goal : name.getText().toString().trim();
                    r.prompt = goal;
                    r.kind = kindGroup.getCheckedRadioButtonId() == 1002 ? "phone" : "ask";
                    r.minutes = min;
                    r.days = Routines.parseDays(days.getText().toString());
                    Routines.put(AssistantActivityP2.this, r);
                    render();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
