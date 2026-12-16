package com.ultron.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

abstract class HomeActivityP0 extends Activity {
    abstract void ask( String text);
    abstract void beginListening();
    abstract void cancelRequest();

    static final int MAX_CONTEXT = 30;

    UltronHeadView head;

    TextView status, txUser, txAi, pill;

    FrameLayout micBtn;

    IconView micIcon;

    Voice voice;

    Handler handler = new Handler(Looper.getMainLooper());

    boolean busy = false;

    boolean loop = false;

    boolean paused = false;

    int requestId = 0;

    SuggestionRow chipsRow;

    String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h < 5) return "Still up?";
        if (h < 12) return "Good morning";
        if (h < 17) return "Good afternoon";
        if (h < 22) return "Good evening";
        return "Hey, night owl";
    }

    void setMode(int m) {
        head.setMode(m);
        if (chipsRow != null) chipsRow.show(m == UltronHeadView.IDLE);
        micIcon.setType(m == UltronHeadView.IDLE ? IconView.MIC : IconView.STOP);
        if (m == UltronHeadView.IDLE) {
            status.setText(Mood.idle());
            head.setLevel(0f);
        } else if (m == UltronHeadView.LISTEN) {
            status.setText(Mood.listening());
        } else if (m == UltronHeadView.THINK) {
            status.setText(Mood.thinking());
        } else {
            status.setText(Mood.speaking());
        }
    }

    void onMic() {
        Ui.haptic(micBtn, Store.haptics(this));
        if (busy) {
            cancelRequest();
            return;
        }
        if (voice.state() == Voice.SPEAKING) {
            loop = false;
            voice.stopSpeaking();
            setMode(UltronHeadView.IDLE);
            return;
        }
        if (voice.state() == Voice.LISTENING) {
            voice.stopListening();
            return;
        }
        loop = Store.handsFree(this);
        beginListening();
    }
}
