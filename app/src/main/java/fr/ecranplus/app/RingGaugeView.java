package fr.ecranplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Jauge circulaire HUD : anneau lumineux cyan, qui passe au rouge et pulse en cas de dépassement. */
public class RingGaugeView extends View {
    private static final int COLOR_CYAN = 0xFF00E5FF;
    private static final int COLOR_CYAN_BRIGHT = 0xFFB8F7FF;
    private static final int COLOR_RED = 0xFFFF4D6D;
    private static final int COLOR_RED_BRIGHT = 0xFFFFC2CE;
    private static final int COLOR_TRACK = 0xFF12242E;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private float density = 1f;
    private float ratio = 0f;
    private boolean over = false;
    private boolean pulsing = false;
    private long pulseStart = 0L;

    private final Runnable pulseRunnable = new Runnable() {
        @Override
        public void run() {
            if (!pulsing) {
                return;
            }
            invalidate();
            postDelayed(this, 33L);
        }
    };

    public RingGaugeView(Context context) {
        super(context);
        init(context);
    }

    public RingGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setState(float ratio, boolean over) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        boolean changed = Math.abs(clamped - this.ratio) > 0.0005f || over != this.over;
        this.ratio = clamped;
        this.over = over;
        if (over) {
            if (!pulsing) {
                pulsing = true;
                pulseStart = System.currentTimeMillis();
                removeCallbacks(pulseRunnable);
                postDelayed(pulseRunnable, 33L);
            }
        } else if (pulsing) {
            pulsing = false;
            removeCallbacks(pulseRunnable);
        }
        if (changed) {
            invalidate();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (over && !pulsing) {
            pulsing = true;
            pulseStart = System.currentTimeMillis();
            removeCallbacks(pulseRunnable);
            postDelayed(pulseRunnable, 33L);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        pulsing = false;
        removeCallbacks(pulseRunnable);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f - 30f * density;
        if (radius <= 0f) {
            return;
        }
        long now = System.currentTimeMillis();
        float pulse = over ? 0.72f + 0.28f * (float) Math.sin((now - pulseStart) / 210.0) : 1f;

        // Graduations HUD autour de l'anneau
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        for (int i = 0; i < 60; i++) {
            double angle = Math.toRadians(-90.0 + i * 6.0);
            boolean major = i % 5 == 0;
            float r1 = radius + 13f * density;
            float r2 = r1 + (major ? 8f : 4f) * density;
            paint.setColor(major ? 0x7700E5FF : 0x3300E5FF);
            paint.setStrokeWidth((major ? 1.6f : 1f) * density);
            canvas.drawLine(cx + (float) Math.cos(angle) * r1, cy + (float) Math.sin(angle) * r1,
                    cx + (float) Math.cos(angle) * r2, cy + (float) Math.sin(angle) * r2, paint);
        }

        // Anneaux fins extérieur et intérieur
        paint.setColor(0x2600E5FF);
        paint.setStrokeWidth(1f * density);
        canvas.drawCircle(cx, cy, radius + 26f * density, paint);
        paint.setColor(0x3800E5FF);
        canvas.drawCircle(cx, cy, radius - 13f * density, paint);

        // Piste
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(9f * density);
        paint.setColor(COLOR_TRACK);
        canvas.drawCircle(cx, cy, radius, paint);

        float sweep = over ? 360f : ratio * 360f;
        if (sweep > 0.1f) {
            arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            int base = over ? COLOR_RED : COLOR_CYAN;
            int r = Color.red(base);
            int g = Color.green(base);
            int b = Color.blue(base);
            int mainAlpha = over ? (int) (255f * (0.68f + 0.32f * pulse)) : 255;

            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(Color.argb((int) (0x26 * pulse), r, g, b));
            paint.setStrokeWidth(23f * density);
            canvas.drawArc(arcRect, -90f, sweep, false, paint);
            paint.setColor(Color.argb((int) (0x55 * pulse), r, g, b));
            paint.setStrokeWidth(15f * density);
            canvas.drawArc(arcRect, -90f, sweep, false, paint);
            paint.setColor(Color.argb(mainAlpha, r, g, b));
            paint.setStrokeWidth(8f * density);
            canvas.drawArc(arcRect, -90f, sweep, false, paint);

            double endAngle = Math.toRadians(-90.0 + sweep);
            float ex = cx + (float) Math.cos(endAngle) * radius;
            float ey = cy + (float) Math.sin(endAngle) * radius;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb((int) (0x44 * pulse), r, g, b));
            canvas.drawCircle(ex, ey, 12f * density, paint);
            paint.setColor(over ? COLOR_RED_BRIGHT : COLOR_CYAN_BRIGHT);
            canvas.drawCircle(ex, ey, 5f * density, paint);
        } else {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x7700E5FF);
            canvas.drawCircle(cx, cy - radius, 4.5f * density, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }
}
