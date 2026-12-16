package com.ultron.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;

/**
 * Screen share with Ultron. Captures the screen and floats an orb. Tap the orb for a chat panel: type, tap a
 * quick button, or use the mic. Ultron looks at the newest screenshot, replies in the panel and aloud.
 */

abstract class ScreenShareServiceP2 extends ScreenShareServiceP1 {
    abstract TextView addMsg(boolean user, String text);
    abstract void buildCard();
    abstract void buildPanel();
    abstract void initTts();
    abstract void setState(int s);

    void begin(int code, Intent data) throws Exception {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            throw new Exception("allow \"Display over other apps\" first");
        }
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(code, data);
        if (projection == null) throw new Exception("capture permission was not granted");
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        stopSelf();
                    }
                });
            }
        }, main);

        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        float scale = Math.min(1f, 1600f / Math.max(dm.widthPixels, dm.heightPixels));
        int w = Math.max(2, Math.round(dm.widthPixels * scale));
        int h = Math.max(2, Math.round(dm.heightPixels * scale));

        shotThread = new HandlerThread("ultron-shot");
        shotThread.start();
        Handler shotHandler = new Handler(shotThread.getLooper());
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            @Override
            public void onImageAvailable(ImageReader r) {
                keepLatest(r);
            }
        }, shotHandler);
        vdisplay = projection.createVirtualDisplay("ultron-screen", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, shotHandler);

        running = true;
        muted = !Store.voiceReply(this);
        buildOverlay();
        initTts();
        addMsg(false, "Screen sharing is on and I can see your screen. Tap the orb ONCE to talk to me, or "
            + "DOUBLE-TAP it to open this chat. Here you can type, use the quick buttons, or tap the mic.");
    }

    /** Holds only the newest frame; converting to a bitmap happens when you ask something. */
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
            frameAt = android.os.SystemClock.uptimeMillis();
            if (old != null) old.close();
        }
    }

    Bitmap snapshot() {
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

    // ---------- overlay: orb + chat panel ----------

    int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    TextView tbtn(String s, int color, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(17);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(l);
        return t;
    }

    void buildOverlay() {
        panelW = getResources().getDisplayMetrics().widthPixels - dp(16);

        // the floating orb (shown when the panel is minimised)
        bubble = new FrameLayout(this);
        orb = new OrbView(this);
        bubble.addView(orb, new FrameLayout.LayoutParams(dp(64), dp(64)));
        bubbleLp = new WindowManager.LayoutParams(dp(64), dp(64), overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = dp(10);
        bubbleLp.y = dp(240);
        orb.setOnTouchListener(new View.OnTouchListener() {
            private int sx, sy;
            private float tx, ty;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = bubbleLp.x;
                        sy = bubbleLp.y;
                        tx = e.getRawX();
                        ty = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - tx;
                        float dy = e.getRawY() - ty;
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) {
                            moved = true;
                            main.removeCallbacks(longPress);
                        }
                        if (moved) {
                            bubbleLp.x = sx + (int) dx;
                            bubbleLp.y = sy + (int) dy;
                            try {
                                wm.updateViewLayout(bubble, bubbleLp);
                            } catch (Exception ex) {
                                // view gone
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) onOrbTap();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        main.removeCallbacks(longPress);
                        return true;
                    default:
                        return false;
                }
            }
        });
        wm.addView(bubble, bubbleLp);
        bubble.setVisibility(View.GONE);

        buildPanel();
        buildCard();
        openPanel();
    }

    /** One tap = talk, two quick taps = open the chat panel. */
    void onOrbTap() {
        if (tapPending) {
            main.removeCallbacks(singleTap);
            tapPending = false;
            openPanel();
            return;
        }
        tapPending = true;
        main.postDelayed(singleTap, 320);
    }

    void quickVoice() {
        if (state == 1) {
            if (sr != null) sr.stopListening();
        } else if (state == 3) {
            if (tts != null) tts.stop();
            setState(0);
            hideCard();
        } else if (state == 0) {
            listen();
        }
    }
}
