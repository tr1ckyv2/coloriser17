package dev.coloriser17.hooks;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import dev.coloriser17.xposed.Xp;

/** Weakly remembers ScrimControllerExImp instances and resolves their shade behind-blur state. */
final class ScrimRefresh {
    /** Behind-scrim blur proxy and its config, used by the blur and glass hooks. */
    static final class Backdrop {
        final Object proxy;
        final Object config;

        Backdrop(Object proxy, Object config) {
            this.proxy = proxy;
            this.config = config;
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<Object> SCRIMS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static boolean sRefreshPending;

    private ScrimRefresh() {}

    static void track(Object scrim) {
        SCRIMS.add(scrim);
    }

    static ArrayList<Object> scrims() {
        synchronized (SCRIMS) {
            return new ArrayList<>(SCRIMS);
        }
    }

    /** Returns the behind-scrim blur proxy/config pair, or null when the drawable is not AutoBlur. */
    static Backdrop behindBlur(Object scrimImpl) {
        try {
            Object controller = Xp.callMethod(scrimImpl, "getScrimController");
            Object scrimBehind = Xp.callMethod(controller, "getScrimBehind");
            Object drawable = Xp.callMethod(scrimBehind, "getDrawable");
            if (drawable == null || !drawable.getClass().getName().endsWith("AutoBlurDrawable")) {
                return null;
            }
            Object proxy = Xp.callMethod(drawable, "getViewBlurProxy");
            if (proxy == null) return null;
            Object config = Xp.callMethod(proxy, "getBlurConfig");
            return config == null ? null : new Backdrop(proxy, config);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Posts one native backdrop rebuild per burst on the main thread.
     * ON-DEVICE CHECK: updateBehindMixConfig refresh is not yet verified on a ColorOS 17 device.
     */
    static void refresh() {
        synchronized (ScrimRefresh.class) {
            if (sRefreshPending) return;
            sRefreshPending = true;
        }
        MAIN.post(() -> {
            synchronized (ScrimRefresh.class) {
                sRefreshPending = false;
            }
            for (Object scrim : scrims()) {
                try {
                    Xp.callMethod(scrim, "updateBehindMixConfig");
                } catch (Throwable ignored) {
                    // Scrim is detached or the method changed.
                }
            }
        });
    }
}
