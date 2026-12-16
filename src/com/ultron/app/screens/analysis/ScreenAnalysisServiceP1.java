package com.ultron.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.nio.ByteBuffer;

/**
 * Screen Analysis capture. Started only after the user tapped Analyze AND allowed Android's capture prompt.
 * It takes ONE frame, hands it to {@link ScreenAnalysis}, then stops the projection and itself. It never
 * keeps capturing, and it is separate from Screen share (ScreenShareService) and from App Interaction.
 */

abstract class ScreenAnalysisServiceP1 extends Service {
    abstract void cleanup();

    static final String EXTRA_CODE = "code";

    static final String EXTRA_DATA = "data";

    static final int NOTE_ID = 7305;

    static final String CHANNEL = "ultron_analysis_v1";

    static final long SETTLE_MS = 700;

   // let the permission prompt and the invisible activity go away
    static final long TIMEOUT_MS = 3500;

 // give up if no frame arrives

    Handler main = new Handler(Looper.getMainLooper());

    Object lock = new Object();

    MediaProjection projection;

    VirtualDisplay vdisplay;

    ImageReader reader;

    HandlerThread thread;

    Image held;

    boolean started = false;

    boolean done = false;

    long beganAt;

    Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (done) return;
            Bitmap b = grab();
            if (b != null) {
                finish(b, null);
                return;
            }
            if (SystemClock.uptimeMillis() - beganAt > TIMEOUT_MS) {
                finish(null, "No screen image arrived. Try again.");
                return;
            }
            main.postDelayed(this, 80);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (started) return START_NOT_STICKY;
        final Intent data = i == null ? null : (Intent) i.getParcelableExtra(EXTRA_DATA);
        if (data == null) {
            ScreenAnalysis.onFailed("Screen capture permission was not received.");
            stopSelf();
            return START_NOT_STICKY;
        }
        started = true;
        final int code = i.getIntExtra(EXTRA_CODE, 0);
        try {
            startFg();
        } catch (RuntimeException e) {
            started = false;
            ScreenAnalysis.onFailed("Android would not start the capture service: " + e.getMessage());
            stopSelf();
            return START_NOT_STICKY;
        }
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                begin(code, data);
            }
        }, SETTLE_MS);
        return START_NOT_STICKY;
    }

    void startFg() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ultron screen analysis",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("Ultron is analysing one screenshot")
            .setContentText("It stops by itself right after.")
            .setOngoing(true);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTE_ID, n);
        }
    }

    void begin(int code, Intent data) {
        if (done) return;
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) {
                finish(null, "Screen capture permission was not granted.");
                return;
            }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            finish(null, "Screen capture was stopped before an image arrived.");
                        }
                    });
                }
            }, main);

            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            float scale = Math.min(1f, 1600f / Math.max(dm.widthPixels, dm.heightPixels));
            int w = Math.max(2, Math.round(dm.widthPixels * scale));
            int h = Math.max(2, Math.round(dm.heightPixels * scale));

            thread = new HandlerThread("ultron-analysis-shot");
            thread.start();
            Handler shotHandler = new Handler(thread.getLooper());
            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    keepLatest(r);
                }
            }, shotHandler);
            vdisplay = projection.createVirtualDisplay("ultron-analysis", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, shotHandler);
            beganAt = SystemClock.uptimeMillis();
            main.postDelayed(poll, 80);
        } catch (Exception e) {
            finish(null, "Screen capture failed: " + e.getMessage());
        }
    }

    void keepLatest(ImageReader r) {
        synchronized (lock) {
            Image n = null;
            try {
                n = r.acquireLatestImage();
            } catch (Exception e) {
                n = null;
            }
            if (n == null) return;
            Image old = held;
            held = n;
            if (old != null) old.close();
        }
    }

    Bitmap grab() {
        synchronized (lock) {
            if (held == null) return null;
            try {
                Image.Plane pl = held.getPlanes()[0];
                ByteBuffer buf = pl.getBuffer();
                int rowPixels = pl.getRowStride() / pl.getPixelStride();
                Bitmap full = Bitmap.createBitmap(rowPixels, held.getHeight(), Bitmap.Config.ARGB_8888);
                buf.rewind();
                full.copyPixelsFromBuffer(buf);
                if (rowPixels == held.getWidth()) return full;
                Bitmap crop = Bitmap.createBitmap(full, 0, 0, held.getWidth(), held.getHeight());
                full.recycle();
                return crop;
            } catch (Exception e) {
                return null;
            }
        }
    }

    void finish(Bitmap b, String err) {
        if (done) {
            if (b != null) b.recycle();
            return;
        }
        done = true;
        main.removeCallbacks(poll);
        cleanup();
        stopSelf();
        if (b != null) ScreenAnalysis.onCaptured(b);
        else ScreenAnalysis.onFailed(err == null ? "Screen capture failed." : err);
    }
}
