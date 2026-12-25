package dev.coloriser17.hooks;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Replaces the native Wi-Fi, cellular and status drawables through {@link StatusStyleHook}.
 * This class only adds the cellular bars in rows that show Wi-Fi without a ColorOS mobile view,
 * which happens when a SIM is present but ColorOS builds no separate mobile icon.
 */
public final class StatusBarIconsHook {
    private static final String END_SIDE =
            "com.oplus.systemui.statusbar.widget.EndSideContentLayout";
    private static final String KEYGUARD_END_SIDE =
            "com.oplus.systemui.statusbar.widget.KeyguardEndSideContentLayout";
    private static final String QUICK_QS_ICONS = "quick_qs_status_icons";

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Map<View, SignalOverlay> OVERLAYS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final RectF RECT = new RectF();
    private static final float[] SIGNAL_HEIGHTS = {0.38f, 0.60f, 0.80f, 1.00f};

    private StatusBarIconsHook() {}

    public static void install(ClassLoader loader) {
        HookCallback endSide = new HookCallback() {
            @Override
            protected void after(HookParam p) {
                drawFallbackSignal(p, true);
            }
        };
        boolean end = Xp.findAndHookMethod(END_SIDE, loader, "dispatchDraw", Canvas.class, endSide);
        boolean keyguardEnd = Xp.findAndHookMethod(KEYGUARD_END_SIDE, loader, "dispatchDraw",
                Canvas.class, endSide);
        Prefs.addFeatureListener(SettingsKeys.STATUSBAR_ICONS, StatusBarIconsHook::invalidateOverlays);
        Xp.log("Status bar fallback signal hooks: end=" + (end || keyguardEnd));
    }

    /** Adds the cellular-bars overlay to the shade/control-center status row. */
    public static void onAttach(View view) {
        try {
            if (!QUICK_QS_ICONS.equals(idName(view))) return;
            if (OVERLAYS.containsKey(view)) return;
            SignalOverlay overlay = new SignalOverlay(view);
            view.getOverlay().add(overlay);
            OVERLAYS.put(view, overlay);
            // The row is inflated early; sweep once after layout to hide ring-mode icons.
            view.post(() -> StatusBarVisibilityHook.sweepSystemIcons(view));
            view.postDelayed(() -> StatusBarVisibilityHook.sweepSystemIcons(view), 400L);
        } catch (Throwable t) {
            Xp.log("Signal overlay attach failed", t);
        }
    }

    private static void invalidateOverlays() {
        for (SignalOverlay overlay : OVERLAYS.values()) overlay.invalidateSelf();
    }

    private static String idName(View view) {
        try {
            if (view.getId() != View.NO_ID) {
                return view.getResources().getResourceEntryName(view.getId());
            }
        } catch (Throwable ignored) {
            // Unknown resource.
        }
        return "";
    }

    /** Draws the cellular bars left of the Wi-Fi icon in the shade/control-center header. */
    private static final class SignalOverlay extends Drawable {
        private final WeakReference<View> host;

        SignalOverlay(View host) {
            this.host = new WeakReference<>(host);
        }

        @Override
        public void draw(Canvas canvas) {
            try {
                View container = host.get();
                if (container == null || !Prefs.on(SettingsKeys.STATUSBAR_ICONS)) return;
                int level = readSignalLevel();
                if (level < 0) return;
                if (container.getWidth() <= 0 || hasVisibleMobile(container)) return;
                View anchor = findVisibleBySimpleName(container, "OplusModernStatusBarWifiView");
                if (anchor == null) anchor = findVisibleBySimpleName(container, "ModernStatusBarWifiView");
                if (anchor == null) anchor = findVisibleBySimpleName(container, "StatBatteryMeterView");
                if (anchor == null) return;
                int[] anchorPos = new int[2];
                int[] hostPos = new int[2];
                anchor.getLocationOnScreen(anchorPos);
                container.getLocationOnScreen(hostPos);
                float anchorLeft = anchorPos[0] - hostPos[0];
                float centerY = anchorPos[1] - hostPos[1] + anchor.getHeight() / 2f;
                float d = container.getResources().getDisplayMetrics().density;
                float right = anchorLeft - 7f * d;
                if (right < 18f * d) return;
                drawSignal(canvas, right - 8.25f * d, centerY,
                        resolveTint(container, false), level, d);
            } catch (Throwable t) {
                Xp.log("Shade signal draw failed", t);
            }
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Draws the iOS cellular bars in containers that show Wi-Fi without a ColorOS mobile view.
     * The main status bar always gets the bars; the expanded header only when Wi-Fi is present.
     */
    private static void drawFallbackSignal(HookCallback.HookParam p,
                                           boolean allowBatteryAnchor) {
        if (!Prefs.on(SettingsKeys.STATUSBAR_ICONS)) return;
        try {
            if (!(p.thisObject instanceof View container)) return;
            Canvas canvas = (Canvas) p.args[0];
            if (canvas == null || container.getWidth() <= 0) return;
            int level = readSignalLevel();
            if (level < 0) return;
            if (hasVisibleMobile(container)) return;
            View anchor = findVisibleBySimpleName(container, "OplusModernStatusBarWifiView");
            if (anchor == null) anchor = findVisibleBySimpleName(container, "ModernStatusBarWifiView");
            if (anchor == null && allowBatteryAnchor) {
                anchor = findVisibleBySimpleName(container, "StatBatteryMeterView");
            }
            if (anchor == null) return;
            int[] anchorPos = new int[2];
            int[] containerPos = new int[2];
            anchor.getLocationOnScreen(anchorPos);
            container.getLocationOnScreen(containerPos);
            float anchorLeft = anchorPos[0] - containerPos[0];
            float anchorCenterY = anchorPos[1] - containerPos[1] + anchor.getHeight() / 2f;
            float d = container.getResources().getDisplayMetrics().density;
            float right = anchorLeft - 7f * d;
            if (right < 18f * d) return;
            drawSignal(canvas, right - 8.25f * d, anchorCenterY,
                    resolveTint(container, allowBatteryAnchor), level, d);
        } catch (Throwable t) {
            Xp.log("Status bar signal draw failed", t);
        }
    }

    /** Four rounded bars, bottom aligned. Unknown or absent signal uses the full iOS four bars. */
    private static void drawSignal(Canvas canvas, float cx, float cy, int color, int level,
                                   float density) {
        if (level < 0) return;
        float d = Math.max(0.5f, density);
        float width = 16.5f * d;
        float height = 10.5f * d;
        float gap = 1.55f * d;
        float barWidth = (width - gap * 3f) / 4f;
        float left = cx - width / 2f;
        float bottom = cy + height / 2f;
        PAINT.setStyle(Paint.Style.FILL);
        int alpha = Color.alpha(color);
        for (int i = 0; i < 4; i++) {
            float barHeight = height * SIGNAL_HEIGHTS[i];
            float barLeft = left + i * (barWidth + gap);
            RECT.set(barLeft, bottom - barHeight, barLeft + barWidth, bottom);
            if (i < level) {
                PAINT.setColor(color);
            } else {
                PAINT.setColor(Color.argb(Math.round(alpha * 0.34f), Color.red(color),
                        Color.green(color), Color.blue(color)));
            }
            float radius = barWidth / 2f;
            canvas.drawRoundRect(RECT, radius, radius, PAINT);
        }
    }

    /** Reads the status-bar tint from the clock text, so dark and light wallpapers both work. */
    private static int resolveTint(View view, boolean allowAnyText) {
        try {
            View root = view;
            for (ViewParent p = view.getParent(); p instanceof View parent; p = parent.getParent()) {
                root = parent;
            }
            Integer color = findClockColor(root, 0);
            if (color != null && Color.alpha(color) != 0) return color;
        } catch (Throwable ignored) {
            // Fall back to the theme colour below.
        }
        return UiContext.night() ? Color.WHITE : Color.BLACK;
    }

    private static Integer findClockColor(View view, int depth) {
        if (depth > 14) return null;
        String name = view.getClass().getName();
        if (name.endsWith("StatClock") || name.endsWith("OplusKeyguardStatusBarClock")) {
            Integer color = ((view instanceof android.widget.TextView text
                    && text.getText() != null && text.getText().length() > 0))
                    ? text.getCurrentTextColor() : null;
            if (color != null) return color;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Integer color = findClockColor(group.getChildAt(i), depth + 1);
                if (color != null) return color;
            }
        }
        return null;
    }

    /**
     * Real SIM signal level 0..4, or -1 when no usable SIM is present.
     * Without a SIM the status bar shows no cellular bars, as iOS does.
     */
    private static int readSignalLevel() {
        try {
            Context app = UiContext.app();
            if (app == null) return -1;
            TelephonyManager tm = (TelephonyManager) app.getSystemService(
                    Context.TELEPHONY_SERVICE);
            if (tm == null) return -1;
            if (!hasReadySim(tm)) return -1;
            SignalStrength strength = tm.getSignalStrength();
            if (strength == null) return 0;
            int level = strength.getLevel();
            return level >= 0 && level <= 4 ? level : 0;
        } catch (Throwable ignored) {
            // No telephony permission or no SIM; draw no cellular bars.
            return -1;
        }
    }

    private static boolean hasReadySim(TelephonyManager tm) {
        int count = 1;
        try {
            count = Math.max(1, tm.getActiveModemCount());
        } catch (Throwable ignored) {
            // Older telephony API; check the default slot.
        }
        for (int i = 0; i < count; i++) {
            int state;
            try {
                state = tm.getSimState(i);
            } catch (Throwable ignored) {
                continue;
            }
            if (state != TelephonyManager.SIM_STATE_ABSENT
                    && state != TelephonyManager.SIM_STATE_NOT_READY
                    && state != TelephonyManager.SIM_STATE_UNKNOWN) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasVisibleMobile(View root) {
        return findVisibleBySimpleName(root, "ModernStatusBarMobileView") != null;
    }

    private static View findVisibleBySimpleName(View view, String suffix) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view.getClass().getSimpleName().endsWith(suffix) && view.getWidth() > 0) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findVisibleBySimpleName(group.getChildAt(i), suffix);
                if (found != null) return found;
            }
        }
        return null;
    }
}
