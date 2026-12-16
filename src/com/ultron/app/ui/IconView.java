package com.ultron.app;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class IconView extends View {
    static final int BACK = 0, SETTINGS = 1, PLUS = 2, SEND = 3, STOP = 4, TRASH = 5, COPY = 6,
        CHEVRON = 7, CHECK = 8, EYE = 9, EYE_OFF = 10, CLOSE = 11, KEY = 12, CHIP = 13,
        SPARK = 14, BOLT = 15, HOME = 16, CHAT = 17, DASH = 18, MIC = 19, SPEAKER = 20;

    private int type = 0;
    private int color = Theme.TEXT2;
    private float stroke = 2f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public IconView(Context c) {
        this(c, null);
    }

    public IconView(Context c, AttributeSet attrs) {
        super(c, attrs);
        if (attrs != null) {
            TypedArray a = c.obtainStyledAttributes(attrs, R.styleable.IconView);
            type = a.getInt(R.styleable.IconView_iconType, 0);
            color = a.getColor(R.styleable.IconView_iconColor, color);
            stroke = a.getFloat(R.styleable.IconView_iconStroke, 2f);
            a.recycle();
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void setType(int t) {
        type = t;
        invalidate();
    }

    void setColor(int c) {
        color = c;
        invalidate();
    }

    private void l(Canvas c, float a, float b, float d, float e) {
        c.drawLine(a, b, d, e, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        float s = Math.min(w, h);
        if (s <= 0) return;
        canvas.save();
        canvas.translate(getPaddingLeft() + (w - s) / 2f, getPaddingTop() + (h - s) / 2f);
        canvas.scale(s / 24f, s / 24f);
        paint.setColor(color);
        paint.setStrokeWidth(stroke);
        paint.setStyle(Paint.Style.STROKE);
        path.reset();
        switch (type) {
            case BACK:
                l(canvas, 19, 12, 5, 12);
                l(canvas, 12, 5, 5, 12);
                l(canvas, 5, 12, 12, 19);
                break;
            case SETTINGS:
                float[] ys = {6f, 12f, 18f};
                float[] xs = {15f, 8f, 16f};
                for (int i = 0; i < 3; i++) {
                    l(canvas, 3, ys[i], xs[i] - 3.4f, ys[i]);
                    l(canvas, xs[i] + 3.4f, ys[i], 21, ys[i]);
                    canvas.drawCircle(xs[i], ys[i], 2.3f, paint);
                }
                break;
            case PLUS:
                l(canvas, 12, 5, 12, 19);
                l(canvas, 5, 12, 19, 12);
                break;
            case SEND:
                l(canvas, 12, 19, 12, 5);
                l(canvas, 5, 12, 12, 5);
                l(canvas, 19, 12, 12, 5);
                break;
            case STOP:
                paint.setStyle(Paint.Style.FILL);
                rect.set(6, 6, 18, 18);
                canvas.drawRoundRect(rect, 3f, 3f, paint);
                break;
            case TRASH:
                l(canvas, 4, 7, 20, 7);
                path.moveTo(6, 7);
                path.lineTo(7, 20);
                path.lineTo(17, 20);
                path.lineTo(18, 7);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(9, 7);
                path.lineTo(9, 4);
                path.lineTo(15, 4);
                path.lineTo(15, 7);
                canvas.drawPath(path, paint);
                l(canvas, 10, 11, 10, 16);
                l(canvas, 14, 11, 14, 16);
                break;
            case COPY:
                rect.set(8, 8, 20, 20);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, paint);
                path.moveTo(15, 4);
                path.lineTo(6.5f, 4);
                path.quadTo(4, 4, 4, 6.5f);
                path.lineTo(4, 15);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON:
                l(canvas, 6, 9, 12, 15);
                l(canvas, 12, 15, 18, 9);
                break;
            case CHECK:
                l(canvas, 5, 12.5f, 10, 17.5f);
                l(canvas, 10, 17.5f, 19, 7);
                break;
            case EYE:
            case EYE_OFF:
                path.moveTo(2, 12);
                path.quadTo(12, 3, 22, 12);
                path.quadTo(12, 21, 2, 12);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(12, 12, 3f, paint);
                if (type == EYE_OFF) l(canvas, 4, 4, 20, 20);
                break;
            case CLOSE:
                l(canvas, 6, 6, 18, 18);
                l(canvas, 18, 6, 6, 18);
                break;
            case KEY:
                canvas.drawCircle(8, 16, 4f, paint);
                l(canvas, 11, 13, 20, 4);
                l(canvas, 17, 7, 20, 10);
                break;
            case CHIP:
                rect.set(7, 7, 17, 17);
                canvas.drawRoundRect(rect, 2f, 2f, paint);
                l(canvas, 10, 3, 10, 7);
                l(canvas, 14, 3, 14, 7);
                l(canvas, 10, 17, 10, 21);
                l(canvas, 14, 17, 14, 21);
                l(canvas, 3, 10, 7, 10);
                l(canvas, 3, 14, 7, 14);
                l(canvas, 17, 10, 21, 10);
                l(canvas, 17, 14, 21, 14);
                break;
            case SPARK:
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(12, 2);
                path.lineTo(14.3f, 9.7f);
                path.lineTo(22, 12);
                path.lineTo(14.3f, 14.3f);
                path.lineTo(12, 22);
                path.lineTo(9.7f, 14.3f);
                path.lineTo(2, 12);
                path.lineTo(9.7f, 9.7f);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case BOLT:
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(13, 2);
                path.lineTo(4, 14);
                path.lineTo(11, 14);
                path.lineTo(10, 22);
                path.lineTo(20, 9);
                path.lineTo(13, 9);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case HOME:
                path.moveTo(3, 11);
                path.lineTo(12, 3.5f);
                path.lineTo(21, 11);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(5.5f, 9.5f);
                path.lineTo(5.5f, 20);
                path.lineTo(18.5f, 20);
                path.lineTo(18.5f, 9.5f);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(10, 20);
                path.lineTo(10, 14);
                path.lineTo(14, 14);
                path.lineTo(14, 20);
                canvas.drawPath(path, paint);
                break;
            case CHAT:
                rect.set(3, 4, 21, 16);
                canvas.drawRoundRect(rect, 4f, 4f, paint);
                path.moveTo(8, 16);
                path.lineTo(8, 20.5f);
                path.lineTo(13, 16);
                canvas.drawPath(path, paint);
                break;
            case DASH:
                rect.set(4, 4, 10.5f, 12);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(13.5f, 4, 20, 9);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(13.5f, 12, 20, 20);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(4, 15, 10.5f, 20);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                break;
            case MIC:
                rect.set(9, 3, 15, 14);
                canvas.drawRoundRect(rect, 3f, 3f, paint);
                rect.set(5, 8, 19, 19);
                canvas.drawArc(rect, 0, 180, false, paint);
                l(canvas, 12, 19, 12, 22);
                l(canvas, 8.5f, 22, 15.5f, 22);
                break;
            case SPEAKER:
                path.moveTo(4, 9.5f);
                path.lineTo(8, 9.5f);
                path.lineTo(13, 5);
                path.lineTo(13, 19);
                path.lineTo(8, 14.5f);
                path.lineTo(4, 14.5f);
                path.close();
                canvas.drawPath(path, paint);
                rect.set(9.5f, 8.5f, 18.5f, 15.5f);
                canvas.drawArc(rect, -50, 100, false, paint);
                rect.set(6, 4.5f, 22, 19.5f);
                canvas.drawArc(rect, -50, 100, false, paint);
                break;
            default:
                break;
        }
        canvas.restore();
    }
}
