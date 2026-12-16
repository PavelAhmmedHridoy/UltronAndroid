package com.ultron.app;

import android.content.Context;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;

abstract class VoiceP1 {
    abstract ComponentName pickService();
    abstract String errorText(int code);
    abstract void finished(String id);
    abstract void killRecognizer();
    abstract void setState(int s);
    abstract void speak(String text);
    abstract void speakDone();
    abstract void startRecognizer();

    static final int IDLE = 0, LISTENING = 1, SPEAKING = 2;

    static final int REQ_MIC = 7001;

    abstract static class Listener {
        void onState(int state) {
        }

        void onPartial(String text) {
        }

        void onFinal(String text) {
        }

        void onError(String message) {
        }

        void onLevel(float level) {
        }

        void onSpeakDone() {
        }
    }

    Context act;

    Listener cb;

    Handler ui = new Handler(Looper.getMainLooper());

    AudioManager audio;

    TextToSpeech tts;

    boolean ttsReady = false;

    boolean ttsFailed = false;

    String pending;

    SpeechRecognizer sr;

    int state = IDLE;

    int gen = 0;

    int session = 0;

    int attempt = 0;

    boolean destroyed = false;

    boolean focused = false;

    AudioManager.OnAudioFocusChangeListener focusListener =
        new AudioManager.OnAudioFocusChangeListener() {
            @Override
            public void onAudioFocusChange(int change) {
            }
        };

    Runnable doneRunnable = new Runnable() {
        @Override
        public void run() {
            speakDone();
        }
    };

    Runnable initWatch = new Runnable() {
        @Override
        public void run() {
            if (destroyed || ttsReady) return;
            ttsFailed = true;
            if (pending != null) {
                pending = null;
                speakDone();
            }
        }
    };

    Runnable speakWatch = new Runnable() {
        @Override
        public void run() {
            if (destroyed || state != SPEAKING) return;
            gen++;
            try {
                if (tts != null) tts.stop();
            } catch (Exception e) {
                // ignore
            }
            speakDone();
        }
    };

    Runnable listenWatch = new Runnable() {
        @Override
        public void run() {
            if (destroyed || state != LISTENING) return;
            session++;
            killRecognizer();
            setState(IDLE);
            cb.onLevel(0f);
            cb.onError(errorText(SpeechRecognizer.ERROR_SPEECH_TIMEOUT));
        }
    };

    void onTtsInit(int status) {
        if (destroyed) return;
        if (status != TextToSpeech.SUCCESS || tts == null) {
            ttsFailed = true;
            if (pending != null) {
                pending = null;
                ui.post(doneRunnable);
            }
            return;
        }
        int r = tts.setLanguage(Lang.speechLocale(act));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (tts.setLanguage(Locale.getDefault()) < 0) tts.setLanguage(Locale.US);
        }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
            }

            @Override
            public void onDone(final String id) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        finished(id);
                    }
                });
            }

            @Override
            public void onError(final String id) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        finished(id);
                    }
                });
            }

            @Override
            public void onError(final String id, int errorCode) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        finished(id);
                    }
                });
            }
        });
        ttsReady = true;
        ttsFailed = false;
        ui.removeCallbacks(initWatch);
        if (pending != null) {
            String p = pending;
            pending = null;
            speak(p);
        }
    }

    int state() {
        return state;
    }

    String ttsStatus() {
        return ttsFailed ? "failed" : (ttsReady ? "ready" : "loading");
    }

    boolean recognitionAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(act) || pickService() != null;
    }

    boolean hasPermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    void requestPermission() {
        if (Build.VERSION.SDK_INT >= 23) {
            if (act instanceof Activity) ((Activity) act).requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }
    }

    void focus(boolean on) {
        if (audio == null) return;
        try {
            if (on && !focused) {
                focused = audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            } else if (!on && focused) {
                audio.abandonAudioFocus(focusListener);
                focused = false;
            }
        } catch (Exception e) {
            focused = false;
        }
    }

    void listen() {
        if (destroyed) return;
        attempt = 0;
        session++;
        startRecognizer();
    }

    boolean live(int my) {
        return !destroyed && my == session && state == LISTENING;
    }

    void armListenWatch(long ms) {
        ui.removeCallbacks(listenWatch);
        ui.postDelayed(listenWatch, ms);
    }
}
