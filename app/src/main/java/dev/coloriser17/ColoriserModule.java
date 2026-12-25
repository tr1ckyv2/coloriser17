package dev.coloriser17;

import android.annotation.SuppressLint;
import android.content.Context;

import dev.coloriser17.hooks.SystemUiHooks;
import dev.coloriser17.Main;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/** libxposed API 101 entry point. LSPosed loads this class into com.android.systemui. */
public final class ColoriserModule extends XposedModule {
    private static boolean sInstalled;
    private static Main sColoriser;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        Xp.attach(this);
        Xp.log("Module loaded");
        android.content.SharedPreferences remote = null;
        try {
            remote = getRemotePreferences(SettingsKeys.PREFS);
        } catch (Throwable t) {
            Xp.log("Remote preferences unavailable: " + t);
        }
        Prefs.attach(remote);
        try {
            sColoriser = new Main();
            sColoriser.attachFramework(this);
            Xp.log("Coloriser 17 main attached");
        } catch (Throwable t) {
            Xp.log("Coloriser 17 main unavailable: " + t);
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!"com.android.systemui".equals(param.getPackageName())) return;
        synchronized (ColoriserModule.class) {
            if (sInstalled) return;
            sInstalled = true;
        }
        Xp.log("SystemUI ready, installing hooks");
        try {
            Context app = currentApplication();
            if (app != null) UiContext.attach(app);
        } catch (Throwable t) {
            Xp.log("Could not read Application context", t);
        }
        try {
            Main ios = sColoriser;
            if (ios == null) {
                ios = new Main();
                ios.attachFramework(this);
                sColoriser = ios;
            }
            ios.onPackageReady(param);
        } catch (Throwable t) {
            Xp.log("Coloriser 17 hook installation failed", t);
        }
        Prefs.ensureStarted();
        Prefs.refreshNow();
        try {
            SystemUiHooks.install(param.getClassLoader());
        } catch (Throwable t) {
            Xp.log("Hook installation failed", t);
        }
    }

    @SuppressLint("PrivateApi")
    private static Context currentApplication() throws Exception {
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        Object app = activityThread.getMethod("currentApplication").invoke(null);
        return app instanceof Context ? (Context) app : null;
    }
}
