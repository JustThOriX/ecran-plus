package fr.ecranplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** Fond cyber : dégradé noir profond, halo cyan, grille fine et coins HUD. */
public class HudBackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float density = 1f;

    public HudBackgroundView(Context context) {
        super(context);
        init(context);
    }

    public HudBackgroundView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF07161F, 0xFF03090D, 0xFF030608},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setShader(new RadialGradient(w * 0.5f, h * 0.14f, Math.max(w, h) * 0.62f,
                new int[]{0x2E00E5FF, 0x0000E5FF}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // Grille fine
        float step = 34f * density;
        paint.setColor(0x0D00E5FF);
        paint.setStrokeWidth(Math.max(1f, density * 0.6f));
        for (float x = 0; x <= w; x += step) {
            canvas.drawLine(x, 0, x, h, paint);
        }
        for (float y = 0; y <= h; y += step) {
            canvas.drawLine(0, y, w, y, paint);
        }

        // Coins HUD
        float inset = 12f * density;
        float len = 26f * density;
        paint.setColor(0x9900E5FF);
        paint.setStrokeWidth(1.4f * density);
        paint.setStyle(Paint.Style.STROKE);
        // haut gauche
        canvas.drawLine(inset, inset, inset + len, inset, paint);
        canvas.drawLine(inset, inset, inset, inset + len, paint);
        // haut droite
        canvas.drawLine(w - inset, inset, w - inset - len, inset, paint);
        canvas.drawLine(w - inset, inset, w - inset, inset + len, paint);
        // bas gauche
        canvas.drawLine(inset, h - inset, inset + len, h - inset, paint);
        canvas.drawLine(inset, h - inset, inset, h - inset - len, paint);
        // bas droite
        canvas.drawLine(w - inset, h - inset, w - inset - len, h - inset, paint);
        canvas.drawLine(w - inset, h - inset, w - inset, h - inset - len, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
