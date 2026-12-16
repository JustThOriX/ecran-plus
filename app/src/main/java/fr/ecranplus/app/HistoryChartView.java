package fr.ecranplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Petit histogramme HUD des 7 derniers jours : cyan sous l'objectif, rouge au-dessus. */
public class HistoryChartView extends View {
    public static final class Bar {
        public String label = "";
        public long valueMs;
        public int goalMin = 180;
        public boolean hasData;
        public boolean success;
        public boolean isToday;
    }

    private static final int COLOR_CYAN = 0xFF00E5FF;
    private static final int COLOR_CYAN_BRIGHT = 0xFFB8F7FF;
    private static final int COLOR_RED = 0xFFFF4D6D;
    private static final int COLOR_RED_BRIGHT = 0xFFFFC2CE;
    private static final int COLOR_MUTED = 0xFF7E97A3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final List<Bar> bars = new ArrayList<>();
    private int goalMin = Ledger.DEFAULT_GOAL_MIN;
    private float density = 1f;

    public HistoryChartView(Context context) {
        super(context);
        init(context);
    }

    public HistoryChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
    }

    public void setData(List<Bar> data, int goalMin) {
        bars.clear();
        if (data != null) {
            bars.addAll(data);
        }
        this.goalMin = Math.max(1, goalMin);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0 || bars.isEmpty()) {
            return;
        }
        float left = 2f * density;
        float right = w - 2f * density;
        float top = 18f * density;
        float bottom = h - 20f * density;
        float barsH = bottom - top;
        if (barsH <= 0f) {
            return;
        }

        float maxMin = goalMin;
        for (Bar b : bars) {
            if (b.hasData) {
                maxMin = Math.max(maxMin, b.valueMs / 60000f);
            }
        }
        maxMin = Math.max(30f, maxMin * 1.12f);

        // Ligne de base
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        paint.setColor(0x3300E5FF);
        canvas.drawLine(left, bottom, right, bottom, paint);

        // Ligne pointillée de l'objectif
        float goalY = bottom - (goalMin / maxMin) * barsH;
        paint.setColor(0x8C00E5FF);
        paint.setPathEffect(new DashPathEffect(new float[]{5f * density, 4f * density}, 0f));
        canvas.drawLine(left, goalY, right, goalY, paint);
        paint.setPathEffect(null);

        float colW = (right - left) / Math.max(7, bars.size());
        for (int i = 0; i < bars.size(); i++) {
            Bar b = bars.get(i);
            float cx = left + colW * (i + 0.5f);
            float barW = Math.min(18f * density, colW * 0.46f);
            float leftB = cx - barW / 2f;
            float rightB = cx + barW / 2f;

            // Colonne de fond
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x1200E5FF);
            rect.set(leftB, top, rightB, bottom);
            canvas.drawRoundRect(rect, 4f * density, 4f * density, paint);

            String valueText = "—";
            int valueColor = 0x887E97A3;
            float valueY = bottom - 5f * density;

            if (b.hasData) {
                float valueMin = b.valueMs / 60000f;
                float barH = Math.max(3f * density, Math.min(barsH, valueMin / maxMin * barsH));
                int base = b.success ? COLOR_CYAN : COLOR_RED;
                int r = Color.red(base);
                int g = Color.green(base);
                int bl = Color.blue(base);

                // Halo
                paint.setColor(Color.argb(0x30, r, g, bl));
                rect.set(leftB - 1.5f * density, bottom - barH - 1.5f * density, rightB + 1.5f * density, bottom);
                canvas.drawRoundRect(rect, 5f * density, 5f * density, paint);
                paint.setColor(Color.argb(0x66, r, g, bl));
                rect.set(leftB - 0.5f * density, bottom - barH - 0.5f * density, rightB + 0.5f * density, bottom);
                canvas.drawRoundRect(rect, 4f * density, 4f * density, paint);

                // Barre
                paint.setColor(base);
                rect.set(leftB, bottom - barH, rightB, bottom);
                canvas.drawRoundRect(rect, 3.5f * density, 3.5f * density, paint);

                // Pointe lumineuse
                paint.setColor(b.success ? COLOR_CYAN_BRIGHT : COLOR_RED_BRIGHT);
                canvas.drawCircle(cx, bottom - barH, 2.4f * density, paint);

                // Cadre de la journée en cours
                if (b.isToday) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.2f * density);
                    paint.setColor(0xCCB8F7FF);
                    rect.set(leftB - 3f * density, Math.max(1f * density, bottom - barH - 3f * density),
                            rightB + 3f * density, bottom + 2f * density);
                    canvas.drawRoundRect(rect, 5f * density, 5f * density, paint);
                    paint.setStyle(Paint.Style.FILL);
                }

                valueText = Fmt.chartDuration(b.valueMs);
                valueColor = b.success ? COLOR_CYAN : COLOR_RED;
                valueY = Math.max(10f * density, bottom - barH - 9f * density);
            }

            // Valeur au-dessus de la barre
            textPaint.setTypeface(Typeface.create("monospace", b.isToday ? Typeface.BOLD : Typeface.NORMAL));
            textPaint.setTextSize(8.5f * density);
            textPaint.setColor(valueColor);
            canvas.drawText(valueText, cx, valueY, textPaint);

            // Lettre du jour
            textPaint.setTextSize(10f * density);
            textPaint.setColor(b.isToday ? COLOR_CYAN : 0xAA7E97A3);
            canvas.drawText(b.label, cx, h - 4f * density, textPaint);
        }
        textPaint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
    }
}
