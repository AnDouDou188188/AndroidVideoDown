package com.ayf.androidvideodown.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

public class ProcessingRingView extends View {

    public interface OnDoneListener {
        void onDone();
    }

    private final String label;
    private final int countdownFrom;
    private final OnDoneListener doneListener;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private int frame = 0;
    private double orbit = 0;
    private long elapsedMs = 0;
    private double pct = 4;
    private int secs = 0;
    private boolean done = false;
    private boolean running = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            tick();
            invalidate();
            postDelayed(this, 50);
        }
    };

    public ProcessingRingView(Context context, String label, int countdownFrom, OnDoneListener listener) {
        super(context);
        this.label = label;
        this.countdownFrom = countdownFrom;
        this.doneListener = listener;
        this.orbit = Math.random() * Math.PI * 2;
        this.pct = countdownFrom > 0 ? 100 : 4;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!running) {
            running = true;
            postDelayed(ticker, 50);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    private void tick() {
        frame++;
        elapsedMs += 50;
        if (countdownFrom > 0) {
            double totalMs = countdownFrom * 1000.0;
            double remain = totalMs - elapsedMs;
            if (remain < 0) {
                remain = 0;
            }
            pct = remain / totalMs * 100.0;
            secs = (int) Math.ceil(remain / 1000.0);
            if (remain <= 0 && !done) {
                done = true;
                if (doneListener != null) {
                    doneListener.onDone();
                }
            }
        } else {
            if (pct < 98) {
                double gap = 98 - pct;
                pct = pct + gap * 0.018 + (gap < 6 ? 0.03 : 0.10);
                if (pct > 98) {
                    pct = 98;
                }
            }
            secs = (int) Math.floor(elapsedMs / 1000.0);
        }
    }

    private int ringColor(double t) {
        if (t < 0.55) {
            return mix(new int[]{99, 230, 255}, new int[]{140, 123, 255}, t / 0.55);
        }
        return mix(new int[]{140, 123, 255}, new int[]{255, 111, 184}, (t - 0.55) / 0.45);
    }

    private static int mix(int[] c1, int[] c2, double t) {
        int r = (int) Math.round(c1[0] + (c2[0] - c1[0]) * t);
        int g = (int) Math.round(c1[1] + (c2[1] - c1[1]) * t);
        int b = (int) Math.round(c1[2] + (c2[2] - c1[2]) * t);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private void drawAmbient(Canvas canvas, float cx, float cy, float R) {
        float density = getResources().getDisplayMetrics().density;
        double pulse = 0.86 + 0.14 * Math.sin(frame * 0.10);
        float ambientR = (float) (R * 2.1 * pulse);
        paint.setShader(new RadialGradient(cx, cy, ambientR,
                new int[]{0x29FF6FB8, 0x1A8C7BFF, 0x0063E6FF},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        canvas.drawCircle(cx, cy, ambientR, paint);
        paint.setShader(null);

        double a0 = orbit + frame * 0.010;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        for (int i = 0; i < 3; i++) {
            double a = a0 + i * (Math.PI * 2 / 3);
            paint.setColor(i == 0 ? 0x33FF8FB1 : 0x248CC8FF);
            arcRect.set(cx - R - 16 * density, cy - R - 16 * density,
                    cx + R + 16 * density, cy + R + 16 * density);
            canvas.drawArc(arcRect, (float) Math.toDegrees(a), (float) Math.toDegrees(0.55), false, paint);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float cx = w / 2f;
        float cy = h / 2f;
        float R = Math.min(w, h) * 0.30f;
        float lw = Math.max(5 * density, R * 0.075f);

        drawAmbient(canvas, cx, cy, R);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setColor(0x1FFFFFFF);
        paint.setStrokeWidth(lw);
        canvas.drawCircle(cx, cy, R, paint);

        float start = -90f;
        float sweep = (float) (360.0 * pct / 100.0);
        int seg = 140;
        paint.setStrokeWidth(lw);
        paint.setStrokeCap(Paint.Cap.ROUND);
        arcRect.set(cx - R, cy - R, cx + R, cy + R);
        for (int i = 0; i < seg; i++) {
            double t0 = (double) i / seg;
            double t1 = (double) (i + 1) / seg;
            paint.setColor(ringColor(t0));
            canvas.drawArc(arcRect, start + sweep * (float) t0, sweep * (float) (t1 - t0) + 0.34f, false, paint);
        }

        double ang = Math.toRadians(start + sweep);
        float px = (float) (cx + Math.cos(ang) * R);
        float py = (float) (cy + Math.sin(ang) * R);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(px, py, lw * 2.6f,
                new int[]{0xF2FFFFFF, 0xBFFF8FB1, 0x00FF6FB8},
                new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(px, py, lw * 2.6f, paint);
        paint.setShader(null);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(px, py, lw * 0.42f, paint);

        drawCenteredText(canvas, String.valueOf(secs), cx, cy - R * 0.10f, R * 0.62f, 0xF7FFFFFF, true);
        drawCenteredText(canvas, "秒", cx, cy + R * 0.26f, R * 0.16f, 0x9EFFFFFF, false);
        drawCenteredText(canvas, label, cx, cy + R * 0.55f, R * 0.17f, 0xD1FFFFFF, false);
    }

    private void drawCenteredText(Canvas canvas, String text, float cx, float cy, float sizePx, int color,
                                  boolean bold) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(sizePx);
        paint.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = cy + (fm.descent - fm.ascent) / 2f - fm.descent;
        canvas.drawText(text, cx, baseline, paint);
    }
}
