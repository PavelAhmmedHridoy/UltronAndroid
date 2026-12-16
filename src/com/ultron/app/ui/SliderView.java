package com.ultron.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

public class SliderView extends View {
    interface OnValue {
        void onValue(float v, boolean fromUser);
    }

    private final float min = 0f;
    private final float max = 2f;
    private final float step = 0.1f;
    private float value = 1f;
    private OnValue listener;
    private final float pad;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SliderView(Context c) {
        super(c);
        pad = Theme.dp(c, 14);
        track.setColor(0xFF262B45);
        track.setStrokeWidth(Theme.dp(c, 6));
        track.setStrokeCap(Paint.Cap.ROUND);
        fill.setStrokeWidth(Theme.dp(c, 6));
        fill.setStrokeCap(Paint.Cap.ROUND);
        knob.setColor(0xFFFFFFFF);
        halo.setColor(0x4422D3EE);
    }

    void setOnValue(OnValue l) {
        listener = l;
    }

    float getValue() {
        return value;
    }

    void setValue(float v) {
        value = Math.max(min, Math.min(max, v));
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(resolveSize(Theme.dp(getContext(), 200), w), Theme.dp(getContext(), 38));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        fill.setShader(new LinearGradient(pad, 0, Math.max(pad + 1f, w - pad), 0,
            Theme.CYAN, Theme.VIOLET, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float y = getHeight() / 2f;
        float left = pad;
        float right = getWidth() - pad;
        float kx = left + (value - min) / (max - min) * (right - left);
        canvas.drawLine(left, y, right, y, track);
        canvas.drawLine(left, y, kx, y, fill);
        canvas.drawCircle(kx, y, Theme.dp(getContext(), 14), halo);
        canvas.drawCircle(kx, y, Theme.dp(getContext(), 10), knob);
    }

    private void update(float x) {
        float left = pad;
        float right = getWidth() - pad;
        float f = Math.max(0f, Math.min(1f, (x - left) / (right - left)));
        float v = min + f * (max - min);
        v = Math.round(v / step) * step;
        v = Math.max(min, Math.min(max, v));
        if (v != value) {
            value = v;
            invalidate();
            if (listener != null) listener.onValue(value, true);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            update(e.getX());
            return true;
        }
        if (a == MotionEvent.ACTION_MOVE) {
            update(e.getX());
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        return super.onTouchEvent(e);
    }
}
