package dev.coloriser17.hooks;

import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Coordinator for the 28dp control-center corner radius. It applies the radius to sliders,
 * ColorOS 17 highlight tiles and 2x1 cards; each target restores native corners live when
 * the setting is turned off.
 */
public final class ControlCenterRadiusHook {
    private static final String CONSTANT_CLASS = "com.oplus.systemui.qs.base.res.util.QSConstant";

    private ControlCenterRadiusHook() {}

    static float radiusPx() {
        return UiContext.dp(SettingsKeys.CC_RADIUS_DP);
    }

    public static void install(ClassLoader loader) {
        int sliders = SliderRadiusHook.install(loader);
        int tiles = 0;
        int cards = 0;
        Class<?> constant = Xp.findClassIfExists(CONSTANT_CLASS, loader);
        if (constant != null) {
            tiles = TileRadiusHook.install(loader, constant);
            cards = CardRadiusHook.install(loader, constant);
        }
        Xp.log("Radius hooks: sliders=" + sliders + " tiles=" + tiles + " cards=" + cards);
    }
}
