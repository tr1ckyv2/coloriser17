package dev.coloriser17.hooks;

import dev.coloriser17.xposed.Xp;

/** Installs every SystemUI hook group. A missing OEM class only disables its own feature. */
public final class SystemUiHooks {
    private SystemUiHooks() {}

    public static void install(ClassLoader loader) {
        StatusBarVisibilityHook.install(loader);
        ControlCenterRadiusHook.install(loader);
        ControlCenterColorHook.install(loader);
        ControlCenterBlurHook.install(loader);
        ControlCenterTintHook.install(loader);
        NotificationHook.install(loader);
        NotificationCenterHook.install(loader);
        GlassClockHook.install(loader);
        NavigationHook.install(loader);
        Xp.log("Hook installation pass complete");
    }
}
