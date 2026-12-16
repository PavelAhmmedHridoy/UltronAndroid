package com.ultron.app;

import android.content.pm.PackageManager;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Tasks, reminders and the work-schedule assistant. */

abstract class TasksActivityP1 extends PageActivity {
    abstract void planDay();
    abstract void render();
    abstract void showEditor( Task existing);
    abstract void smartAdd(String raw);

    static final int REQ_NOTIF = 7101;

    static final String PLAN_RULES =
        "You are now acting as the user's work-schedule assistant. Using the open tasks, build a realistic plan. "
        + "Rules: overdue tasks come first; keep dated tasks at their time; place undated tasks into free blocks "
        + "between 09:00 and 18:00 with a short break; point out clashes; finish with one sentence of advice. "
        + "Plain text only, one line per block like '09:00 - Task', at most 12 lines, no markdown, no tables.";

    EditText input;

    TextView status;

    LinearLayout planBox;

    TextView planText;

    LinearLayout list;

    View micBg;

    IconView micIcon;

    Voice voice;

    boolean busy = false;

    String planRaw = "";

    @Override
    protected String pageTitle() {
        return "Tasks";
    }

    @Override
    protected String pageSubtitle() {
        return "Reminders, alarms and your work schedule";
    }

    static String clean(String s) {
        if (s == null) return "";
        String t = s.trim();
        return "null".equalsIgnoreCase(t) ? "" : t;
    }

    @Override
    protected void build(LinearLayout c) {
        voice = new Voice(this, new Voice.Listener() {
            @Override
            void onState(int s) {
                if (micBg == null || micIcon == null) return;
                boolean on = s != Voice.IDLE;
                micBg.setBackgroundResource(on ? R.drawable.btn_send : R.drawable.btn_mic);
                micIcon.setType(s == Voice.SPEAKING ? IconView.STOP : IconView.MIC);
                micIcon.setColor(on ? 0xFFFFFFFF : Theme.CYAN);
            }

            @Override
            void onPartial(String text) {
                input.setText(text);
                input.setSelection(input.getText().length());
            }

            @Override
            void onFinal(String text) {
                input.setText(text);
                smartAdd(text);
            }

            @Override
            void onError(String message) {
                setStatus("✗ " + message, Theme.RED, Theme.RED_BG);
            }
        });

        c.addView(Ui.label(this, "Assistant"), Ui.lp(-2, -2, dp(4), 0, 0, dp(8)));
        LinearLayout card = Ui.card(this);
        c.addView(card, Ui.lp(-1, -2));
        card.addView(Ui.text(this, "Tell Ultron what you need. It sets the date, time and reminder for you.",
            12.5f, Theme.MUTED));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = Ui.field(this, "e.g. Call Ali tomorrow at 5pm", false);
        input.setSingleLine(true);
        row.addView(input, new LinearLayout.LayoutParams(0, dp(50), 1f));
        FrameLayout mic = new FrameLayout(this);
        mic.setBackgroundResource(R.drawable.btn_mic);
        mic.setClickable(true);
        micBg = mic;
        micIcon = new IconView(this);
        micIcon.setType(IconView.MIC);
        micIcon.setColor(Theme.CYAN);
        mic.addView(micIcon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        row.addView(mic, Ui.lp(dp(50), dp(50), dp(8), 0, 0, 0));
        card.addView(row, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        Button add = Ui.button(this, "Add with Ultron", Ui.PRIMARY, 14.5f);
        card.addView(add, Ui.lp(-1, dp(48), 0, dp(12), 0, 0));
        LinearLayout row2 = new LinearLayout(this);
        Button plan = Ui.button(this, "Plan my day", Ui.GHOST, 14);
        Button manual = Ui.button(this, "New task", Ui.GHOST, 14);
        row2.addView(plan, Ui.lpw(dp(46), 0));
        row2.addView(manual, Ui.lpw(dp(46), dp(8)));
        card.addView(row2, Ui.lp(-1, -2, 0, dp(10), 0, 0));

        status = new TextView(this);
        status.setVisibility(View.GONE);
        card.addView(status, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        planBox = Ui.card(this);
        planBox.addView(Ui.title(this, "Ultron's plan", 16, Theme.TEXT));
        planText = Ui.text(this, "", 14, Theme.TEXT2);
        planText.setLineSpacing(0, 1.2f);
        planText.setTextIsSelectable(true);
        planBox.addView(planText, Ui.lp(-1, -2, 0, dp(8), 0, 0));
        Button speak = Ui.button(this, "Read it aloud", Ui.GHOST, 14);
        planBox.addView(speak, Ui.lp(-1, dp(44), 0, dp(12), 0, 0));
        planBox.setVisibility(View.GONE);
        c.addView(planBox, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list, Ui.lp(-1, -2));

        mic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMic();
            }
        });
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                smartAdd(input.getText().toString());
            }
        });
        plan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                planDay();
            }
        });
        manual.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(null);
            }
        });
        speak.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (voice.state() == Voice.SPEAKING) voice.stopSpeaking();
                else voice.speak(Voice.clean(planRaw));
            }
        });

        render();
        if (getIntent().getBooleanExtra("new", false)) {
            c.post(new Runnable() {
                @Override
                public void run() {
                    showEditor(null);
                }
            });
        }
    }

    // ---------- helpers ----------

    void setStatus(String s, int fg, int bg) {
        status.setVisibility(View.VISIBLE);
        status.setText(s);
        status.setTextSize(13.5f);
        status.setTextColor(fg);
        status.setBackground(Theme.rect(this, bg, 14, 0, 0));
        status.setPadding(dp(14), dp(12), dp(14), dp(12));
    }

    void say(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    static String nowString() {
        return new SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm", Locale.US).format(new Date())
            + " (" + TimeZone.getDefault().getID() + ")";
    }

    void ensureNotifPermission() {
        Reminders.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
    }

    void onMic() {
        Ui.haptic(micBg, Store.haptics(this));
        int s = voice.state();
        if (s == Voice.SPEAKING) {
            voice.stopSpeaking();
            return;
        }
        if (s == Voice.LISTENING) {
            voice.stopListening();
            return;
        }
        if (busy) return;
        if (!voice.hasPermission()) {
            voice.requestPermission();
            return;
        }
        setStatus("Listening…  say your task", Theme.CYAN, Theme.ACCENT_BG);
        voice.listen();
    }
}
