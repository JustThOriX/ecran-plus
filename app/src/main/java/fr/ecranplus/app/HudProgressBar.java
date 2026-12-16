package fr.ecranplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Barre de progression HUD : piste fine, remplissage lumineux, graduations, pulse rouge en alerte. */
public class HudProgressBar extends View {
    private static final int COLOR_CYAN = 0xFF00E5FF;
    private static final int COLOR_CYAN_BRIGHT = 0xFFB8F7FF;
    private static final int COLOR_RED = 0xFFFF4D6D;
    private static final int COLOR_RED_BRIGHT = 0xFFFFC2CE;
    private static final int COLOR_TRACK = 0xFF12242E;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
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

    public HudProgressBar(Context context) {
        super(context);
        init(context);
    }

    public HudProgressBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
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
        float cy = h / 2f;
        float trackH = 8f * density;
        float radius = trackH / 2f;
        long now = System.currentTimeMillis();
        float pulse = over ? 0.72f + 0.28f * (float) Math.sin((now - pulseStart) / 210.0) : 1f;

        // Graduations sous la piste
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setColor(0x3300E5FF);
        paint.setStrokeWidth(1f * density);
        for (int i = 0; i <= 10; i++) {
            float x = i / 10f * (w - 2f * density) + density;
            canvas.drawLine(x, cy + radius + 4f * density, x, cy + radius + 7f * density, paint);
        }

        // Piste
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_TRACK);
        rect.set(0f, cy - radius, w, cy + radius);
        canvas.drawRoundRect(rect, radius, radius, paint);

        float fill = over ? 1f : ratio;
        if (fill > 0f) {
            int base = over ? COLOR_RED : COLOR_CYAN;
            int r = Color.red(base);
            int g = Color.green(base);
            int b = Color.blue(base);
            float right = Math.max(trackH, fill * w);
            float ext = 5f * density;

            paint.setColor(Color.argb((int) (0x22 * pulse), r, g, b));
            rect.set(0f, cy - radius - ext, right, cy + radius + ext);
            canvas.drawRoundRect(rect, radius + ext, radius + ext, paint);

            paint.setColor(Color.argb((int) (0x55 * pulse), r, g, b));
            rect.set(0f, cy - radius - ext * 0.5f, right, cy + radius + ext * 0.5f);
            canvas.drawRoundRect(rect, radius + ext * 0.5f, radius + ext * 0.5f, paint);

            int mainAlpha = over ? (int) (255f * (0.68f + 0.32f * pulse)) : 255;
            paint.setColor(Color.argb(mainAlpha, r, g, b));
            rect.set(0f, cy - radius + 1f * density, right, cy + radius - 1f * density);
            canvas.drawRoundRect(rect, radius, radius, paint);

            // Pointe lumineuse
            float tipX = Math.max(radius, right - radius);
            paint.setColor(Color.argb((int) (0x55 * pulse), r, g, b));
            canvas.drawCircle(tipX, cy, 9f * pulse * density, paint);
            paint.setColor(over ? COLOR_RED_BRIGHT : COLOR_CYAN_BRIGHT);
            canvas.drawCircle(tipX, cy, 3.6f * density, paint);
        }
    }
}
