package com.ultron.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

public class DotsView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public DotsView(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Theme.dp(getContext(), 44), Theme.dp(getContext(), 22));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        double t = SystemClock.uptimeMillis() / 260.0;
        float cy = getHeight() / 2f;
        float gap = getWidth() / 4f;
        float rad = Theme.dp(getContext(), 3.5f);
        for (int i = 0; i < 3; i++) {
            float k = (float) Math.sin(t - i * 0.9);
            p.setColor(Theme.CYAN);
            p.setAlpha((int) (140 + 115 * (k + 1f) / 2f));
            canvas.drawCircle(gap * (i + 1), cy - k * rad * 0.9f, rad, p);
        }
        postInvalidateOnAnimation();
    }
}
