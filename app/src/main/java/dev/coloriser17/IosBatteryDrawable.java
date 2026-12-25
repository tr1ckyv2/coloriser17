package dev.coloriser17;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import dev.coloriser17.R;

/**
 * iOS 27 battery icon ported from Coloriser 17 Preview.battery(): light track, dark or green fill
 * clipped to the charge level, white percentage digits in the Apple battery font and an optional
 * inline charging bolt. Used on phones whose ColorOS battery style is vertical, which the
 * original Coloriser 17 Battery hook does not cover.
 */
final class IosBatteryDrawable extends Drawable {
    static final java.util.Set<IosBatteryDrawable> ACTIVE =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final Drawable original;
    private final Resources icons;
    private Drawable body;
    private Drawable flash;
    private Typeface digits;
    private int digitWeight = -1;
    private boolean appleFont;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ChargeMark bolt = new ChargeMark();
    private final ChargeMark mark = new ChargeMark();
    private final RectF batteryRect = new RectF(0f, -7.4f, 29.4f, 7.4f);

    IosBatteryDrawable(Drawable original, Resources icons) {
        this.original = original;
        this.icons = icons;
        ACTIVE.add(this);
    }

    void settings(boolean inside, boolean appleFont, int weight) {
        // inside is read from IosPrefs at draw time through BatteryCompat; kept for font changes.
        this.appleFont = appleFont;
        if (digitWeight != weight || digits == null) {
            digitWeight = weight;
            digits = null;
        }
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        try {
            if (body == null) {
                body = ChargeMark.load(icons, R.drawable.stat_battery_horizontal_bg, null);
                flash = ChargeMark.load(icons, R.drawable.stat_charge_normal, null);
            }
            if (body == null) return;
            int level = BatteryCompat.level(original);
            boolean charging = BatteryCompat.charging(original);
            boolean inside = BatteryCompat.inside();
            boolean night = BatteryCompat.night(original);
            Typeface face = face();
            String number = Integer.toString(level);

            int save = canvas.save();
            float scale = Math.min(bounds.width() / 29.4f, bounds.height() / 16f);
            canvas.translate(bounds.exactCenterX(), bounds.exactCenterY());
            canvas.scale(scale, scale);

            body.setTint(night ? 0xff676a72 : 0xffabaeb4);
            mark.draw(canvas, body, 14.7f, 0f, 16f);
            int clip = canvas.save();
            canvas.clipRect(0f, -8f, 29.4f * level / 100f, 8f);
            body.setTint(charging ? 0xff12b644 : night ? 0xff405477 : 0xff353941);
            mark.draw(canvas, body, 14.7f, 0f, 16f);
            canvas.restoreToCount(clip);

            paint.setColor(Color.WHITE);
            paint.setTextSize(12.4f);
            paint.setTypeface(face != null ? face : Typeface.DEFAULT_BOLD);
            if (charging && flash != null) flash.setTint(Color.WHITE);
            boolean inline = charging && inside && flash != null
                    && bolt.inline(canvas, batteryRect, number, paint, flash);
            if (!inline) {
                canvas.drawText(number, 13.25f - paint.measureText(number) / 2f, 4.4f, paint);
                // The status-bar slot is too narrow for the outside Coloriser 17 charging bolt,
                // so skip it instead of clipping a fragment at the view edge.
            }
            canvas.restoreToCount(save);
        } catch (Throwable ignored) {
            // Keep whatever was drawn before.
        }
    }

    private Typeface face() {
        if (!appleFont || digitWeight <= 0) return null;
        if (digits == null) {
            try {
                android.graphics.fonts.Font base =
                        new android.graphics.fonts.Font.Builder(icons, R.font.battery_digits).build();
                android.graphics.fonts.Font instance =
                        new android.graphics.fonts.Font.Builder(base)
                                .setFontVariationSettings("'wght' " + digitWeight)
                                .setWeight(digitWeight).build();
                digits = new Typeface.CustomFallbackBuilder(
                        new android.graphics.fonts.FontFamily.Builder(instance).build())
                        .setStyle(instance.getStyle()).build();
            } catch (Throwable ignored) {
                try {
                    digits = icons.getFont(R.font.battery_digits);
                } catch (Throwable also) {
                    digits = Typeface.DEFAULT_BOLD;
                }
            }
        }
        return digits;
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
