package dev.coloriser17.hooks;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Turns the notification shade "clear all" button into a round iOS-style button.
 * Hook target: com.oplus.systemui.notification.clearall.ClearAllController (ColorOS 17).
 * Turning the setting off puts the button back to its native width, live.
 */
public final class NotificationHook {
    private static final Set<Object> CONTROLLERS = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static boolean sSkipLogged;

    private NotificationHook() {}

    public static void install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.ROUND_CLEAR_ALL, NotificationHook::applyTracked);

        try {
            Class<?> controller = Xp.findClass(
                    "com.oplus.systemui.notification.clearall.ClearAllController", loader);
            HookCallback update = new HookCallback() {
                @Override
                protected void after(HookParam p) {
                    apply(p.thisObject);
                }
            };
            int hooked = Xp.hookAllMethods(controller, "updateLayoutParams", update);
            if (Xp.findAndHookMethod(controller, "updateVisibility", boolean.class, update)) {
                hooked++;
            }
            Xp.log("Notification clear-all hooks: " + hooked);
        } catch (Throwable t) {
            Xp.log("Notification clear-all hook unavailable: " + t.getMessage());
        }
    }

    /**
     * Re-applies the current setting to every seen controller; restores native width when off.
     * ON-DEVICE CHECK: live clear-all restore is not yet verified on a ColorOS 17 device.
     */
    private static void applyTracked() {
        ArrayList<Object> controllers;
        synchronized (CONTROLLERS) {
            controllers = new ArrayList<>(CONTROLLERS);
        }
        for (Object controller : controllers) apply(controller);
    }

    private static void apply(Object controller) {
        try {
            if (!(Xp.getObjectField(controller, "clearAll") instanceof View button)) return;
            ViewGroup.LayoutParams params = button.getLayoutParams();
            if (params == null) return;
            int height = Xp.getIntField(controller, "iconHeight");
            int nativeWidth = Xp.getIntField(controller, "iconWidth");
            if (height <= 0 || nativeWidth <= 0) return;
            if (UiContext.app() == null) {
                Context context = button.getContext();
                if (context != null) {
                    UiContext.attach(context);
                    Prefs.ensureStarted();
                    Prefs.refreshNow();
                }
            }
            CONTROLLERS.add(controller);
            int width = Prefs.on(SettingsKeys.ROUND_CLEAR_ALL) ? height : nativeWidth;
            if (params.width == width) return;
            params.width = width;
            button.setLayoutParams(params);
            button.invalidateOutline();
        } catch (Throwable t) {
            if (!sSkipLogged) {
                sSkipLogged = true;
                Xp.log("Round clear-all apply skipped: " + t.getMessage());
            }
        }
    }
}
