package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Screen share with Ultron. Captures the screen and floats an orb. Tap the orb for a chat panel: type, tap a
 * quick button, or use the mic. Ultron looks at the newest screenshot, replies in the panel and aloud.
 */

abstract class ScreenShareServiceP1 extends Service {
    abstract void begin(int code, Intent data) throws Exception;
    abstract void hideCard();
    abstract void listen();
    abstract void openPanel();
    abstract void quickVoice();

    static final String ACTION_STOP = "com.ultron.app.SCREEN_STOP";

    static final String EXTRA_CODE = "code";

    static final String EXTRA_DATA = "data";

    static boolean running = false;

    static final int NOTE_ID = 7301;

    static final String CHANNEL = "ultron_screen_v1";

    static final String RULES =
        "\n\nSCREEN SHARE: The user is sharing their phone screen with you and talks to you by voice or typed "
        + "messages. Each message comes with a fresh screenshot of what they see right now. Look at it carefully. "
        + "Describe or explain what is on screen when asked, and guide them step by step: name the exact buttons, "
        + "fields and menus you can see and where they are (top, bottom, left, right). Replies may be read aloud, "
        + "so keep them short (at most five short sentences), plain text, no markdown. If you cannot see something "
        + "clearly, say so and tell them what to scroll or open. Never read out passwords, card numbers, "
        + "one-time codes or other secrets you see.";

    static final String[][] CHIPS = {
        {"What's on screen?", "What is on my screen right now? Describe it briefly."},
        {"Guide me", "Guide me step by step on what to do next on this screen."},
        {"Explain this", "Explain what I am looking at in simple words."},
        {"Fix this error", "There may be an error or problem on screen. Tell me what is wrong and exactly how to fix it."},
        {"Summarize", "Summarize the content on my screen."},
        {"Translate", "Translate the text on my screen into English."}
    };

    Handler main = new Handler(Looper.getMainLooper());

    Object lock = new Object();

    MediaProjection projection;

    VirtualDisplay vdisplay;

    ImageReader reader;

    HandlerThread shotThread;

    Image held;

    volatile long frameAt = 0;

    WindowManager wm;

    FrameLayout bubble;

    WindowManager.LayoutParams bubbleLp;

    OrbView orb;

    OrbView miniOrb;

    LinearLayout panel;

    WindowManager.LayoutParams panelLp;

    LinearLayout msgs;

    ScrollView scroll;

    EditText input;

    TextView statusTxt;

    TextView spkBtn;

    View micBg;

    IconView micIcon;

    TextView typing;

    int panelW;

    boolean panelOpen = false;

    boolean longFired = false;

    boolean muted = false;

    TextView card;

    WindowManager.LayoutParams cardLp;

    boolean cardShown = false;

    boolean tapPending = false;

    SpeechRecognizer sr;

    TextToSpeech tts;

    boolean ttsReady = false;

    int state = 0;

 // 0 idle, 1 listening, 2 thinking, 3 speaking
    boolean closing = false;

    ArrayList<String[]> history = new ArrayList<String[]>();

    Runnable longPress = new Runnable() {
        @Override
        public void run() {
            longFired = true;
            if (orb != null) orb.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            openPanel();
            if (state == 0) listen();
        }
    };

    Runnable singleTap = new Runnable() {
        @Override
        public void run() {
            tapPending = false;
            quickVoice();
        }
    };

    Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            if (state == 0 && !panelOpen) hideCard();
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null && ACTION_STOP.equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        Intent data = i == null ? null : (Intent) i.getParcelableExtra(EXTRA_DATA);
        if (data == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startFg();
        try {
            begin(i.getIntExtra(EXTRA_CODE, 0), data);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Screen share failed: " + e.getMessage(),
                android.widget.Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    void startFg() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron screen share",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
        int imm = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent stop = PendingIntent.getService(this, 1,
            new Intent(this, ScreenShareService.class).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT | imm);
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, ScreenShareActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | imm);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron)
            .setColor(Theme.CYAN)
            .setLargeIcon(TaskAI.largeIcon(this))
            .setContentTitle("Ultron is watching your screen")
            .setContentText("Tap the orb to talk, double-tap to type. Tap Stop to end.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } catch (SecurityException e) {
                startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTE_ID, n);
        }
    }
}
