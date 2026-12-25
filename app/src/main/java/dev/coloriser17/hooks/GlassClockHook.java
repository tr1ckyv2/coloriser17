package dev.coloriser17.hooks;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import io.github.tr1ckyv2.coloriser17.GlassClockDraw;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;
import io.github.libxposed.api.XposedInterface;

/**
 * Draws ColorOS's own shade clock (SimpleQsClock) as the large iOS 27 Liquid Glass clock.
 * The native view keeps its text, layout and open/close animation (scale/translation),
 * so the clock stays in sync with the notification center; only its drawing is replaced.
 */
final class GlassClockHook {
    private static final String SIMPLE_CLOCK = "com.oplus.systemui.qs.widget.SimpleQsClock";
    private static final float DENSITY =
            android.content.res.Resources.getSystem().getDisplayMetrics().density;
    /** Scale ColorOS applies to the clock in the fully open shade (measured on device). */
    private static final float NATIVE_SCALE = 2.8f;
    /**
     * Local coordinates that ColorOS's scaled clock view maps to the screen centre
     * (view scale 2.8 around pivot 0,36 in the open shade).
     */
    private static final float CENTER_X = 168f;
    private static final float CENTER_DY = 17f;
    /** Local font size (px) that yields ~200 px tall digits on screen. */
    private static final float FONT_PX = 100f;
    private static final float MAX_WIDTH_PX = 270f;


    /** Clock views -> true when they are the notification-center clock (already unclipped). */
    private static final Map<View, Boolean> SHADE_CLOCKS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static boolean sHooked;
    private static Class<?> sClockClass;

    private GlassClockHook() {}

    static void install(ClassLoader loader) {
        if (sHooked) return;
        Class<?> clock = Xp.findClassIfExists(SIMPLE_CLOCK, loader);
        if (clock == null) {
            Xp.log("Glass clock: class not found");
            return;
        }
        sClockClass = clock;
        // The native clock does not override onDraw; hook the closest class that declares it.
        Class<?> declaring = TextView.class;
        for (Class<?> c = clock; c != null && c != TextView.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod("onDraw", Canvas.class);
                declaring = c;
                break;
            } catch (NoSuchMethodException ignored) {
                // Keep walking up to the class that draws the clock.
            }
        }
        sHooked = Xp.hookDeclaredMethod(declaring, "onDraw", new Class<?>[]{Canvas.class},
                GlassClockHook::intercept);
        Xp.log("Glass clock hook: hooked=" + sHooked + " target=" + declaring.getName());
    }

    /**
     * Runs on every TextView.onDraw in SystemUI, so the non-clock path only compares the
     * class and continues without building a HookParam or copying arguments.
     */
    private static Object intercept(XposedInterface.Chain chain) throws Throwable {
        Object self = chain.getThisObject();
        if (self == null || self.getClass() != sClockClass
                || !Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
            return chain.proceed();
        }
        try {
            TextView tv = (TextView) self;
            if (inShadeHeader(tv)) {
                Object arg = chain.getArg(0);
                if (arg instanceof Canvas canvas && drawClock(canvas, tv)) return null;
            }
        } catch (Throwable t) {
            Xp.log("Glass clock draw failed", t);
        }
        return chain.proceed();
    }

    /** Returns true when the glass clock was drawn and the native text must be skipped. */
    private static boolean drawClock(Canvas canvas, TextView view) {
        CharSequence cs = view.getText();
        if (cs == null) return false;
        String text = cs.toString().trim();
        if (text.isEmpty()) return false;
        int h = view.getHeight();
        if (h <= 0 || view.getWidth() <= 0) return false;
        float px = FONT_PX;
        float width = GlassClockDraw.measureWidth(text, px);
        if (width > MAX_WIDTH_PX) px = FONT_PX * MAX_WIDTH_PX / width;
        GlassClockDraw.draw(canvas, text, CENTER_X, h / 2f + CENTER_DY, px, 1f,
                UiContext.night(), DENSITY, 1f / NATIVE_SCALE);
        return true;
    }

    /** True for the notification-center clock only; the control center clock stays native. */
    private static boolean inShadeHeader(View view) {
        Boolean cached = SHADE_CLOCKS.get(view);
        if (cached != null) return cached;
        boolean shade = StatusBarVisibilityHook.insideShadeHeader(view);
        if (shade) {
            // Lets the scaled clock draw below its small native view bounds.
            ViewParent parent = view.getParent();
            for (int depth = 0; depth < 3 && parent instanceof ViewGroup g;
                 depth++, parent = parent.getParent()) {
                if (g.getClipChildren()) g.setClipChildren(false);
            }
        }
        SHADE_CLOCKS.put(view, shade);
        return shade;
    }
}
