package dev.coloriser17.hooks;

import java.lang.reflect.Constructor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.Xp;

/**
 * Experimental dark frosted-glass tint for the control-center backdrop (off by default).
 * Rebuilds the "BlurMixSingle" mix config with a translucent dark top layer. Toggling the
 * setting uploads a replacement mix config straight to the blur proxy (setPlatformMixConfig
 * + applyBlurConfig), so the native backdrop returns live even when native reuses its cached
 * config; the native getPanelPlatformMixConfig path is also hooked and refreshed.
 */
public final class ControlCenterTintHook {
    private static final String SCRIM_IMPL =
            "com.oplus.systemui.statusbar.phone.ScrimControllerExImp";
    private static final String SINGLE_MIX = "BlurMixSingle";
    private static final int GLASS_TOP_TINT = 0xCC0E0E12;
    private static final int GLASS_BOTTOM_TINT = 0x59000000;

    private static final class SavedMix {
        final String field;
        final Object nativeMix;

        SavedMix(String field, Object nativeMix) {
            this.field = field;
            this.nativeMix = nativeMix;
        }
    }

    /**
     * BlurMixSingle class -> field name and the native mix value. Captured once before the
     * first tint, so our own tinted mix is never recorded as native.
     */
    private static final Map<Class<?>, SavedMix> NATIVE = new ConcurrentHashMap<>();
    private static boolean sErrorLogged;

    private ControlCenterTintHook() {}

    public static void install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.CC_GLASS, ControlCenterTintHook::onSettingChanged);
        boolean hooked = Xp.findAndHookMethod(SCRIM_IMPL, loader, "getPanelPlatformMixConfig",
                new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (p.hasThrowable()) return;
                        ScrimRefresh.track(p.thisObject);
                        Object config = p.getResult();
                        if (config == null) return;
                        boolean glass = Prefs.on(SettingsKeys.CC_GLASS);
                        if (glass) {
                            tintSingleMix(config);
                        } else {
                            restoreSingleMix(config);
                        }
                    }
                });
        Xp.log("Control center tint hook: " + hooked);
    }

    /** ON-DEVICE CHECK: live glass-tint restore is not yet verified on a ColorOS 17 device. */
    private static void onSettingChanged() {
        boolean enabled = Prefs.on(SettingsKeys.CC_GLASS);
        for (Object scrim : ScrimRefresh.scrims()) {
            ScrimRefresh.Backdrop backdrop = ScrimRefresh.behindBlur(scrim);
            if (backdrop != null) applyToBackdrop(backdrop, enabled);
        }
        // Secondary path: native rebuilds any other backdrop that uses getPanelPlatformMixConfig.
        ScrimRefresh.refresh();
    }

    /**
     * Uploads a replacement mix config straight to the blur proxy.
     * ON-DEVICE CHECK: direct applyBlurConfig restore is not yet verified on a ColorOS 17 device.
     */
    private static boolean applyToBackdrop(ScrimRefresh.Backdrop backdrop, boolean enabled) {
        try {
            Object current = Xp.callMethod(backdrop.config, "getPlatformMixConfig");
            if (current == null || !current.getClass().getName().contains(SINGLE_MIX)) {
                return false;
            }
            SavedMix saved = savedMix(current);
            if (saved == null) {
                return false;
            }
            Object mix = enabled ? newMixColor(saved.nativeMix) : saved.nativeMix;
            if (mix == null) return false;
            // Restore or tint the live config object directly, so native cached references update.
            Xp.setObjectField(current, saved.field, mix);
            Object replacement = newSingleMix(current.getClass(), mix, current);
            if (replacement != null) {
                try {
                    Xp.callMethod(backdrop.config, "setPlatformMixConfig", replacement);
                } catch (Throwable ignored) {
                    // The field update on the live config is enough.
                }
            }
            Xp.callMethod(backdrop.proxy, "applyBlurConfig");
            return true;
        } catch (Throwable t) {
            if (!sErrorLogged) {
                sErrorLogged = true;
                Xp.log("Glass tint apply failed: " + t);
            }
            // Native fallback: ScrimRefresh.refresh() rebuilds the config.
            return false;
        }
    }

    /** Tints a singleMix returned by native getPanelPlatformMixConfig before native uses it. */
    private static void tintSingleMix(Object config) {
        try {
            if (!config.getClass().getName().contains(SINGLE_MIX)) return;
            SavedMix saved = savedMix(config);
            if (saved == null) return;
            Object tinted = newMixColor(saved.nativeMix);
            if (tinted != null) Xp.setObjectField(config, saved.field, tinted);
        } catch (Throwable t) {
            if (!sErrorLogged) {
                sErrorLogged = true;
                Xp.log("Glass tint skipped: " + t);
            }
        }
    }

    /** Puts the saved native mix back if a cached config still carries the tint. */
    private static void restoreSingleMix(Object config) {
        try {
            if (!config.getClass().getName().contains(SINGLE_MIX)) return;
            SavedMix saved = NATIVE.get(config.getClass());
            if (saved != null) Xp.setObjectField(config, saved.field, saved.nativeMix);
        } catch (Throwable ignored) {
            // Leave the config untouched.
        }
    }

    /** Reads the native mix value once per BlurMixSingle class; later calls return that value. */
    private static SavedMix savedMix(Object singleMix) {
        SavedMix saved = NATIVE.get(singleMix.getClass());
        if (saved != null) return saved;
        Object background = null;
        String field = null;
        try {
            background = Xp.getObjectField(singleMix, "backgroundShaderParam");
            field = "backgroundShaderParam";
        } catch (Throwable ignored) {
            // Older builds call the same member mixColor.
        }
        if (background == null) {
            try {
                background = Xp.getObjectField(singleMix, "mixColor");
                field = "mixColor";
            } catch (Throwable ignored) {
                // Leave the native config untouched.
            }
        }
        if (background == null || field == null) return null;
        SavedMix created = new SavedMix(field, background);
        SavedMix prior = NATIVE.putIfAbsent(singleMix.getClass(), created);
        return prior != null ? prior : created;
    }

    /** Builds a new BlurMixSingle with the given mix, keeping the fade and mirror state. */
    private static Object newSingleMix(Class<?> singleMixClass, Object mix, Object current) {
        try {
            for (Constructor<?> constructor : singleMixClass.getDeclaredConstructors()) {
                Class<?>[] types = constructor.getParameterTypes();
                if (types.length != 1 || !types[0].isInstance(mix)) continue;
                constructor.setAccessible(true);
                Object replacement = constructor.newInstance(mix);
                copyState(current, replacement, "getAlphaWithBlurAmount", "setAlphaWithBlurAmount");
                copyState(current, replacement, "getMirrorScale", "setMirrorScale");
                return replacement;
            }
        } catch (Throwable ignored) {
            // Fall through to the caller's field fallback.
        }
        return null;
    }

    private static void copyState(Object from, Object to, String getter, String setter) {
        try {
            Object value = Xp.callMethod(from, getter);
            if (value != null) Xp.callMethod(to, setter, value);
        } catch (Throwable ignored) {
            // Optional state on older builds.
        }
    }

    /**
     * Rebuilds MixColorWithShader(topMode, topLayerColor, bottomMode, bottomLayerColor) with the
     * native blend modes and bottom layer kept, but with a darker top tint and a darker bottom
     * layer so the frosted glass is visibly darker than the native backdrop.
     */
    private static Object newMixColor(Object nativeMix) throws Exception {
        if (nativeMix == null) return null;
        int topMode = intField(nativeMix, "getTopMode", 5);
        int bottomMode = intField(nativeMix, "getBottomMode", 2);
        int bottomColor = intField(nativeMix, "getBottomLayerColor", GLASS_BOTTOM_TINT);
        int topColor = GLASS_TOP_TINT;
        Class<?> cls = nativeMix.getClass();
        for (Constructor<?> constructor : cls.getConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            boolean allInt = types.length > 0;
            for (Class<?> type : types) {
                if (type != int.class) {
                    allInt = false;
                    break;
                }
            }
            if (!allInt) continue;
            constructor.setAccessible(true);
            if (types.length == 4) {
                return constructor.newInstance(topMode, topColor, bottomMode, bottomColor);
            }
            if (types.length == 3) return constructor.newInstance(topMode, topColor, bottomMode);
        }
        return null;
    }

    private static int intField(Object target, String getter, int fallback) {
        try {
            Object value = Xp.callMethod(target, getter);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
