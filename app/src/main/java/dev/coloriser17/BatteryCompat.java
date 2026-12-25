package dev.coloriser17;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedInterface;

/**
 * Draws the Coloriser 17 battery icon on ColorOS builds that use the vertical battery drawable.
 * Coloriser 17's Battery hook only styles HorizontalBatteryContentDrawable, so this compatibility
 * hook replaces the battery ImageView drawable with {@link IosBatteryDrawable}, widens the view
 * to the iOS horizontal size and hides the native external percentage.
 */
final class BatteryCompat {
    private static final String TAG = "iOS27StatusBar";
    private static final Map<View, Integer> HIDDEN_PERCENT_POSTED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private BatteryCompat() {}

    static void install(XposedInterface module, ClassLoader cl,
                        java.util.function.BooleanSupplier enabled) {
        try {
            Resources icons = null;
            try {
                Application app = (Application) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
                icons = app.getPackageManager().getResourcesForApplication(
                        module.getModuleApplicationInfo());
            } catch (Throwable ignored) {
                // Resolved lazily through the battery view context.
            }
            final Resources moduleIcons = icons;
            Method setImage = ImageView.class.getDeclaredMethod("setImageDrawable",
                    Drawable.class);
            module.hook(setImage).intercept(chain -> {
                if (!enabled.getAsBoolean()) return chain.proceed();
                Object self = chain.getThisObject();
                if (!(self instanceof ImageView iv)) return chain.proceed();
                Drawable requested = (Drawable) chain.getArg(0);
                if (requested == null || !isBattery(iv, requested)) return chain.proceed();
                Resources res = moduleIcons != null ? moduleIcons
                        : moduleResources(iv.getContext(), module);
                if (res == null) return chain.proceed();
                openPrefs(iv.getContext());
                IosBatteryDrawable custom = new IosBatteryDrawable(requested, res);
                Object[] args = chain.getArgs().toArray();
                args[0] = custom;
                Object result = chain.proceed(args);
                afterBind(iv, custom);
                return result;
            });
            try {
                Class<?> meter = Match.owner(cl,
                        "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView");
                Method dispatch = Match.instance(meter, true, "dispatchDraw", void.class,
                        android.graphics.Canvas.class);
                module.hook(dispatch).intercept(chain -> {
                    if (enabled.getAsBoolean() && chain.getThisObject() instanceof ViewGroup host) {
                        try {
                            hideCompanions(host);
                        } catch (Throwable ignored) {
                            // Keep drawing.
                        }
                    }
                    return chain.proceed();
                });
            } catch (Throwable ignored) {
                // Companion hide also runs on each battery bind.
            }
            Log.i(TAG, "battery compat installed (vertical battery drawable)");
        } catch (Throwable error) {
            ModuleLog.error("电池兼容", error);
            Log.w(TAG, "battery compat skipped", error);
        }
    }

    private static Resources moduleResources(Context context, XposedInterface module) {
        try {
            return context.getPackageManager().getResourcesForApplication(
                    module.getModuleApplicationInfo());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isBattery(ImageView iv, Drawable drawable) {
        String name = drawable.getClass().getName();
        if (!name.contains("BatteryContentDrawable")) return false;
        try {
            return "battery_icon_view".equals(
                    iv.getResources().getResourceEntryName(iv.getId()));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureReceiver(Context context) {
        if (receiverRegistered) return;
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    for (IosBatteryDrawable d : new ArrayList<>(IosBatteryDrawable.ACTIVE)) {
                        if (d != null) d.invalidateSelf();
                    }
                }
            };
            context.getApplicationContext().registerReceiver(receiver,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_EXPORTED);
            receiverRegistered = true;
        } catch (Throwable ignored) {
            // Battery views still redraw on the next SystemUI bind.
        }
    }

    private static volatile boolean receiverRegistered;

    private static void afterBind(ImageView iv, IosBatteryDrawable custom) {
        try {
            ensureReceiver(iv.getContext());
            custom.settings(inside(), sApple, sWeight);
            ViewGroup.LayoutParams lp = iv.getLayoutParams();
            if (lp != null) {
                float density = iv.getResources().getDisplayMetrics().density;
                int width = Math.round(25f * density);
                int height = Math.round(13f * density);
                int originalWidth = lp.width > 0 ? lp.width : iv.getWidth();
                iv.setScaleType(ImageView.ScaleType.FIT_XY);
                if (lp.width != width || lp.height != height) {
                    lp.width = width;
                    lp.height = height;
                    iv.setLayoutParams(lp);
                    iv.requestLayout();
                }
                // The end-side layout anchors the icon to its left edge, so widen to the left
                // and keep the right edge inside the screen.
                if (originalWidth > 0 && originalWidth < width) {
                    iv.setTranslationX(-(width - originalWidth));
                }
            }
            ViewParent parent = iv.getParent();
            for (int depth = 0; parent instanceof ViewGroup group && depth < 4;
                 depth++, parent = group.getParent()) {
                hideCompanions(group);
            }
        } catch (Throwable ignored) {
            // Keep the native layout if a view is not ready.
        }
    }

    private static void hideCompanions(ViewGroup group) {
        hidePercent(group);
        applyChargeVisibility(group, sInside);
    }

    private static void hidePercent(ViewGroup group) {
        try {
            Resources res = group.getResources();
            int id = res.getIdentifier("battery_percentage_view", "id", Protocol.SYSTEM);
            if (id == 0) return;
            View percent = group.findViewById(id);
            if (percent != null && percent.getVisibility() != View.GONE) {
                percent.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
            // Some builds have no external percentage view.
        }
    }

    private static void applyChargeVisibility(ViewGroup group, boolean inside) {
        try {
            Resources res = group.getResources();
            int id = res.getIdentifier("battery_charge_icon", "id", Protocol.SYSTEM);
            if (id == 0) return;
            View charge = group.findViewById(id);
            if (charge == null) return;
            if (inside && charge.getVisibility() != View.GONE) {
                charge.setVisibility(View.GONE);
            } else if (!inside && charge.getVisibility() == View.GONE) {
                charge.setVisibility(View.VISIBLE);
            }
        } catch (Throwable ignored) {
            // Optional charging view.
        }
    }

    // ------------------------------------------------------------------ state helpers

    private static volatile android.content.SharedPreferences sPrefs;
    private static volatile boolean sInside;
    private static volatile boolean sApple;
    private static volatile int sWeight = Protocol.REGULAR;

    private static synchronized void openPrefs(Context context) {
        if (sPrefs != null || context == null) return;
        try {
            Context app = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app == null) app = context.getApplicationContext();
            if (app == null) return;
            android.content.SharedPreferences prefs = IosPrefs.open(app);
            prefs.registerOnSharedPreferenceChangeListener((p, key) -> reloadSettings());
            sPrefs = prefs;
            reloadSettings();
        } catch (Throwable ignored) {
            // Retried on the next battery bind.
        }
    }

    private static void reloadSettings() {
        android.content.SharedPreferences p = sPrefs;
        if (p == null) return;
        boolean apple = p.getBoolean(Protocol.APPLE_BATTERY, false);
        boolean custom = p.getBoolean(Protocol.AppleFont.BATTERY.custom, false);
        int weight = p.getInt(Protocol.AppleFont.BATTERY.weight, Protocol.REGULAR);
        int resolved = apple
                ? (custom && weight >= Protocol.WEIGHT_MIN && weight <= Protocol.WEIGHT_MAX
                    ? weight : Protocol.REGULAR)
                : 0;
        sApple = apple;
        sWeight = resolved;
        sInside = p.getBoolean("inside", false);
        for (IosBatteryDrawable d : new ArrayList<>(IosBatteryDrawable.ACTIVE)) {
            if (d != null) {
                d.settings(sInside, sApple, sWeight);
                d.invalidateSelf();
            }
        }
    }

    static boolean inside() { return sInside; }

    static int level(Drawable original) {
        if (original != null) {
            try {
                Method m = original.getClass().getMethod("getBatteryLevel");
                m.setAccessible(true);
                Object value = m.invoke(original);
                if (value instanceof Integer lvl) return Math.max(0, Math.min(100, lvl));
            } catch (Throwable ignored) {
                // Fall back to the battery broadcast.
            }
        }
        try {
            Context app = currentApp();
            if (app != null) {
                Intent battery = app.registerReceiver(null,
                        new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (battery != null) {
                    int lvl = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    if (lvl >= 0 && scale > 0) return Math.max(0, Math.min(100, lvl * 100 / scale));
                }
            }
        } catch (Throwable ignored) {
            // Unknown level.
        }
        return 100;
    }

    static boolean charging(Drawable original) {
        if (original != null) {
            try {
                Method m = original.getClass().getMethod("isCharging");
                m.setAccessible(true);
                Object value = m.invoke(original);
                if (value instanceof Boolean charging) return charging;
            } catch (Throwable ignored) {
                // Fall back to the battery broadcast.
            }
        }
        try {
            Context app = currentApp();
            if (app == null) return false;
            Intent battery = app.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) return false;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            return status == BatteryManager.BATTERY_STATUS_CHARGING;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean night(Drawable original) {
        try {
            if (original != null) {
                Method m = original.getClass().getMethod("getOutlineColor");
                m.setAccessible(true);
                Object c = m.invoke(original);
                if (c instanceof Integer color && android.graphics.Color.alpha(color) != 0) {
                    double lum = (0.299 * android.graphics.Color.red(color)
                            + 0.587 * android.graphics.Color.green(color)
                            + 0.114 * android.graphics.Color.blue(color)) / 255.0;
                    return lum > 0.6;
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the night mode configuration.
        }
        try {
            Context app = currentApp();
            if (app != null) {
                return (app.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            }
        } catch (Throwable ignored) {
            // Unknown.
        }
        return false;
    }

    private static Context currentApp() {
        try {
            Object value = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            return value instanceof Context c ? c : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
