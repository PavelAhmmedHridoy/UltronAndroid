package com.ultron.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public class OrbView extends View {
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pupil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float cx, cy, r;
    private float angle = 30f, pulse = 0f, speed = 1f;
    private long last = 0;
    private boolean animated = true;
    private boolean thinking = false;

    public OrbView(Context c) {
        super(c);
        init();
    }

    public OrbView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        ring.setStyle(Paint.Style.STROKE);
        ring2.setStyle(Paint.Style.STROKE);
        ring2.setStrokeCap(Paint.Cap.ROUND);
        pupil.setColor(0xCCFFFFFF);
    }

    void setThinking(boolean t) {
        thinking = t;
        invalidate();
    }

    void setAnimated(boolean a) {
        animated = a;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        r = Math.min(w, h) / 2f;
        if (r <= 0f) return;
        glow.setShader(new RadialGradient(cx, cy, r,
            new int[]{0x8822D3EE, 0x447C3AED, 0x00000000}, new float[]{0.3f, 0.68f, 1f},
            Shader.TileMode.CLAMP));
        ring.setStrokeWidth(r * 0.13f);
        ring.setShader(new SweepGradient(cx, cy,
            new int[]{Theme.CYAN, Theme.VIOLET, Theme.BLUE, Theme.CYAN}, null));
        ring2.setStrokeWidth(Math.max(1f, r * 0.035f));
        ring2.setColor(0x9922D3EE);
        core.setShader(new RadialGradient(cx - r * 0.12f, cy - r * 0.14f, r * 0.5f,
            new int[]{0xFFFFFFFF, 0xFF22D3EE, 0xFF7C3AED}, new float[]{0f, 0.4f, 1f},
            Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (r <= 0f) return;
        if (animated) {
            long now = SystemClock.uptimeMillis();
            float dt = last == 0 ? 16f : Math.min(50f, now - last);
            last = now;
            speed += ((thinking ? 3f : 1f) - speed) * 0.08f;
            angle = (angle + dt * 0.05f * speed) % 360f;
            pulse += dt * 0.003f * speed;
        }
        float s = (float) Math.sin(pulse);
        glow.setAlpha((int) (205 + 50 * s));
        canvas.drawCircle(cx, cy, r, glow);

        float rr = r * 0.58f;
        canvas.save();
        canvas.rotate(angle, cx, cy);
        oval.set(cx - rr, cy - rr, cx + rr, cy + rr);
        canvas.drawOval(oval, ring);
        canvas.restore();

        float r2 = r * 0.8f;
        canvas.save();
        canvas.rotate(-angle * 1.7f, cx, cy);
        oval.set(cx - r2, cy - r2, cx + r2, cy + r2);
        for (int i = 0; i < 3; i++) canvas.drawArc(oval, i * 120f, 52f, false, ring2);
        canvas.restore();

        canvas.drawCircle(cx, cy, r * 0.36f * (1f + 0.04f * s), core);
        canvas.drawCircle(cx - r * 0.1f, cy - r * 0.12f, r * 0.06f, pupil);
        if (animated) postInvalidateOnAnimation();
    }
}
