package com.ultron.app;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Listening. The recognizer is made once and reused, so starting again is instant and the mic does not blink.
 * With the wake word on (Android 13+) one session stays open across many sentences (segmented session).
 */
abstract class VoiceP3 extends VoiceP2 {
    /** One line to change if a phone dislikes the long session: set false and Ultron restarts per sentence. */
    static final boolean SEGMENTED = true;

    private RecognitionListener ears;
    private long lastBeat = 0;
    private boolean longSession = false;

    private final Runnable forceStop = new Runnable() {
        @Override
        public void run() {
            if (!destroyed && listening) stopListening();
        }
    };

    static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return l == null || l.isEmpty() ? "" : l.get(0).trim();
    }

    /** Keeps the recognizer we have, unless it failed before. Returns false if none could be made. */
    boolean fresh(ComponentName svc, boolean avail) {
        if (sr != null && attempt == 0) return true;
        killRecognizer();
        try {
            if ((attempt > 0 || !avail) && svc != null) sr = SpeechRecognizer.createSpeechRecognizer(act, svc);
            else sr = SpeechRecognizer.createSpeechRecognizer(act);
        } catch (Exception e) {
            sr = null;
            setState(IDLE);
            cb.onError("Couldn't start speech recognition (" + e.getMessage() + ").");
            return false;
        }
        sr.setRecognitionListener(ears());
        return true;
    }

    void startRecognizer() {
        ComponentName svc = pickService();
        boolean avail = SpeechRecognizer.isRecognitionAvailable(act);
        if (!avail && svc == null) {
            cb.onError("Speech recognition isn't available. Install or enable the Google app / speech services.");
            return;
        }
        if (state == SPEAKING) stopSpeaking();
        if (!fresh(svc, avail)) return;
        longSession = SEGMENTED && Build.VERSION.SDK_INT >= 33 && WakeWord.enabled(act);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Lang.speechLocale(act).toLanguageTag());
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.getPackageName());
        i.putExtra("android.speech.extra.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 1600L);
        i.putExtra("android.speech.extra.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 1600L);
        if (longSession) i.putExtra("android.speech.extra.SEGMENTED_SESSION", true);
        listening = true;
        lastBeat = 0;
        setState(LISTENING);
        armListenWatch(15000);
        try {
            sr.startListening(i);
        } catch (Exception e) {
            session++;
            ui.removeCallbacks(listenWatch);
            killRecognizer();
            setState(IDLE);
            cb.onError("Couldn't start listening (" + e.getMessage() + ").");
        }
    }

    /** A session is over (a result, or the end of a long session). Hands the text on, or reports nothing heard. */
    void ended(String text) {
        if (destroyed || !listening) return;
        listening = false;
        session++;
        ui.removeCallbacks(listenWatch);
        ui.removeCallbacks(forceStop);
        setState(IDLE);
        cb.onLevel(0f);
        if (text.isEmpty()) cb.onError(errorText(SpeechRecognizer.ERROR_NO_MATCH));
        else cb.onFinal(text);
    }

    void handleError(int code) {
        if (destroyed || !listening) return;
        cb.onLevel(0f);
        ui.removeCallbacks(forceStop);
        if (attempt < 2 && retryable(code) && state == LISTENING) {
            attempt++;
            final int my = session;
            killRecognizerLater();
            ui.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!destroyed && my == session && state == LISTENING) startRecognizer();
                }
            }, 350);
            return;
        }
        session++;
        ui.removeCallbacks(listenWatch);
        setState(IDLE);
        listening = false;
        boolean quietEnd = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if (!quietEnd) killRecognizerLater(); // a real failure: start clean next time
        cb.onError(errorText(code));
    }

    void stopListening() {
        if (sr != null && listening && state == LISTENING) {
            try {
                sr.stopListening();
            } catch (Exception e) {
                // ignore
            }
            armListenWatch(10000);
        }
    }

    /** Stops the current session but keeps the recognizer for next time. */
    void cancelListening() {
        session++;
        ui.removeCallbacks(listenWatch);
        ui.removeCallbacks(forceStop);
        if (sr != null && listening) {
            try {
                sr.cancel();
            } catch (Exception e) {
                killRecognizer();
            }
        }
        listening = false;
        if (state == LISTENING) setState(IDLE);
        cb.onLevel(0f);
    }

    private RecognitionListener ears() {
        if (ears == null) ears = new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
            }

            @Override
            public void onBeginningOfSpeech() {
                ui.removeCallbacks(forceStop);
                if (listening) armListenWatch(25000);
            }

            @Override
            public void onRmsChanged(float rms) {
                if (!listening) return;
                cb.onLevel(Math.max(0f, Math.min(1f, (rms + 2f) / 12f)));
                long now = System.currentTimeMillis();
                if (now - lastBeat > 3000) { // the mic is alive: do not call it hung
                    lastBeat = now;
                    armListenWatch(20000);
                }
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
                if (!listening) return;
                armListenWatch(15000);
                if (longSession) { // if no sentence arrives soon, ask for it
                    ui.removeCallbacks(forceStop);
                    ui.postDelayed(forceStop, 6000);
                }
            }

            @Override
            public void onError(int code) {
                handleError(code);
            }

            @Override
            public void onResults(Bundle results) {
                ended(first(results));
            }

            @Override
            public void onPartialResults(Bundle partial) {
                if (!listening) return;
                String t = first(partial);
                if (t.length() > 0) {
                    armListenWatch(25000);
                    cb.onPartial(t);
                }
            }

            public void onSegmentResults(Bundle results) {
                if (!listening) return;
                ui.removeCallbacks(forceStop);
                armListenWatch(60000);
                String t = first(results);
                if (t.length() > 0) cb.onFinal(t);
            }

            public void onEndOfSegmentedSession() {
                ended("");
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        };
        return ears;
    }
}
