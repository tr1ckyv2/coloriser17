package dev.coloriser17.xposed;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.util.DisplayMetrics;

/** Minimal environment information for hooks running inside SystemUI. */
public final class UiContext {
    // Application context lives for the whole SystemUI process; holding it is intentional.
    @SuppressLint("StaticFieldLeak")
    private static volatile Context sApp;

    private UiContext() {}

    public static void attach(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        sApp = app != null ? app : context;
    }

    public static Context app() {
        return sApp;
    }

    public static float density() {
        try {
            Context app = sApp;
            if (app != null) return app.getResources().getDisplayMetrics().density;
        } catch (Throwable ignored) {
            // Fall through to the system resources.
        }
        return Resources.getSystem().getDisplayMetrics().density;
    }

    public static int dp(float value) {
        return Math.round(value * density());
    }

    public static DisplayMetrics systemMetrics() {
        try {
            Context app = sApp;
            if (app != null) return app.getResources().getDisplayMetrics();
        } catch (Throwable ignored) {
            // Fall through to the system resources.
        }
        return Resources.getSystem().getDisplayMetrics();
    }

    public static boolean night() {
        try {
            Context app = sApp;
            if (app != null) {
                return (app.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            }
        } catch (Throwable ignored) {
            // Fall through to the system resources.
        }
        return (Resources.getSystem().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
