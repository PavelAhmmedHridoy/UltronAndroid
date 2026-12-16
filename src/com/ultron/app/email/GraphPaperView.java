package com.ultron.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Graph paper: grid background, two bars per day (received, replied). Touch a day to pick it. Works for 7, 14 or 30 days. */
final class GraphPaperView extends View {
    interface OnPick {
        void onPick(int index);
    }

    private final Paint grid = new Paint();
    private final Paint gridBold = new Paint();
    private final Paint bar1 = new Paint();
    private final Paint bar2 = new Paint();
    private final Paint txt = new Paint();
    private final Paint axis = new Paint();
    private final Paint hi = new Paint();
    private String[] labels = new String[0];
    private int[] a = new int[0];
    private int[] b = new int[0];
    private int picked = -1;
    private OnPick listener;

    GraphPaperView(Context c) {
        super(c);
        grid.setColor(0x227FA8F0);
        grid.setStrokeWidth(1f);
        gridBold.setColor(0x447FA8F0);
        gridBold.setStrokeWidth(1.5f);
        bar1.setColor(Theme.BLUE);
        bar1.setAntiAlias(true);
        bar2.setColor(Theme.GREEN);
        bar2.setAntiAlias(true);
        txt.setColor(Theme.MUTED);
        txt.setAntiAlias(true);
        txt.setTextSize(Ui.dp(c, 10));
        axis.setColor(Theme.MUTED);
        axis.setStrokeWidth(2f);
        hi.setColor(0x22FFFFFF);
    }

    void setData(String[] labels, int[] received, int[] replied) {
        this.labels = labels;
        this.a = received;
        this.b = replied;
        this.picked = -1;
        invalidate();
    }

    void setOnPick(OnPick l) {
        this.listener = l;
    }

    private float left() {
        return Ui.dp(getContext(), 30);
    }

    private float right() {
        return getWidth() - Ui.dp(getContext(), 8);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 230));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int n = a.length;
        if (n == 0) return false;
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float slot = (right() - left()) / n;
            int idx = (int) ((e.getX() - left()) / slot);
            if (idx >= 0 && idx < n && idx != picked) {
                picked = idx;
                invalidate();
                if (listener != null) listener.onPick(idx);
            }
            return true;
        }
        return act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL;
    }

    @Override
    protected void onDraw(Canvas cv) {
        Context c = getContext();
        float W = getWidth();
        float H = getHeight();
        cv.drawColor(0xFF11151B);
        float step = Ui.dp(c, 12);
        int k = 0;
        for (float x = 0; x <= W; x += step, k++) cv.drawLine(x, 0, x, H, k % 5 == 0 ? gridBold : grid);
        k = 0;
        for (float y = 0; y <= H; y += step, k++) cv.drawLine(0, y, W, y, k % 5 == 0 ? gridBold : grid);

        float x0 = left();
        float x1 = right();
        float y0 = Ui.dp(c, 18);
        float y1 = H - Ui.dp(c, 22);
        int max = 4;
        for (int i = 0; i < a.length; i++) max = Math.max(max, a[i]);
        while (max % 4 != 0) max++;
        cv.drawLine(x0, y1, x1, y1, axis);
        cv.drawLine(x0, y0, x0, y1, axis);
        for (int i = 0; i <= 4; i++) {
            float y = y1 - (y1 - y0) * i / 4f;
            cv.drawText(String.valueOf(max * i / 4), Ui.dp(c, 4), y + Ui.dp(c, 3), txt);
        }
        int n = a.length;
        if (n == 0) return;
        float slot = (x1 - x0) / n;
        float bw = slot * 0.34f;
        int every = n <= 8 ? 1 : n <= 16 ? 2 : 5;
        boolean numbers = n <= 14;
        for (int i = 0; i < n; i++) {
            float sx = x0 + slot * i + slot * 0.12f;
            if (i == picked) cv.drawRect(new RectF(x0 + slot * i, y0, x0 + slot * (i + 1), y1), hi);
            float h1 = (y1 - y0) * a[i] / (float) max;
            float h2 = (y1 - y0) * b[i] / (float) max;
            if (a[i] > 0) cv.drawRect(new RectF(sx, y1 - h1, sx + bw, y1), bar1);
            if (b[i] > 0) cv.drawRect(new RectF(sx + bw + 2, y1 - h2, sx + bw * 2 + 2, y1), bar2);
            if (numbers && a[i] > 0) cv.drawText(String.valueOf(a[i]), sx, y1 - h1 - Ui.dp(c, 2), txt);
            if ((n - 1 - i) % every == 0) cv.drawText(labels[i], sx, H - Ui.dp(c, 6), txt);
        }
        cv.drawRect(new RectF(x1 - Ui.dp(c, 150), Ui.dp(c, 4), x1 - Ui.dp(c, 140), Ui.dp(c, 14)), bar1);
        cv.drawText("received", x1 - Ui.dp(c, 136), Ui.dp(c, 13), txt);
        cv.drawRect(new RectF(x1 - Ui.dp(c, 70), Ui.dp(c, 4), x1 - Ui.dp(c, 60), Ui.dp(c, 14)), bar2);
        cv.drawText("replied", x1 - Ui.dp(c, 56), Ui.dp(c, 13), txt);
    }
}
