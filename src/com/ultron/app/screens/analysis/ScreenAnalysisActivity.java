package com.ultron.app;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/**
 * Invisible activity used by Screen Analysis. It only shows Android's own "start capturing?" prompt.
 * Nothing is captured unless the user taps Allow there. One approval = one screenshot.
 */
public class ScreenAnalysisActivity extends Activity {
    private static final int REQ_CAPTURE = 7401;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { // recreated by the system: the original request is gone
            finish();
            return;
        }
        try {
            MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(captureIntent(m), REQ_CAPTURE);
        } catch (RuntimeException e) {
            ScreenAnalysis.onFailed("Could not ask Android for screen capture: " + e.getMessage());
            finish();
        }
    }

    /** Android 14+ offers "share one app". Ask for the whole screen so the analysis sees what the user sees. */
    private Intent captureIntent(MediaProjectionManager m) {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Class<?> cfg = Class.forName("android.media.projection.MediaProjectionConfig");
                Object conf = cfg.getMethod("createConfigForDefaultDisplay").invoke(null);
                return (Intent) MediaProjectionManager.class
                    .getMethod("createScreenCaptureIntent", cfg).invoke(m, conf);
            } catch (Throwable e) {
                // fall back to the normal prompt
            }
        }
        return m.createScreenCaptureIntent();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_CAPTURE) return;
        if (res == RESULT_OK && data != null) {
            try {
                Intent s = new Intent(this, ScreenAnalysisService.class);
                s.putExtra(ScreenAnalysisService.EXTRA_CODE, res);
                s.putExtra(ScreenAnalysisService.EXTRA_DATA, data);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
                else startService(s);
            } catch (RuntimeException e) {
                ScreenAnalysis.onFailed("Could not start the capture: " + e.getMessage());
            }
        } else {
            ScreenAnalysis.onCancelled();
        }
        finish();
    }
}
