package com.ultron.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.io.InputStream;

/** Home head: animated HUD GIF, tinted a different color for each state. */
public class UltronHeadView extends View {
    static final int IDLE = 0, LISTEN = 1, THINK = 2, SPEAK = 3;

    private final Paint gifP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Movie movie;
    private int dur = 1000;
    private float mw = 600f, mh = 337f;

    private float w, h, cx, cy, s = 1f;
    private int mode = IDLE;
    private double pos = 0;
    private float level = 0f, targetLevel = 0f, energy = 0.2f, flare = 0f;
    private int rgb = Theme.SLEEP, appliedRgb = -1;
    private long last = 0;

    public UltronHeadView(Context c) {
        super(c);
        init();
    }

    public UltronHeadView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    void setMode(int m) {
        if (m != mode && m != IDLE) flare = Math.max(flare, 0.35f);
        mode = m;
        invalidate();
    }

    void setLevel(float l) {
        targetLevel = Math.max(0f, Math.min(1f, l));
    }

    private void init() {
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        try {
            InputStream in = getResources().openRawResource(R.raw.hud_ultron);
            movie = Movie.decodeStream(in);
            in.close();
        } catch (Exception e) {
            movie = null;
        }
        if (movie != null) {
            dur = movie.duration() > 0 ? movie.duration() : 1000;
            mw = movie.width() > 0 ? movie.width() : 600f;
            mh = movie.height() > 0 ? movie.height() : 337f;
        }
        gifP.setFilterBitmap(true);
    }

    @Override
    protected void onSizeChanged(int width, int height, int ow, int oh) {
        w = width;
        h = height;
        cx = w / 2f;
        cy = h / 2f;
        s = Math.min(w / 330f, h / 290f);
        if (s <= 0f) s = 1f;
        float r = Math.max(1f, Math.min(w, h) * 0.5f);
        glowP.setShader(new RadialGradient(cx, cy, r,
            new int[]{0xFFFFFFFF, 0x55FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        appliedRgb = -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_UP:
                flare = 1f;
                performClick();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private static int mix(int a, int b, float f) {
        int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int g = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return (r << 16) | (g << 8) | bl;
    }

    private void applyColor() {
        float r = ((rgb >> 16) & 255) / 255f;
        float g = ((rgb >> 8) & 255) / 255f;
        float b = (rgb & 255) / 255f;
        // brightness of the GIF pixel -> alpha, and the pixel is painted in the state color
        gifP.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            r, 0, 0, 0, 0,
            g, 0, 0, 0, 0,
            b, 0, 0, 0, 0,
            2f, 0, 0, 0, 0})));
        glowP.setColorFilter(new PorterDuffColorFilter(0xFF000000 | rgb, PorterDuff.Mode.SRC_IN));
        appliedRgb = rgb;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (w <= 0f || h <= 0f) return;
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 16f : Math.min(50f, now - last);
        last = now;

        float speed = mode == THINK ? 2.2f : (mode == LISTEN ? 1.4f : (mode == SPEAK ? 1.6f : 0.6f));
        speed *= 1f + 0.8f * flare;
        pos += dt * speed;

        float tEnergy = mode == IDLE ? 0.2f : (mode == LISTEN ? 0.7f : (mode == THINK ? 0.9f : 1f));
        energy += (tEnergy - energy) * 0.06f;
        level += (targetLevel - level) * 0.25f;
        flare = Math.max(0f, flare - dt * 0.0016f);

        int target = mode == LISTEN ? Theme.LISTEN : (mode == THINK ? Theme.THINK
            : (mode == SPEAK ? Theme.TALK : Theme.SLEEP));
        rgb = mix(rgb, target, 0.12f);
        if (rgb != appliedRgb) applyColor();

        float pulseG = mode == SPEAK ? 0.12f * (float) Math.sin(pos * 0.014) : 0f;
        glowP.setAlpha((int) (255 * Math.max(0f, Math.min(1f, 0.08f + 0.28f * energy + 0.22f * level + pulseG))));
        canvas.drawCircle(cx, cy, Math.min(w, h) * 0.5f, glowP);

        if (movie != null) {
            movie.setTime((int) (pos % dur));
            float pulse = 1f + 0.035f * level + 0.08f * flare
                + (mode == SPEAK ? 0.02f * (float) Math.sin(pos * 0.012) : 0f);
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(s * pulse, s * pulse);
            movie.draw(canvas, -mw / 2f, -mh / 2f, gifP);
            canvas.restore();
        }
        postInvalidateOnAnimation();
    }
}
