package com.ultron.app;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;

abstract class ChatActivityP1 extends Activity {
    static final int MAX_CONTEXT = 30;

    static final String[] SUGGESTIONS = {
        "Explain quantum computing like I'm 12",
        "Write a Python script that renames files by date",
        "Plan a 3-day trip to Tokyo on a budget",
        "Draft a polite email asking for a deadline extension"
    };

    LinearLayout messages;

    ScrollView scroll;

    EditText input;

    View sendBtn;

    IconView sendIcon;

    OrbView headerOrb;

    TextView modelLabel;

    View modelDot;

    View empty;

    TextView emptySub;

    Button emptyBtn;

    LinearLayout chips;

    View micBg;

    IconView micIcon;

    Voice voice;

    boolean voiceTurn = false;

    static final int MODE_AUTO = 0, MODE_ASK = 1, MODE_TASK = 2, MODE_AGENT = 3;

    static final int REQ_FILES = 7201, REQ_FOLDER = 7202;

    int mode = MODE_AUTO;

    int lastMode = MODE_AUTO;

    ArrayList<Attach.Item> pending = new ArrayList<Attach.Item>();

    ArrayList<Attach.Item> lastFiles = new ArrayList<Attach.Item>();

    HorizontalScrollView chipScroll;

    LinearLayout chipBar;

    JSONArray history = new JSONArray();

    boolean busy = false;

    AgentService.ResultListener agentListener;

    int requestId = 0;

    View typingRow;

    View lastUserRow;

    View errorRow;

    String lastUserText = "";

    Handler handler = new Handler(Looper.getMainLooper());

    Runnable typer;

    TextView typerView;

    CharSequence typerFull;
}
