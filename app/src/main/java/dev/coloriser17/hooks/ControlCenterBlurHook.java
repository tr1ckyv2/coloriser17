package dev.coloriser17.hooks;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Raises the frosted-glass blur radius for the notification shade and control center.
 * The override only applies while ScrimControllerExImp rebuilds the behind-scrim backdrop,
 * so tiles, keyguard and other panels keep their native blur. Turning the setting off asks
 * the tracked scrim controllers to rebuild and restores the saved native radius as fallback.
 */
public final class ControlCenterBlurHook {
    private static final String BLUR_EX_KT =
            "com.oplusos.systemui.common.util.NotifiAndQsPlatformBlurExKt";
    private static final String SCRIM_IMPL =
            "com.oplus.systemui.statusbar.phone.ScrimControllerExImp";

    private static final class SavedBlur {
        final WeakReference<Object> proxy;
        final int nativeRadius;

        SavedBlur(Object proxy, int nativeRadius) {
            this.proxy = new WeakReference<>(proxy);
            this.nativeRadius = nativeRadius;
        }
    }

    /** Non-null while the scrim controller rebuilds the shade/control-center backdrop. */
    private static final ThreadLocal<Integer> PANEL_DEPTH = new ThreadLocal<>();
    /** Native radius observed before our override, used when native reuses the mutated config. */
    private static volatile int sNativeRadius;
    /** blur config -> proxy and the native radius it had before the first override. */
    private static final Map<Object, SavedBlur> BLURS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ControlCenterBlurHook() {}

    public static void install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.CC_BLUR, ControlCenterBlurHook::onSettingChanged);

        HookCallback scrimUpdate = new HookCallback() {
            @Override
            protected void before(HookParam p) {
                Integer depth = PANEL_DEPTH.get();
                p.setExtra(depth == null ? 0 : depth);
                PANEL_DEPTH.set(depth == null ? 1 : depth + 1);
            }

            @Override
            protected void after(HookParam p) {
                try {
                    ScrimRefresh.track(p.thisObject);
                    if (p.hasThrowable()) return;
                    if (Prefs.on(SettingsKeys.CC_BLUR)) {
                        applyRadiusToScrim(p.thisObject);
                    } else {
                        rememberNativeRadius(p.thisObject);
                    }
                } finally {
                    if (p.getExtra() instanceof Integer depth) {
                        if (depth == 0) PANEL_DEPTH.remove();
                        else PANEL_DEPTH.set(depth);
                    }
                }
            }
        };
        Class<?> scrim = Xp.findClassIfExists(SCRIM_IMPL, loader);
        int guarded = 0;
        if (scrim != null) {
            guarded += Xp.hookAllMethods(scrim, "refreshBehindDrawable", scrimUpdate);
            guarded += Xp.hookAllMethods(scrim, "updateBehindMixConfig", scrimUpdate);
        }

        boolean panelBlur = Xp.findAndHookMethod(BLUR_EX_KT, loader, "panelBlurRadius", Context.class,
                new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (p.hasThrowable()) return;
                        rememberRadiusResult(p.getResult());
                        if (PANEL_DEPTH.get() != null && Prefs.on(SettingsKeys.CC_BLUR)) {
                            p.setResult(UiContext.dp(SettingsKeys.CC_BLUR_RADIUS_DP));
                        }
                    }
                });

        Xp.log("Panel blur hooks: scopedUpdates=" + guarded + " panelBlurRadius=" + panelBlur);
    }

    private static int customRadius() {
        return UiContext.dp(SettingsKeys.CC_BLUR_RADIUS_DP);
    }

    /** Keeps the native radius a method computed before we replace its result. */
    private static void rememberRadiusResult(Object result) {
        if (result instanceof Number value) {
            int radius = value.intValue();
            if (radius > 0 && radius != customRadius()) sNativeRadius = radius;
        }
    }

    /** ON-DEVICE CHECK: live blur restore is not yet verified on a ColorOS 17 device. */
    private static void onSettingChanged() {
        restoreBlurConfigs(Prefs.on(SettingsKeys.CC_BLUR));
        ScrimRefresh.refresh();
    }

    /**
     * Fallback when native reuses the already-mutated config: put the saved radius back live.
     * ON-DEVICE CHECK: fallback restore is not yet verified on a ColorOS 17 device.
     */
    private static void restoreBlurConfigs(boolean enabled) {
        int custom = customRadius();
        List<Map.Entry<Object, SavedBlur>> entries;
        synchronized (BLURS) {
            entries = new ArrayList<>(BLURS.entrySet());
        }
        for (Map.Entry<Object, SavedBlur> entry : entries) {
            SavedBlur saved = entry.getValue();
            Object proxy = saved.proxy.get();
            if (proxy == null) continue;
            try {
                int current = ((Number) Xp.callMethod(entry.getKey(), "getBlurRadius")).intValue();
                int target = enabled ? custom : saved.nativeRadius;
                // When off, only act if our custom radius is still in the config.
                if ((!enabled && current != custom) || current == target) continue;
                Xp.setIntField(entry.getKey(), "blurRadius", target);
                Xp.callMethod(proxy, "applyBlurConfig");
            } catch (Throwable ignored) {
                // Config was replaced by the native rebuild.
            }
        }
    }

    /** Commits the custom radius to the shade behind-scrim drawable when the native path caches it. */
    private static void applyRadiusToScrim(Object scrimImpl) {
        ScrimRefresh.Backdrop backdrop = ScrimRefresh.behindBlur(scrimImpl);
        if (backdrop == null) return;
        try {
            Object config = backdrop.config;
            int radius = customRadius();
            int current = ((Number) Xp.callMethod(config, "getBlurRadius")).intValue();
            int nativeRadius = sNativeRadius > 0 ? sNativeRadius : (current != radius ? current : 0);
            if (nativeRadius > 0 && nativeRadius != radius) {
                synchronized (BLURS) {
                    if (!BLURS.containsKey(config)) {
                        BLURS.put(config, new SavedBlur(backdrop.proxy, nativeRadius));
                    }
                }
            }
            if (current == radius) return;
            Xp.setIntField(config, "blurRadius", radius);
            Xp.callMethod(backdrop.proxy, "applyBlurConfig");
        } catch (Throwable ignored) {
            // Optional path; the panelBlurRadius override still applies.
        }
    }

    /** Records the native radius seen while the setting is off, for later fallback restores. */
    private static void rememberNativeRadius(Object scrimImpl) {
        ScrimRefresh.Backdrop backdrop = ScrimRefresh.behindBlur(scrimImpl);
        if (backdrop == null) return;
        try {
            int custom = customRadius();
            int current = ((Number) Xp.callMethod(backdrop.config, "getBlurRadius")).intValue();
            if (current <= 0 || current == custom) return;
            synchronized (BLURS) {
                if (!BLURS.containsKey(backdrop.config)) {
                    BLURS.put(backdrop.config, new SavedBlur(backdrop.proxy, current));
                }
            }
        } catch (Throwable ignored) {
            // Config layout changed.
        }
    }
}
