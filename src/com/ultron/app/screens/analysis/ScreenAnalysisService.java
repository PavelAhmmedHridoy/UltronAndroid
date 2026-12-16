package com.ultron.app;

/**
 * Screen Analysis capture. Started only after the user tapped Analyze AND allowed Android's capture prompt.
 * It takes ONE frame, hands it to {@link ScreenAnalysis}, then stops the projection and itself. It never
 * keeps capturing, and it is separate from Screen share (ScreenShareService) and from App Interaction.
 */

public class ScreenAnalysisService extends ScreenAnalysisServiceP1 {
    void cleanup() {
        try {
            if (projection != null) projection.stop();
        } catch (RuntimeException e) {
            // already stopped
        }
        try {
            if (vdisplay != null) vdisplay.release();
        } catch (RuntimeException e) {
            // already released
        }
        try {
            if (reader != null) reader.close();
        } catch (RuntimeException e) {
            // already closed
        }
        synchronized (lock) {
            if (held != null) {
                try {
                    held.close();
                } catch (RuntimeException e) {
                    // already closed
                }
                held = null;
            }
        }
        if (thread != null) thread.quitSafely();
        projection = null;
        vdisplay = null;
        reader = null;
        thread = null;
        try {
            stopForeground(true);
        } catch (RuntimeException e) {
            // not in the foreground
        }
    }

    @Override
    public void onDestroy() {
        if (!done) {
            done = true;
            main.removeCallbacks(poll);
            cleanup();
            ScreenAnalysis.onFailed("Screen capture was interrupted.");
        }
        super.onDestroy();
    }
}
