package io.github.tr1ckyv2.coloriser17;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Shared Liquid Glass clock drawing used by the native shade clock and the root-overlay clock. */
public final class GlassClockDraw {
    private static final Typeface FONT = Typeface.create("sans-serif", 500);
    private static final float[] FILL_POS = {0f, 0.26f, 0.55f, 0.80f, 1f};
    /** Frosted iOS glass: mostly solid translucent fill, only slightly thinner in the middle. */
    private static final int[] FILL_NIGHT =
            {0xC4FFFFFF, 0xA6FFFFFF, 0x8EFFFFFF, 0x9CFFFFFF, 0xBCFFFFFF};
    private static final int[] FILL_DAY =
            {0xB3000000, 0x91000000, 0x78000000, 0x86000000, 0xA3000000};
    private static final float[] RIM_POS = {0f, 0.45f, 1f};
    private static final int[] RIM_NIGHT = {0x99FFFFFF, 0x59FFFFFF, 0x33FFFFFF};
    private static final int[] RIM_DAY = {0x73000000, 0x40000000, 0x26000000};

    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint RIM = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint HALO = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Rect BOUNDS = new Rect();

    static {
        FILL.setTypeface(FONT);
        FILL.setTextAlign(Paint.Align.CENTER);
        FILL.setLetterSpacing(-0.01f);
        RIM.setTypeface(FONT);
        RIM.setTextAlign(Paint.Align.CENTER);
        RIM.setLetterSpacing(-0.01f);
        RIM.setStyle(Paint.Style.STROKE);
        HALO.setTypeface(FONT);
        HALO.setTextAlign(Paint.Align.CENTER);
        HALO.setLetterSpacing(-0.01f);
    }

    private GlassClockDraw() {}

    public static float measureWidth(String text, float textPx) {
        FILL.setTextSize(textPx);
        return FILL.measureText(text);
    }

    /**
     * Draws the glass digits centred at (centerX, centerY).
     *
     * @param factor opacity multiplier in 0..1
     * @param density display density for stroke and shadow sizes
     * @param scale stroke/shadow scale, e.g. 1/screenScale for a scaled view
     */
    public static void draw(Canvas canvas, String text, float centerX, float centerY,
                            float textPx, float factor, boolean night, float density, float scale) {
        if (text.isEmpty() || factor <= 0.001f || textPx <= 0f) return;
        factor = Math.max(0f, Math.min(1f, factor));
        float unit = density * Math.max(0.1f, scale);
        FILL.setTextSize(textPx);
        RIM.setTextSize(textPx);
        HALO.setTextSize(textPx);
        BOUNDS.setEmpty();
        FILL.getTextBounds(text, 0, text.length(), BOUNDS);
        float baseline = centerY - (BOUNDS.top + BOUNDS.bottom) / 2f;
        float top = baseline + BOUNDS.top;
        float bottom = baseline + BOUNDS.bottom;
        int[] colors = tint(night ? FILL_NIGHT : FILL_DAY, 5, factor);
        FILL.setShader(new LinearGradient(0f, top, 0f, bottom, colors, FILL_POS, Shader.TileMode.CLAMP));
        FILL.setAlpha(255);
        colors = tint(night ? RIM_NIGHT : RIM_DAY, 3, factor);
        RIM.setShader(new LinearGradient(0f, top, 0f, bottom, colors, RIM_POS, Shader.TileMode.CLAMP));
        RIM.setAlpha(255);
        RIM.setStrokeWidth(Math.max(1f, 0.9f * unit));
        HALO.setShader(null);
        HALO.setColor(0x01000000);
        HALO.setAlpha(255);
        HALO.setShadowLayer(10f * unit, 0f, 4f * unit,
                tintColor(night ? 0x66000000 : 0x40000000, factor));
        canvas.drawText(text, centerX, baseline, HALO);
        canvas.drawText(text, centerX, baseline, FILL);
        canvas.drawText(text, centerX, baseline, RIM);
    }

    private static int tintColor(int color, float factor) {
        int alpha = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * factor)));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static int[] tint(int[] src, int count, float factor) {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = tintColor(src[i], factor);
        return out;
    }
}
