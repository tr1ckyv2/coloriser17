package dev.coloriser17.hooks;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.Xp;

/** ColorOS 17 tile highlight outlines: swaps the provider and republishes native/custom outlines live. */
final class TileRadiusHook {
    private static final String OUTLINE_PROVIDER =
            "com.oplusos.systemui.common.outline.RoundRectOutlineProvider";
    private static final String[] INTERACTORS = {
            "com.oplus.systemui.qs.res.domain.interactor.StdQSTileResInteractor$startHighlightTileOutlineCollection$2",
            "com.oplus.systemui.qs.res.domain.interactor.SepQSTileResInteractor$startHighlightTileOutlineCollection$2"};

    private static final class SavedOutline {
        final WeakReference<Context> context;
        final Object nativeOutline;

        SavedOutline(Context context, Object nativeOutline) {
            this.context = new WeakReference<>(context);
            this.nativeOutline = nativeOutline;
        }
    }

    /** res pool class -> native outline and the context that built it. */
    private static final Map<Class<?>, SavedOutline> OUTLINES = new ConcurrentHashMap<>();
    private static Class<?> sConstant;

    private TileRadiusHook() {}

    static int install(ClassLoader loader, Class<?> constant) {
        sConstant = constant;
        Prefs.addFeatureListener(SettingsKeys.CC_RADIUS, TileRadiusHook::refresh);
        int hooked = 0;
        for (String name : INTERACTORS) {
            String poolName = "com.oplus.systemui.qs.base.res."
                    + (name.contains("StdQSTileResInteractor") ? "StdQSResPool" : "SepQSResPool");
            Class<?> pool = Xp.findClassIfExists(poolName, loader);
            if (Xp.findAndHookMethod(name, loader, "invokeSuspend", Object.class, new HookCallback() {
                @Override
                protected void after(HookParam p) {
                    if (p.hasThrowable()) return;
                    Object result = p.getResult();
                    if (result == null || !OUTLINE_PROVIDER.equals(result.getClass().getName())) return;
                    try {
                        Object interactor = Xp.getObjectField(p.thisObject, "this$0");
                        Context context = (Context) Xp.getObjectField(interactor, "context");
                        if (context == null) return;
                        if (pool != null) OUTLINES.put(pool, new SavedOutline(context, result));
                        if (!Prefs.on(SettingsKeys.CC_RADIUS)) return;
                        Object outline = Xp.callStaticMethod(constant,
                                "getSmoothRoundRectOutlineProvider", context,
                                ControlCenterRadiusHook.radiusPx());
                        if (outline != null) p.setResult(outline);
                    } catch (Throwable ignored) {
                        // Keep the native outline.
                    }
                }
            })) {
                hooked++;
            }
        }
        return hooked;
    }

    /**
     * Pushes the native or custom outline through the native StateFlow so bound tiles redraw.
     * ON-DEVICE CHECK: live tile-outline restore is not yet verified on a ColorOS 17 device.
     */
    private static void refresh() {
        boolean enabled = Prefs.on(SettingsKeys.CC_RADIUS);
        for (Map.Entry<Class<?>, SavedOutline> entry : OUTLINES.entrySet()) {
            SavedOutline saved = entry.getValue();
            Context context = saved.context.get();
            if (context == null) continue;
            Object outline = saved.nativeOutline;
            if (enabled) {
                try {
                    Object custom = Xp.callStaticMethod(sConstant,
                            "getSmoothRoundRectOutlineProvider", context,
                            ControlCenterRadiusHook.radiusPx());
                    if (custom != null) outline = custom;
                } catch (Throwable ignored) {
                    // Keep the native outline.
                }
            }
            if (outline == null) continue;
            try {
                Xp.callStaticMethod(entry.getKey(), "updateHighLightTileOutline", outline);
            } catch (Throwable ignored) {
                // Pool method not present on this build.
            }
        }
    }
}
