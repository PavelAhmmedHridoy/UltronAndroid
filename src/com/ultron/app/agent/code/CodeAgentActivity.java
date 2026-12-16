package com.ultron.app;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** The Agent screen: type a goal, press Start, watch it work. */
public class CodeAgentActivity extends PageActivity {
    private EditText goalIn;
    private TextView statusTv;
    private TextView logTv;
    private Button startBtn;
    private Button stopBtn;
    private Button resumeBtn;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    @Override
    protected String pageTitle() {
        return "Agent";
    }

    @Override
    protected String pageSubtitle() {
        return "Builds and fixes code by itself";
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 31);
        }
    }

    @Override
    protected void build(LinearLayout root) {
        final LinearLayout c = root;
        c.addView(Ui.label(this, "Goal"), Ui.lp(-2, -2, dp(4), 0, 0, dp(8)));
        LinearLayout card = Ui.card(this);
        c.addView(card, Ui.lp(-1, -2));

        goalIn = Ui.field(this, "What should the agent build or fix?", false);
        goalIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        goalIn.setSingleLine(false);
        goalIn.setMinLines(4);
        goalIn.setMaxLines(10);
        goalIn.setGravity(Gravity.TOP | Gravity.START);
        goalIn.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(goalIn, Ui.lp(-1, -2));

        LinearLayout row = new LinearLayout(this);
        startBtn = Ui.button(this, "Start", Ui.PRIMARY, 14.5f);
        stopBtn = Ui.button(this, "Stop", Ui.DANGER, 14.5f);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(48), 1f);
        a.setMargins(0, 0, dp(5), 0);
        LinearLayout.LayoutParams z = new LinearLayout.LayoutParams(0, dp(48), 1f);
        z.setMargins(dp(5), 0, 0, 0);
        row.addView(startBtn, a);
        row.addView(stopBtn, z);
        card.addView(row, Ui.lp(-1, -2, 0, dp(14), 0, 0));

        resumeBtn = Ui.button(this, "Resume saved job", Ui.GHOST, 14.5f);
        card.addView(resumeBtn, Ui.lp(-1, dp(48), 0, dp(10), 0, 0));
        resumeBtn.setVisibility(View.GONE);

        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String g = goalIn.getText().toString().trim();
                if (g.isEmpty()) {
                    Ui.toast(CodeAgentActivity.this, "Write the goal first");
                } else if (Store.geminiKey(CodeAgentActivity.this).isEmpty()) {
                    Ui.toast(CodeAgentActivity.this, "Connect your API key first");
                } else if (CodeAgentService.running) {
                    Ui.toast(CodeAgentActivity.this, "The agent is already working");
                } else {
                    CodeAgentService.start(CodeAgentActivity.this, g);
                }
            }
        });
        resumeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Store.geminiKey(CodeAgentActivity.this).isEmpty()) {
                    Ui.toast(CodeAgentActivity.this, "Connect your API key first");
                } else if (!CodeAgentService.running) {
                    CodeAgentService.start(CodeAgentActivity.this, null);
                }
            }
        });
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CodeAgentService.stop();
            }
        });

        c.addView(Ui.label(this, "Status"), Ui.lp(-2, -2, dp(4), dp(20), 0, dp(8)));
        LinearLayout st = Ui.card(this);
        c.addView(st, Ui.lp(-1, -2));
        statusTv = Ui.title(this, "Idle", 15, Theme.CYAN);
        st.addView(statusTv);
        TextView where = Ui.text(this, "Files: " + CodeAgent.projectDir(this).getAbsolutePath(), 12, Theme.MUTED);
        where.setTextIsSelectable(true);
        st.addView(where, Ui.lp(-1, -2, 0, dp(6), 0, 0));

        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            Button perm = Ui.button(this, "Allow access to all files (so Termux can see the code)", Ui.GHOST, 13.5f);
            st.addView(perm, Ui.lp(-1, dp(46), 0, dp(12), 0, 0));
            perm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    }
                }
            });
        }
        Button keep = Ui.button(this, "Keep running in the background", Ui.GHOST, 13.5f);
        st.addView(keep, Ui.lp(-1, dp(46), 0, dp(10), 0, 0));
        keep.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception e) {
                    Ui.toast(CodeAgentActivity.this, "Open Settings > Battery and allow Ultron to run in background");
                }
            }
        });

        c.addView(Ui.label(this, "Live log"), Ui.lp(-2, -2, dp(4), dp(20), 0, dp(8)));
        LinearLayout lg = Ui.card(this);
        c.addView(lg, Ui.lp(-1, -2));
        logTv = Ui.text(this, "Nothing yet.", 11.5f, Theme.TEXT2);
        logTv.setTypeface(Typeface.MONOSPACE);
        logTv.setTextIsSelectable(true);
        lg.addView(logTv);
    }

    private void refresh() {
        boolean run = CodeAgentService.running;
        statusTv.setText(CodeAgentService.status);
        String log = CodeAgentService.logText(70);
        if (log.length() > 0) logTv.setText(log);
        startBtn.setEnabled(!run);
        startBtn.setAlpha(run ? 0.45f : 1f);
        stopBtn.setEnabled(run);
        stopBtn.setAlpha(run ? 1f : 0.45f);
        boolean canResume = false;
        if (!run) {
            JSONObject s = CodeAgent.readState(this);
            canResume = s != null && s.optString("goal", "").length() > 0 && !"done".equals(s.optString("state", ""));
            if (canResume && goalIn.getText().length() == 0) goalIn.setText(s.optString("goal", ""));
        }
        resumeBtn.setVisibility(canResume ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        h.post(tick);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        super.onPause();
        VoiceHub.hold(false);
    }
}
