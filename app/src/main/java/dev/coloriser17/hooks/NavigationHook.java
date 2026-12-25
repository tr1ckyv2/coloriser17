package dev.coloriser17.hooks;

import android.graphics.Canvas;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Stretches the ColorOS gesture pill into an iOS-style home indicator:
 * wider, centred and about 34% of the screen width. The native drawing and colour stay intact.
 * Hook target: com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle
 */
public final class NavigationHook {
    private static final class State {
        int nativeWidth;
        int nativeGravity;
        int appliedWidth;
        boolean applied;
    }

    private static final WeakHashMap<View, State> STATES = new WeakHashMap<>();

    private NavigationHook() {}

    public static void install(ClassLoader loader) {
        Class<?> handle = Xp.findClassIfExists(
                "com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle", loader);
        if (handle == null) {
            Xp.log("Navigation handle hook unavailable: class not found");
            return;
        }
        HookCallback after = new HookCallback() {
            @Override
            protected void after(HookParam p) {
                if (!p.hasThrowable() && p.thisObject instanceof View view) apply(view);
            }
        };
        HookCallback beforeDraw = new HookCallback() {
            @Override
            protected void before(HookParam p) {
                if (p.thisObject instanceof View view) apply(view);
            }
        };
        // Declared methods only: if a ROM build drops one, never fall through to android.view.View.
        boolean attach = Xp.findAndHookDeclaredMethod(handle, "onAttachedToWindow", after);
        boolean vertical = Xp.findAndHookDeclaredMethod(handle, "setVertical", boolean.class, after);
        boolean draw = Xp.findAndHookDeclaredMethod(handle, "onDraw", Canvas.class, beforeDraw);
        Xp.log("Navigation handle hooks: attach=" + attach + " setVertical=" + vertical + " onDraw=" + draw);
    }

    /** ON-DEVICE CHECK: live home-indicator restore on the next draw is not yet verified on a ColorOS 17 device. */
    private static void apply(View view) {
        try {
            ViewGroup.LayoutParams raw = view.getLayoutParams();
            if (!(raw instanceof LinearLayout.LayoutParams params)) return;

            State state = STATES.get(view);
            if (state == null) {
                state = new State();
                state.nativeWidth = params.width;
                state.nativeGravity = params.gravity;
                STATES.put(view, state);
            } else if (!state.applied
                    || params.width != state.appliedWidth
                    || params.gravity != Gravity.CENTER) {
                // Our values are gone (or never set): remember the current native geometry.
                state.nativeWidth = params.width;
                state.nativeGravity = params.gravity;
                state.applied = false;
            }

            if (!Prefs.on(SettingsKeys.HOME_INDICATOR)) {
                if (state.applied) {
                    if (params.width != state.nativeWidth || params.gravity != state.nativeGravity) {
                        LinearLayout.LayoutParams restored = new LinearLayout.LayoutParams(params);
                        restored.width = state.nativeWidth;
                        restored.gravity = state.nativeGravity;
                        view.setLayoutParams(restored);
                    }
                    state.applied = false;
                }
                return;
            }

            int target = targetWidth();
            state.applied = true;
            state.appliedWidth = target;
            if (params.width == target && params.gravity == Gravity.CENTER) return;
            LinearLayout.LayoutParams changed = new LinearLayout.LayoutParams(params);
            changed.width = target;
            changed.gravity = Gravity.CENTER;
            view.setLayoutParams(changed);
        } catch (Throwable t) {
            Xp.log("Home indicator apply failed", t);
        }
    }

    private static int targetWidth() {
        int preferred = UiContext.dp(SettingsKeys.HOME_INDICATOR_WIDTH_DP);
        int screenWidth = UiContext.systemMetrics().widthPixels;
        int capped = Math.round(screenWidth * 0.34f);
        int width = capped > 0 ? Math.min(preferred, capped) : preferred;
        return Math.max(UiContext.dp(96f), width);
    }
}
