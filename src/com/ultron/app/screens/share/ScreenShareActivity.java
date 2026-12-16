package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Start / stop screen sharing with Ultron. */
public class ScreenShareActivity extends PageActivity {
    private static final int REQ_CAPTURE = 7201;
    private static final int REQ_PERM = 7202;
    private TextView status;
    private Button start;
    private Button stop;

    @Override
    protected String pageTitle() {
        return "Screen share";
    }

    @Override
    protected String pageSubtitle() {
        return "Let Ultron see your screen and guide you";
    }

    /** The "Screen share" card on the Dashboard. */
    static void attach(final Activity a, LinearLayout parent) {
        parent.addView(Ui.label(a, "Screen share"), Ui.lp(-2, -2, Ui.dp(a, 4), Ui.dp(a, 22), 0, Ui.dp(a, 8)));
        LinearLayout card = Ui.card(a);
        parent.addView(card, Ui.lp(-1, -2));
        card.addView(Ui.text(a, "Share your screen and Ultron sees what you see. Ask it anything by voice and "
            + "it guides you step by step.", 13, Theme.MUTED));
        Button open = Ui.button(a, ScreenShareService.running ? "Sharing is on" : "Share screen", Ui.PRIMARY, 14.5f);
        card.addView(open, Ui.lp(-1, Ui.dp(a, 46), 0, Ui.dp(a, 14), 0, 0));
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(a, ScreenShareActivity.class));
                a.overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
            }
        });
    }

    @Override
    protected void build(LinearLayout c) {
        LinearLayout card = Ui.card(this);
        c.addView(card, Ui.lp(-1, -2));
        card.addView(Ui.title(this, "How it works", 16, Theme.TEXT));
        card.addView(Ui.text(this, "1. Tap Start sharing and allow screen capture.\n"
            + "2. Open any app you need help with.\n"
            + "3. Tap the orb ONCE to talk. Ultron looks at your screen and answers aloud on a small card.\n"
            + "4. DOUBLE-TAP the orb to open the chat panel, then type, use quick buttons or the mic.\n\n"
            + "Tap \u25BE in the panel to shrink it back to the orb. Drag the orb to move it. "
            + "Tap \u25A0 to stop sharing.", 13.5f, Theme.TEXT2),
            Ui.lp(-1, -2, 0, dp(8), 0, 0));

        status = new TextView(this);
        card.addView(status, Ui.lp(-1, -2, 0, dp(14), 0, 0));
        start = Ui.button(this, "Start sharing", Ui.PRIMARY, 15);
        card.addView(start, Ui.lp(-1, dp(50), 0, dp(14), 0, 0));
        stop = Ui.button(this, "Stop sharing", Ui.DANGER, 15);
        card.addView(stop, Ui.lp(-1, dp(50), 0, dp(10), 0, 0));

        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                begin();
            }
        });
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startService(new Intent(ScreenShareActivity.this, ScreenShareService.class)
                    .setAction(ScreenShareService.ACTION_STOP));
                status.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                    }
                }, 400);
            }
        });
        refresh();
    }

    private void refresh() {
        boolean on = ScreenShareService.running;
        Ui.stylePill(status, on ? "\u25CF  Sharing your screen" : "\u25CF  Not sharing",
            on ? Theme.GREEN : Theme.MUTED, on ? Theme.GREEN_BG : Theme.GRAY_BG);
        start.setVisibility(on ? View.GONE : View.VISIBLE);
        stop.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VoiceHub.hold(true);
        if (status != null) refresh();
    }

    private void begin() {
        if (Store.key(this).isEmpty()) {
            Ui.toast(this, "Connect your API key first");
            openPage(ApiSettingsActivity.class);
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Ui.toast(this, "Allow \"Display over other apps\" for Ultron, then come back and tap Start");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 23
            && checkSelfPermission("android.permission.RECORD_AUDIO")
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}
                : new String[]{"android.permission.RECORD_AUDIO"}, REQ_PERM);
            return;
        }
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(captureIntent(m), REQ_CAPTURE);
    }

    /** Android 14+ offers "share one app", which freezes the view on Ultron. Force the whole screen. */
    private Intent captureIntent(MediaProjectionManager m) {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Class<?> cfg = Class.forName("android.media.projection.MediaProjectionConfig");
                Object conf = cfg.getMethod("createConfigForDefaultDisplay").invoke(null);
                return (Intent) MediaProjectionManager.class
                    .getMethod("createScreenCaptureIntent", cfg).invoke(m, conf);
            } catch (Throwable e) {
                Ui.toast(this, "When asked, choose \"Entire screen\"");
            }
        }
        return m.createScreenCaptureIntent();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERM) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) begin();
        else Ui.toast(this, "Microphone permission is needed to talk to Ultron");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_CAPTURE) return;
        if (res != RESULT_OK || data == null) {
            Ui.toast(this, "Screen capture was cancelled");
            return;
        }
        Intent s = new Intent(this, ScreenShareService.class);
        s.putExtra(ScreenShareService.EXTRA_CODE, res);
        s.putExtra(ScreenShareService.EXTRA_DATA, data);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
        else startService(s);
        moveTaskToBack(true);
    }
}
