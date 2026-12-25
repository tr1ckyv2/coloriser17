package dev.coloriser17.hooks;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.SparseArray;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import dev.coloriser17.Prefs;
import dev.coloriser17.R;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Replaces SystemUI resources with the module's own iOS 27 status-bar assets.
 * Ported from Coloriser 17 StatusStyle: only named resources are matched, because the host and
 * the module have separate resource ID spaces. Covers Wi-Fi, cellular, battery and status glyphs.
 */
public final class StatusStyleHook {
    private static final String SYSTEM = "com.android.systemui";
    private static final String APP = "dev.coloriser17";
    private static final String TAG = "Coloriser17";

    private static final SparseArray<Entry> ENTRIES = new SparseArray<>();
    private static final AtomicInteger HITS = new AtomicInteger();
    private static volatile Resources sIcons;
    private static volatile boolean sActive;
    private static volatile boolean sPrepared;
    private static boolean sImageTypes;
    private static int sTotal;

    private static final class Entry {
        final int local;
        final String name;
        final AtomicInteger replacements = new AtomicInteger();

        Entry(int local, String name) {
            this.local = local;
            this.name = name;
        }
    }

    private StatusStyleHook() {}

    public static void install(ClassLoader loader) {
        routeResources();
        routeTypedArray();
        Context app = UiContext.app();
        if (app != null) prepare(app);
        if (!sPrepared) {
            try {
                Method attach = Application.class.getDeclaredMethod("attach", Context.class);
                Xp.hookMethod(attach, chain -> {
                    Object self = chain.getThisObject();
                    if (self instanceof Context context) prepare(context);
                    return chain.proceed();
                });
            } catch (Throwable t) {
                Xp.log("Style attach hook skipped: " + t);
            }
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (sPrepared) return;
                Context current = UiContext.app();
                if (current != null) prepare(current);
            }, 3000L);
        }
        Xp.log("Style icon hooks installed: active=" + sActive + " matched=" + ENTRIES.size()
                + "/" + sTotal + " imageTypes=" + sImageTypes);
    }

    private static synchronized void prepare(Context context) {
        if (sPrepared) return;
        try {
            if (context == null || !SYSTEM.equals(context.getPackageName())) return;
            Resources host = context.getResources();
            Resources icons = null;
            try {
                ApplicationInfo info = Xp.moduleAppInfo();
                if (info != null) {
                    icons = context.getPackageManager().getResourcesForApplication(info);
                }
            } catch (Throwable ignored) {
                // Fall back to the package name below.
            }
            if (icons == null) {
                icons = context.getPackageManager().getResourcesForApplication(APP);
            }
            sIcons = icons;
            sImageTypes = host.getIdentifier("mobile_type", "id", SYSTEM) != 0
                    && host.getIdentifier("mobile_roaming", "id", SYSTEM) != 0
                    && host.getIdentifier("mobile_type_text", "id", SYSTEM) == 0;
            index(host, icons, R.drawable.class, "drawable", "stat_");
            index(host, icons, R.dimen.class, "dimen", "");
            index(host, icons, R.string.class, "string", "oplus_status_bar_wifi_");
            indexFallbacks(host, icons);
            sPrepared = true;
            if (ENTRIES.size() > 0) sActive = true;
            Xp.log("Style icons prepared: matched=" + ENTRIES.size() + "/" + sTotal
                    + " imageTypes=" + sImageTypes);
        } catch (Throwable t) {
            Xp.log("Style icon prepare failed", t);
        }
    }

    private static void index(Resources host, Resources icons, Class<?> fields, String type,
                              String prefix) throws Exception {
        for (Field field : fields.getFields()) {
            String name = field.getName();
            if (field.getType() != int.class || !name.startsWith(prefix)) continue;
            String target = name;
            if (sImageTypes) {
                // Keep the real type and roaming drawables; PlainMobile masks them reversibly.
                if (name.startsWith("stat_signal_connected_")
                        || name.startsWith("stat_sys_data_fully_connected_")
                        || name.equals("stat_signal_roma_lte")
                        || name.equals("stat_signal_soft_roma_lte")) continue;
                // This layout has image badges and independent SIMs, no stacked slots.
                if (name.contains("_signal_stacked_")
                        || name.equals("stat_signal_wifi_double_os17")
                        || name.startsWith("oplus_status_bar_wifi_")
                        || name.equals("status_bar_wifi_left_text_margin_end")) continue;
                if (name.endsWith("_os17")) target = name.substring(0, name.length() - 5);
            }
            sTotal++;
            int id = host.getIdentifier(target, type, SYSTEM);
            int local = field.getInt(null);
            if (id == 0) continue;
            String key = ":" + type + "/" + name;
            if ((APP + key).equals(icons.getResourceName(local))) {
                ENTRIES.put(id, new Entry(local, SYSTEM + ":" + type + "/" + target));
            }
        }
    }

    private static void alias(Resources host, String name, int local) {
        int id = host.getIdentifier(name, "drawable", SYSTEM);
        if (id == 0 || ENTRIES.get(id) != null) return;
        ENTRIES.put(id, new Entry(local, SYSTEM + ":drawable/" + name));
        sTotal++;
    }

    private static void indexFallbacks(Resources host, Resources icons) {
        try {
            for (String name : new String[]{"stat_sys_signal_null", "stat_signal_noservice_lte",
                    "stat_signal_noservice_lte_os17", "stat_signal_soft_noservice",
                    "stat_signal_soft_noservice_os17"}) {
                alias(host, name, R.drawable.stat_signal_signal_null_lte);
            }
            alias(host, "stat_signal_soft_signal_stacked_primary_noservice",
                    R.drawable.stat_signal_lte_signal_stacked_primary_noservice);
            int[] single = {
                    R.drawable.stat_signal_signal_lte_single_0_os17,
                    R.drawable.stat_signal_signal_lte_single_1_os17,
                    R.drawable.stat_signal_signal_lte_single_2_os17,
                    R.drawable.stat_signal_signal_lte_single_3_os17,
                    R.drawable.stat_signal_signal_lte_single_4_os17};
            int[] top = {
                    R.drawable.stat_signal_lte_signal_stacked_primary_0,
                    R.drawable.stat_signal_lte_signal_stacked_primary_1,
                    R.drawable.stat_signal_lte_signal_stacked_primary_2,
                    R.drawable.stat_signal_lte_signal_stacked_primary_3,
                    R.drawable.stat_signal_lte_signal_stacked_primary_4};
            int[] bottom = {
                    R.drawable.stat_signal_lte_signal_stacked_secondary_0,
                    R.drawable.stat_signal_lte_signal_stacked_secondary_1,
                    R.drawable.stat_signal_lte_signal_stacked_secondary_2,
                    R.drawable.stat_signal_lte_signal_stacked_secondary_3,
                    R.drawable.stat_signal_lte_signal_stacked_secondary_4};
            int[] wifi = {
                    R.drawable.stat_signal_wifi_signal_0_os17,
                    R.drawable.stat_signal_wifi_signal_1_os17,
                    R.drawable.stat_signal_wifi_signal_2_os17,
                    R.drawable.stat_signal_wifi_signal_3_os17,
                    R.drawable.stat_signal_wifi_signal_4_os17};
            for (int n = 0; n <= 4; n++) {
                alias(host, "stat_signal_signal_lte_single_" + n, single[n]);
                alias(host, "stat_signal_wifi_signal_" + n, wifi[n]);
                alias(host, "stat_signal_soft_signal_stacked_primary_" + n, top[n]);
                alias(host, "stat_signal_" + (n == 0 ? "single" : "signal")
                        + "_stacked_novoice_" + n, top[n]);
                alias(host, "stat_signal_single_stacked_novoice_secondary_" + n, bottom[n]);
                for (String suffix : new String[]{"", "_os17"}) {
                    alias(host, "stat_signal_soft_signal_" + n + suffix, single[n]);
                    alias(host, "stat_signal_" + (n == 0 ? "single" : "signal")
                            + "_novoice_" + n + suffix, single[n]);
                }
                for (String suffix : new String[]{"", "_fully"}) {
                    alias(host, "stat_sys_signal_" + n + suffix, single[n]);
                    alias(host, "stat_sys_signal_soft_signal_" + n + suffix, single[n]);
                }
            }
            for (int n = 0; n <= 5; n++) {
                int local = single[Math.round(n * 4f / 5f)];
                alias(host, "stat_sys_signal_5_bar_" + n, local);
                alias(host, "stat_sys_signal_5_bar_" + n + "_fully", local);
                alias(host, "stat_sys_signal_soft_5_bar_signal_" + n, local);
            }
        } catch (Throwable t) {
            Xp.log("Style alias failed", t);
        }
    }

    private static Object replacement(Resources host, int id, String method, int density) {
        Entry entry = ENTRIES.get(id);
        Resources icons = sIcons;
        if (entry == null || icons == null || host == icons) return null;
        try {
            if (!entry.name.equals(host.getResourceName(id))) return null;
        } catch (Resources.NotFoundException foreign) {
            return null;
        }
        int local = entry.local;
        Object value;
        switch (method) {
            case "getDrawable":
            case "getDrawableForDensity":
                value = icons.getDrawableForDensity(local, density, null);
                break;
            case "getXml":
                value = icons.getXml(local);
                break;
            case "getDimension":
                value = icons.getDimension(local);
                break;
            case "getDimensionPixelOffset":
                value = icons.getDimensionPixelOffset(local);
                break;
            case "getDimensionPixelSize":
            case "getLayoutDimension":
                value = icons.getDimensionPixelSize(local);
                break;
            case "getText":
            case "getString":
                value = icons.getString(local);
                break;
            default:
                value = null;
        }
        if (value != null) {
            entry.replacements.incrementAndGet();
            int hit = HITS.incrementAndGet();
            if (hit == 1) {
                String message = "Style icons: first replacement via " + method + " "
                        + entry.name;
                Xp.log(message);
                Log.i(TAG, message);
            }
        }
        return value;
    }

    private static void routeResources() {
        route("getDrawable", int.class, Resources.Theme.class);
        route("getDrawableForDensity", int.class, int.class, Resources.Theme.class);
        route("getXml", int.class);
        route("getDimension", int.class);
        route("getDimensionPixelSize", int.class);
        route("getDimensionPixelOffset", int.class);
        route("getText", int.class);
        route("getString", int.class);
    }

    private static void route(String method, Class<?>... params) {
        try {
            Method target = Resources.class.getMethod(method, params);
            Xp.hookMethod(target, chain -> {
                if (sActive && Prefs.on(SettingsKeys.STATUSBAR_ICONS)) {
                    try {
                        Resources host = (Resources) chain.getThisObject();
                        int id = (Integer) chain.getArg(0);
                        int density = "getDrawableForDensity".equals(method)
                                ? (Integer) chain.getArg(1) : 0;
                        Object value = replacement(host, id, method, density);
                        if (value != null) return value;
                    } catch (Throwable t) {
                        Xp.log("Style resource replacement failed", t);
                    }
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Xp.log("Style resource hook skipped: " + method + " (" + t.getMessage() + ")");
        }
    }

    private static void routeTypedArray() {
        attribute("getDrawable", int.class);
        attribute("getDimension", int.class, float.class);
        attribute("getDimensionPixelSize", int.class, int.class);
        attribute("getDimensionPixelOffset", int.class, int.class);
        attribute("getLayoutDimension", int.class, int.class);
        attribute("getLayoutDimension", int.class, String.class);
    }

    private static void attribute(String method, Class<?>... params) {
        try {
            Method target = TypedArray.class.getMethod(method, params);
            Xp.hookMethod(target, chain -> {
                if (sActive && Prefs.on(SettingsKeys.STATUSBAR_ICONS)) {
                    try {
                        TypedArray array = (TypedArray) chain.getThisObject();
                        int id = array.getResourceId((Integer) chain.getArg(0), 0);
                        if (id != 0) {
                            Object value = replacement(array.getResources(), id, method, 0);
                            if (value != null) return value;
                        }
                    } catch (Throwable t) {
                        Xp.log("Style layout replacement failed", t);
                    }
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Xp.log("Style attribute hook skipped: " + method + " (" + t.getMessage() + ")");
        }
    }
}
