package com.ultron.app;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

public class ToggleView extends View {
    interface OnChange {
        void onChange(boolean on);
    }

    private boolean on = false;
    private float t = 0f;
    private OnChange listener;
    private ValueAnimator anim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final ArgbEvaluator ev = new ArgbEvaluator();

    public ToggleView(Context c) {
        super(c);
        setClickable(true);
        setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setChecked(!on, true);
                if (listener != null) listener.onChange(on);
            }
        });
    }

    void setOnChange(OnChange l) {
        listener = l;
    }

    boolean isChecked() {
        return on;
    }

    void setChecked(boolean v, boolean animate) {
        on = v;
        if (anim != null) anim.cancel();
        if (!animate) {
            t = v ? 1f : 0f;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(t, v ? 1f : 0f);
        anim.setDuration(200);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                t = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Theme.dp(getContext(), 52), Theme.dp(getContext(), 30));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        p.setColor((Integer) ev.evaluate(t, 0xFF262B45, 0xFF0EA5C6));
        r.set(0, 0, w, h);
        canvas.drawRoundRect(r, h / 2f, h / 2f, p);
        float kr = h / 2f - Theme.dp(getContext(), 3);
        float x = h / 2f + t * (w - h);
        p.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, h / 2f, kr, p);
    }
}
