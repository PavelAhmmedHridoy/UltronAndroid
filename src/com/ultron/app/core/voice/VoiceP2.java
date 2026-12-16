package com.ultron.app;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;

import java.util.List;

/** Recognizer helpers: which speech service, error texts, cleanup. Listening itself is in VoiceP3. */
abstract class VoiceP2 extends VoiceP1 {
    abstract void destroy();
    abstract void killRecognizerLater();
    abstract void stopSpeaking();

    /** True while one recognizer session is open. Callbacks that arrive when it is false are stale: ignored. */
    boolean listening = false;

    ComponentName pickService() {
        try {
            List<ResolveInfo> list = act.getPackageManager()
                .queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0);
            ComponentName best = null;
            if (list != null) {
                for (ResolveInfo ri : list) {
                    ServiceInfo si = ri.serviceInfo;
                    if (si == null) continue;
                    ComponentName cn = new ComponentName(si.packageName, si.name);
                    if (si.packageName.contains("google")) return cn;
                    if (best == null) best = cn;
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean retryable(int code) {
        return code == SpeechRecognizer.ERROR_CLIENT
            || code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
            || code == SpeechRecognizer.ERROR_SERVER
            || code == 11;
    }

    String errorText(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "I didn't catch that. Tap the mic and try again.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Microphone permission is needed.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Speech recognition needs an internet connection.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "The recognizer is busy. Try again in a moment.";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Couldn't access the microphone.";
            case SpeechRecognizer.ERROR_CLIENT:
            case SpeechRecognizer.ERROR_SERVER:
                return "The speech service failed. Make sure the Google app is installed, enabled and up to date.";
            case 11:
                return "The speech service disconnected. Try again.";
            case 12:
            case 13:
                return "Speech recognition doesn't support your language right now.";
            default:
                return "Speech error (" + code + "). Try again.";
        }
    }

    void killRecognizer() {
        listening = false;
        if (sr != null) {
            try {
                sr.destroy();
            } catch (Exception e) {
                // ignore
            }
            sr = null;
        }
    }
}
