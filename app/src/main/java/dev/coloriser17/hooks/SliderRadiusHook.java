package dev.coloriser17.hooks;

import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.Xp;

/** Hooks brightness/volume slider radius calls and replays their native value when the setting is off. */
final class SliderRadiusHook {
    private static final class SavedCall {
        final Object nativeRadius;
        final WeakReference<View> seekBar;

        SavedCall(Object nativeRadius, View seekBar) {
            this.nativeRadius = nativeRadius;
            this.seekBar = seekBar == null ? null : new WeakReference<>(seekBar);
        }
    }

    private static final Map<View, SavedCall> SLIDERS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> REPLAYING = new ThreadLocal<>();

    private SliderRadiusHook() {}

    static int install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.CC_RADIUS, SliderRadiusHook::replay);
        Class<?> slider = Xp.findClassIfExists(
                "com.oplus.systemui.qs.base.seek.OplusQsBaseToggleSliderLayout", loader);
        if (slider == null) return 0;
        int hooked = 0;
        if (Xp.findAndHookDeclaredMethod(slider, "onAttachedToWindow", new HookCallback() {
            @Override
            protected void after(HookParam p) {
                if (p.thisObject instanceof View view) captureIfMissing(view);
            }
        })) {
            hooked++;
        }
        // ColorOS 17 declares onSizeChanged on the base slider; use it as an extra discovery pass.
        if (Xp.findAndHookDeclaredMethod(slider, "onSizeChanged",
                int.class, int.class, int.class, int.class, new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (p.thisObject instanceof View view) captureIfMissing(view);
                    }
                })) {
            hooked++;
        }
        if (Xp.findAndHookMethod(slider, "setCornerRadius", float.class, new HookCallback() {
            @Override
            protected void before(HookParam p) {
                boolean enabled = Prefs.on(SettingsKeys.CC_RADIUS);
                if (p.thisObject instanceof View view) {
                    remember(view, p.args[0], enabled);
                }
                if (enabled) p.args[0] = ControlCenterRadiusHook.radiusPx();
            }
        })) {
            hooked++;
        }
        return hooked;
    }

    /** Saves the native radius passed by native code, ignoring our own replayed/hooked value. */
    private static void remember(View view, Object radius, boolean enabled) {
        if (Boolean.TRUE.equals(REPLAYING.get()) || !(radius instanceof Number value)) return;
        if (enabled && Math.abs(value.floatValue() - ControlCenterRadiusHook.radiusPx()) < 0.01f) {
            return;
        }
        SLIDERS.put(view, new SavedCall(radius, null));
    }

    /**
     * Captures sliders whose constructor radius call was inlined or ran before hooks loaded,
     * mirroring the native updateCornerRadius()/getRadius() path.
     */
    private static void captureIfMissing(View slider) {
        if (SLIDERS.containsKey(slider)) return;
        try {
            Xp.callMethod(slider, "updateCornerRadius");
            if (SLIDERS.containsKey(slider)) return;
            Object radius = Xp.callMethod(slider, "getRadius");
            if (radius instanceof Number) {
                SLIDERS.put(slider, new SavedCall(radius, null));
            }
        } catch (Throwable ignored) {
            // Slider layout does not expose the capture methods on this build.
        }
    }

    /**
     * Replays each slider's last native radius call; the hooks apply or keep the native value.
     * ON-DEVICE CHECK: live slider restore is not yet verified on a ColorOS 17 device.
     */
    private static void replay() {
        ArrayList<Map.Entry<View, SavedCall>> entries;
        synchronized (SLIDERS) {
            entries = new ArrayList<>(SLIDERS.entrySet());
        }
        REPLAYING.set(Boolean.TRUE);
        try {
            for (Map.Entry<View, SavedCall> entry : entries) {
                SavedCall saved = entry.getValue();
                try {
                    Xp.callMethod(entry.getKey(), "setCornerRadius", saved.nativeRadius);
                } catch (Throwable ignored) {
                    // Slider view is detached or the method changed.
                }
            }
        } finally {
            REPLAYING.remove();
        }
    }
}
