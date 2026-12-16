package fr.ecranplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Calque d'animation : "+1" flottant, éclats et anneau quand des points sont gagnés. */
public class PointsFxView extends View {
    private static final long LIFE_MS = 1150L;

    private static final class Particle {
        float x;
        float y;
        float vx;
        float vy;
        long start;
        int color;
        String text;
        boolean isText;
    }

    private static final class Ring {
        float x;
        float y;
        long start;
        int color;
    }

    private final List<Particle> particles = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float density = 1f;

    public PointsFxView(Context context) {
        super(context);
        init(context);
    }

    public PointsFxView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("monospace", Typeface.BOLD));
    }

    /** Déclenche une petite gerbe lumineuse à l'écran (coordonnées dans le calque). */
    public void burst(float x, float y, String text, int color) {
        long now = SystemClock.uptimeMillis();
        Particle main = new Particle();
        main.x = x;
        main.y = y;
        main.vx = 0f;
        main.vy = -44f * density;
        main.start = now;
        main.color = color;
        main.text = text;
        main.isText = true;
        particles.add(main);

        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0 * i / 8.0 + (i % 2) * 0.3;
            Particle dot = new Particle();
            dot.x = x;
            dot.y = y;
            dot.vx = (float) Math.cos(angle) * 66f * density;
            dot.vy = (float) Math.sin(angle) * 66f * density - 18f * density;
            dot.start = now;
            dot.color = color;
            particles.add(dot);
        }

        Ring ring = new Ring();
        ring.x = x;
        ring.y = y;
        ring.start = now;
        ring.color = color;
        rings.add(ring);

        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        boolean active = false;

        Iterator<Ring> ringIt = rings.iterator();
        while (ringIt.hasNext()) {
            Ring ring = ringIt.next();
            float t = (now - ring.start) / (float) LIFE_MS;
            if (t >= 1f) {
                ringIt.remove();
                continue;
            }
            active = true;
            float radius = (10f + 44f * t) * density;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((2.6f * (1f - t) + 0.5f) * density);
            paint.setColor(Color.argb((int) (210f * (1f - t)),
                    Color.red(ring.color), Color.green(ring.color), Color.blue(ring.color)));
            canvas.drawCircle(ring.x, ring.y, radius, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            float t = (now - p.start) / (float) LIFE_MS;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            active = true;
            float ease = 1f - (1f - t) * (1f - t);
            float px = p.x + p.vx * ease;
            float py = p.y + p.vy * ease;
            float alpha = t < 0.55f ? 1f : Math.max(0f, 1f - (t - 0.55f) / 0.45f);
            int r = Color.red(p.color);
            int g = Color.green(p.color);
            int b = Color.blue(p.color);
            if (p.isText) {
                textPaint.setTextSize((17f + 4f * ease) * density);
                textPaint.setColor(Color.argb((int) (255f * alpha), r, g, b));
                textPaint.setShadowLayer(8f * density, 0f, 0f, Color.argb((int) (150f * alpha), r, g, b));
                canvas.drawText(p.text, px, py, textPaint);
                textPaint.clearShadowLayer();
            } else {
                paint.setColor(Color.argb((int) (255f * alpha), r, g, b));
                canvas.drawCircle(px, py, 2.6f * density * (1f - 0.5f * t), paint);
            }
        }

        if (active) {
            postInvalidateOnAnimation();
        }
    }
}
