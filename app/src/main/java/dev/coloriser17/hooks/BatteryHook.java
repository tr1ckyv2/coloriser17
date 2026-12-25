package dev.coloriser17.hooks;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.LocaleList;
import android.os.PowerManager;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import dev.coloriser17.BatteryGeometry;
import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Replaces the ColorOS 17 battery glyph with an iOS-style rounded battery.
 * Hook targets: BatteryBarDrawableBase (horizontal and vertical styles) and
 * CircleBatteryContentDrawable.
 */
public final class BatteryHook {
    private static final String BAR_CLASS =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.drawable.BatteryBarDrawableBase";
    private static final String CIRCLE_CLASS =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.drawable.CircleBatteryContentDrawable";
    private static final String STYLE_CLASS =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.model.BatteryIconStyle";
    private static final String HORIZONTAL_CLASS =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.drawable.HorizontalBatteryContentDrawable";
    private static final String VERTICAL_CLASS =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.drawable.VerticalBatteryContentDrawable";

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path BOLT = new Path();
    private static final Typeface PERCENT_FONT = Typeface.create("sans-serif", Typeface.BOLD);
    private static final RectF RECT = new RectF();
    private static final Set<String> LOGGED = Collections.synchronizedSet(new HashSet<>());
    private static final Set<Integer> FORCED_STYLES = Collections.synchronizedSet(new HashSet<>());

    private BatteryHook() {}

    public static void install(ClassLoader loader) {
        HookCallback draw = new HookCallback() {
            @Override
            protected void before(HookParam p) {
                if (!Prefs.on(SettingsKeys.STATUSBAR_BATTERY)) return;
                try {
                    if (!(p.thisObject instanceof Drawable drawable)) return;
                    if (!isBatteryDrawable(drawable)) return;
                    Canvas canvas = (Canvas) p.args[0];
                    if (canvas == null) return;
                    int level = readLevel(drawable);
                    if (level < 0) return;
                    if (LOGGED.add(drawable.getClass().getName())) {
                        Xp.log("Battery drawable " + drawable.getClass().getSimpleName()
                                + " bounds=" + drawable.getBounds().toShortString()
                                + " level=" + level);
                    }
                    drawIosBattery(canvas, drawable, level);
                    p.setResult(null);
                } catch (Throwable t) {
                    Xp.log("Battery draw failed", t);
                }
            }
        };
        // Each concrete battery drawable overrides draw(Canvas) and does not call the base
        // method, so hook every concrete class as well as the base fallback.
        boolean bar = Xp.findAndHookDeclaredMethod(BAR_CLASS, loader, "draw", Canvas.class, draw);
        boolean horizontal = Xp.findAndHookDeclaredMethod(HORIZONTAL_CLASS, loader, "draw", Canvas.class, draw);
        // VerticalBatteryContentDrawable inherits BatteryBarDrawableBase.draw.
        boolean vertical = true;
        boolean circle = Xp.findAndHookDeclaredMethod(CIRCLE_CLASS, loader, "draw", Canvas.class, draw);
        boolean style = false;
        Class<?> styleClass = Xp.findClassIfExists(STYLE_CLASS, loader);
        if (styleClass != null) {
            style = Xp.findAndHookConstructor(styleClass,
                    int.class, boolean.class, LocaleList.class, int.class, float.class,
                    int.class, boolean.class, int.class, boolean.class, boolean.class, int.class,
                    new HookCallback() {
                        @Override
                        protected void before(HookParam p) {
                            if (!Prefs.on(SettingsKeys.STATUSBAR_BATTERY)) return;
                            if (p.args[0] instanceof Integer current
                                    && (current == 3 || current == 4)) {
                                p.args[0] = 1;
                                if (FORCED_STYLES.add(current)) {
                                    Xp.log("Battery style " + current + " -> horizontal");
                                }
                            }
                        }
                    });
        }
        // The vertical ColorOS 17 slot is only 12dp wide. The iOS glyph is wide, so give
        // the battery ImageView room for it; the end-side bar grows to the left.
        boolean image = Xp.findAndHookMethod(ImageView.class, "setImageDrawable",
                Drawable.class, new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (!Prefs.on(SettingsKeys.STATUSBAR_BATTERY)) return;
                        if (!(p.thisObject instanceof ImageView iv)) return;
                        if (!(p.args[0] instanceof Drawable drawable)
                                || !isBatteryDrawable(drawable)) return;
                        enlargeIconView(iv);
                    }
                });
        Xp.log("Battery hooks: bar=" + bar + " horizontal=" + horizontal + " vertical="
                + vertical + " circle=" + circle + " style=" + style + " image=" + image);
    }

    private static void enlargeIconView(ImageView iv) {
        ViewGroup.LayoutParams lp = iv.getLayoutParams();
        if (lp == null) return;
        float density = iv.getResources().getDisplayMetrics().density;
        int width = Math.round(25f * density);
        int height = Math.round(13f * density);
        iv.setScaleType(ImageView.ScaleType.FIT_XY);
        if (lp.width == width && lp.height == height) return;
        lp.width = width;
        lp.height = height;
        iv.setLayoutParams(lp);
        iv.requestLayout();
    }

    private static boolean isBatteryDrawable(Drawable drawable) {
        String name = drawable.getClass().getName();
        return HORIZONTAL_CLASS.equals(name) || VERTICAL_CLASS.equals(name)
                || CIRCLE_CLASS.equals(name);
    }

    private static void drawIosBattery(Canvas canvas, Drawable drawable, int level) {
        Rect bounds = drawable.getBounds();
        float w = bounds.width();
        float h = bounds.height();
        if (w <= 0 || h <= 0) return;

        // Keep the wide iOS shape: fit the target aspect and center it in the slot.
        float areaLeft = 0f;
        float areaTop = 0f;
        float aspect = 2.05f;
        float targetH = Math.min(h, w / aspect);
        float targetW = targetH * aspect;
        areaLeft = (w - targetW) / 2f;
        areaTop = (h - targetH) / 2f;
        w = targetW;
        h = targetH;

        boolean charging = isCharging(drawable);
        int tint = readOutlineColor(drawable);
        BatteryGeometry g = new BatteryGeometry(w, h, UiContext.density());

        int saved = canvas.save();
        try {
            canvas.translate(bounds.left + areaLeft, bounds.top + areaTop);

            int rgb = tint & 0x00FFFFFF;
            int outlineColor = rgb | 0xFF000000;

            // Outline: rounded body plus the small terminal nub.
            PAINT.setStyle(Paint.Style.STROKE);
            PAINT.setStrokeWidth(g.stroke);
            PAINT.setColor(outlineColor);
            PAINT.setStrokeCap(Paint.Cap.ROUND);
            RECT.set(g.bodyLeft, g.bodyTop, g.bodyRight, g.bodyBottom);
            canvas.drawRoundRect(RECT, g.bodyCorner, g.bodyCorner, PAINT);
            RECT.set(g.nubLeft, g.nubTop, g.nubRight, g.nubBottom);
            canvas.drawRoundRect(RECT, g.nubCorner, g.nubCorner, PAINT);

            // Fill: iOS colours - green charging, yellow in Low Power Mode, red at <=20%,
            // otherwise the native status-bar tint.
            int solidTint = rgb | 0xFF000000;
            int fillColor;
            if (charging) fillColor = 0xFF34C759;
            else if (isPowerSave()) fillColor = 0xFFFFD60A;
            else if (level <= 20) fillColor = 0xFFFF3B30;
            else fillColor = solidTint;
            float fillRight = g.fillRight(level);
            if (fillRight > g.innerLeft) {
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(fillColor);
                RECT.set(g.innerLeft, g.innerTop, fillRight, g.innerBottom);
                canvas.drawRoundRect(RECT, g.innerCorner, g.innerCorner, PAINT);
            }

            if (showsPercentInside(drawable)) {
                // Digits and charging bolt get separate areas inside the body.
                drawPercent(canvas, g, level, fillColor, rgb, charging);
            } else if (charging) {
                float boltCenterX = (g.innerLeft + g.innerRight) / 2f;
                int boltColor = fillRight >= boltCenterX ? Color.WHITE : (rgb | 0xFF000000);
                drawBolt(canvas, boltCenterX, (g.innerBottom - g.innerTop) * 0.82f, boltColor, g);
            }
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    private static void drawBolt(Canvas canvas, float cx, float height, int color,
                                 BatteryGeometry g) {
        float width = height * 0.44f;
        float top = (g.innerTop + g.innerBottom) / 2f - height / 2f;

        BOLT.reset();
        BOLT.moveTo(cx + width * 0.10f, top);
        BOLT.lineTo(cx - width * 0.50f, top + height * 0.56f);
        BOLT.lineTo(cx - width * 0.06f, top + height * 0.56f);
        BOLT.lineTo(cx - width * 0.18f, top + height);
        BOLT.lineTo(cx + width * 0.50f, top + height * 0.42f);
        BOLT.lineTo(cx + width * 0.06f, top + height * 0.42f);
        BOLT.close();

        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setColor(color);
        canvas.drawPath(BOLT, PAINT);
    }

    private static boolean showsPercentInside(Drawable drawable) {
        try {
            return Xp.findField(drawable.getClass(), "isShowPercentIn").getBoolean(drawable);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Keeps the native "percentage inside the battery" option working with the custom glyph. */
    private static void drawPercent(Canvas canvas, BatteryGeometry g, int level, int fillColor,
                                    int tintRgb, boolean charging) {
        String text = String.valueOf(level);
        float innerHeight = g.innerBottom - g.innerTop;
        float innerWidth = g.innerRight - g.innerLeft;
        if (innerHeight <= 1f || innerWidth <= 1f) return;

        float fillRight = g.fillRight(level);
        float textCenterX = (g.innerLeft + g.innerRight) / 2f;
        float maxTextWidth = innerWidth * 0.86f;
        if (charging) {
            // Split the body: digits on the left, charging bolt on the right; they never overlap.
            float split = g.innerLeft + innerWidth * 0.64f;
            textCenterX = (g.innerLeft + split) / 2f;
            maxTextWidth = (split - g.innerLeft) * 0.86f;
            float boltCenterX = split + (g.innerRight - split) / 2f;
            int boltColor = fillRight >= boltCenterX ? Color.WHITE : (tintRgb | 0xFF000000);
            drawBolt(canvas, boltCenterX, innerHeight * 0.74f, boltColor, g);
        }

        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setTypeface(PERCENT_FONT);
        PAINT.setTextAlign(Paint.Align.CENTER);
        float size = innerHeight * 0.86f;
        PAINT.setTextSize(size);
        float measured = PAINT.measureText(text);
        if (measured > maxTextWidth && measured > 0f) {
            PAINT.setTextSize(size * maxTextWidth / measured);
        }
        Paint.FontMetrics metrics = PAINT.getFontMetrics();
        float baseline = (g.innerTop + g.innerBottom) / 2f - (metrics.ascent + metrics.descent) / 2f;

        // First draw in the status-bar tint; then redraw only the part that sits on the fill
        // in a contrasting colour, so digits stay readable at every level and fill colour.
        PAINT.setColor(tintRgb | 0xE6000000);
        canvas.drawText(text, textCenterX, baseline, PAINT);
        if (fillRight > g.innerLeft) {
            int saved = canvas.save();
            canvas.clipRect(g.innerLeft, g.innerTop, fillRight, g.innerBottom);
            PAINT.setColor(luminance(fillColor) > 0.6 ? 0xE6000000 : 0xE6FFFFFF);
            canvas.drawText(text, textCenterX, baseline, PAINT);
            canvas.restoreToCount(saved);
        }
    }

    private static double luminance(int color) {
        return (0.299 * ((color >> 16) & 0xFF)
                + 0.587 * ((color >> 8) & 0xFF)
                + 0.114 * (color & 0xFF)) / 255.0;
    }

    private static int readLevel(Drawable drawable) {
        try {
            if (Xp.callMethod(drawable, "getBatteryLevel") instanceof Integer level) {
                return level < 0 ? -1 : Math.min(100, level);
            }
        } catch (Throwable ignored) {
            // Not this battery build; keep the native glyph.
        }
        return -1;
    }

    private static boolean isPowerSave() {
        try {
            Context app = UiContext.app();
            if (app == null) return false;
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isCharging(Drawable drawable) {
        try {
            if (Xp.callMethod(drawable, "getChargeIconId") instanceof Integer id && id > 0) {
                return true;
            }
        } catch (Throwable ignored) {
            // Older battery drawable without the base getter; check the plug state below.
        }
        return isPluggedIn();
    }

    /**
     * True while a charger is connected and the battery reports charging or full.
     * ColorOS clears the charging drawable at 100% even though the cable is still plugged in.
     */
    private static boolean isPluggedIn() {
        try {
            Context app = UiContext.app();
            if (app == null) return false;
            Intent battery = app.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) return false;
            int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            if (plugged == 0) return false;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            return status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int readOutlineColor(Drawable drawable) {
        try {
            if (Xp.callMethod(drawable, "getOutlineColor") instanceof Integer color
                    && Color.alpha(color) != 0) return color;
        } catch (Throwable ignored) {
            // Circle drawable and older builds use a different colour source.
        }
        try {
            int color = Xp.getIntField(drawable, "outlineColor");
            if (Color.alpha(color) != 0) return color;
        } catch (Throwable ignored) {
            // Not found on this build.
        }
        return UiContext.night() ? Color.WHITE : Color.BLACK;
    }
}
