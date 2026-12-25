package dev.coloriser17.hooks;

import android.view.View;
import android.view.ViewParent;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.Xp;

/**
 * Declutters the status bar and lock screen the iOS way:
 * hides carrier labels, the live network-speed readout, system status icons,
 * status-bar notification icons and the battery percentage label.
 * Hidden views remember their own visibility and come back when the setting is turned off.
 */
public final class StatusBarVisibilityHook {
    private static final Map<Integer, Boolean> CARRIER_IDS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> BATTERY_PERCENT_IDS = new ConcurrentHashMap<>();
    /** Views we forced to GONE -> the visibility their owner asked for. */
    private static final Map<View, Integer> HIDDEN =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** Thread-local guard for visibility changes this hook makes itself. */
    private static final ThreadLocal<Boolean> INTERNAL = new ThreadLocal<>();

    private StatusBarVisibilityHook() {}

    public static void install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.HIDE_NOTIFICATION_ICONS,
                StatusBarVisibilityHook::restoreHidden);
        Prefs.addFeatureListener(SettingsKeys.HIDE_NETSPEED,
                StatusBarVisibilityHook::restoreHidden);
        Prefs.addFeatureListener(SettingsKeys.HIDE_CARRIER,
                StatusBarVisibilityHook::restoreHidden);
        Prefs.addFeatureListener(SettingsKeys.STATUSBAR_BATTERY,
                StatusBarVisibilityHook::restoreHidden);
        Prefs.addFeatureListener(SettingsKeys.STATUSBAR_ICONS,
                StatusBarVisibilityHook::restoreHidden);
        Prefs.addFeatureListener(SettingsKeys.NOTIFICATION_CENTER,
                StatusBarVisibilityHook::restoreHidden);

        boolean visibility = Xp.findAndHookMethod(View.class, "setVisibility", int.class,
                new HookCallback() {
                    @Override
                    protected void before(HookParam p) {
                        if (Boolean.TRUE.equals(INTERNAL.get())) return;
                        if (!(p.thisObject instanceof View view)) return;
                        if (!(p.args[0] instanceof Integer requested)) return;
                        if (requested == View.GONE) {
                            // The owner wants it hidden itself; there is nothing to restore later.
                            HIDDEN.remove(view);
                            return;
                        }
                        if (!shouldHide(view)) return;
                        HIDDEN.put(view, requested);
                        p.args[0] = View.GONE;
                    }
                });

        boolean attached = Xp.findAndHookMethod(View.class, "onAttachedToWindow",
                new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (Boolean.TRUE.equals(INTERNAL.get())) return;
                        if (!(p.thisObject instanceof View view)) return;
                        StatusBarIconsHook.onAttach(view);
                        NotificationCenterHook.onAttach(view);
                        if (view.getVisibility() != View.GONE && shouldHide(view)) {
                            HIDDEN.put(view, view.getVisibility());
                            INTERNAL.set(Boolean.TRUE);
                            try {
                                view.setVisibility(View.GONE);
                            } finally {
                                INTERNAL.remove();
                            }
                        }
                    }
                });
        Xp.log("Visibility hooks: setVisibility=" + visibility + " attach=" + attached);
    }

    /**
     * Returns every hidden view to the visibility its owner last asked for. Main thread only.
     * ON-DEVICE CHECK: live restore of hidden views is not yet verified on a ColorOS 17 device.
     */
    private static void restoreHidden() {
        ArrayList<Map.Entry<View, Integer>> snapshot;
        synchronized (HIDDEN) {
            if (HIDDEN.isEmpty()) return;
            snapshot = new ArrayList<>(HIDDEN.entrySet());
        }
        INTERNAL.set(Boolean.TRUE);
        try {
            for (Map.Entry<View, Integer> entry : snapshot) {
                View view = entry.getKey();
                if (shouldHide(view)) {
                    // Re-apply after the feature was turned off and on again.
                    if (view.getVisibility() != View.GONE) {
                        HIDDEN.put(view, view.getVisibility());
                        view.setVisibility(View.GONE);
                    }
                    continue;
                }
                int original = entry.getValue();
                if (view.getVisibility() != original) view.setVisibility(original);
            }
        } finally {
            INTERNAL.remove();
        }
    }

    private static boolean shouldHide(View view) {
        String name = view.getClass().getName();
        if (name.endsWith("NotificationIconContainer")) {
            return Prefs.on(SettingsKeys.HIDE_NOTIFICATION_ICONS);
        }
        if (name.endsWith("NetworkSpeedView")) {
            return Prefs.on(SettingsKeys.HIDE_NETSPEED);
        }
        // iOS shows only cellular, Wi-Fi and battery. Hide vibrate, alarm, no-SIM and
        // other system status icons while the iOS status-bar icons are on.
        if (Prefs.on(SettingsKeys.STATUSBAR_ICONS)
                && (name.endsWith("StatIconView")
                || name.endsWith("OplusSingleBindableStatusBarComposeIconView")
                || name.endsWith("SingleBindableStatusBarIconView")
                || isShadeSystemIcon(view))) {
            return true;
        }
        // iOS 27 notification center: no settings bell, chevrons, section headings or
        // header status icons. Control center keeps its own header copy.
        if (Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
            String id = idName(view);
            if ("settings_button".equals(id) || "expand_button_pill".equals(id)
                    || "expand_button_icon".equals(id)) {
                return true;
            }
            if (("header_label".equals(id)
                    || "oplus_notification_expand_group_header".equals(id)
                    || "notification_text".equals(id))
                    && insideNotificationPanel(view)) {
                return true;
            }
        }
        // The iOS status bar shows only the battery glyph, not the percentage label beside it.
        if (Prefs.on(SettingsKeys.STATUSBAR_BATTERY) && isBatteryPercent(view)) return true;
        // Plain TextViews can still be carrier labels through ids like qs_carrier_text.
        return view instanceof TextView
                && Prefs.on(SettingsKeys.HIDE_CARRIER)
                && isCarrier(view);
    }

    private static boolean insideNotificationPanel(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent();
             p instanceof View parent && depth < 12; p = parent.getParent(), depth++) {
            String id = idName(parent);
            if ("notification_panel".equals(id) || "notification_stack_scroller".equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** True for the notification-center page header only, not the control-center header. */
    static boolean insideShadeHeader(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent();
             p instanceof View parent && depth < 8; p = parent.getParent(), depth++) {
            if ("simple_qs_container".equals(idName(parent))) return true;
        }
        return false;
    }

    /**
     * Hides ring-mode, alarm and other system icons inside the shade/control-center
     * status row. Wi-Fi, cellular and battery views are kept.
     */
    public static void sweepSystemIcons(View row) {
        if (!(Prefs.on(SettingsKeys.STATUSBAR_ICONS)
                || Prefs.on(SettingsKeys.NOTIFICATION_CENTER))
                || Boolean.TRUE.equals(INTERNAL.get()) || row == null) return;
        ArrayList<View> targets = new ArrayList<>();
        collectDescendants(row, targets, 0);
        INTERNAL.set(Boolean.TRUE);
        try {
            for (View view : targets) {
                if (view.getVisibility() == View.GONE) continue;
                if (shouldHide(view)) {
                    HIDDEN.put(view, view.getVisibility());
                    view.setVisibility(View.GONE);
                } else {
                    NotificationCenterHook.onSweepView(view);
                }
            }
        } catch (Throwable ignored) {
            // The row is being rebuilt; the next attach sweeps again.
        } finally {
            INTERNAL.remove();
        }
    }

    private static void collectDescendants(View view, ArrayList<View> out, int depth) {
        if (depth > 60) return;
        out.add(view);
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectDescendants(group.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static String idName(View view) {
        try {
            if (view.getId() != View.NO_ID) {
                return view.getResources().getResourceEntryName(view.getId());
            }
        } catch (Throwable ignored) {
            // Unknown resource.
        }
        return "";
    }

    /**
     * The shade and control-center header holds ring-mode icons as plain ImageViews in
     * the statusIcons row. Wi-Fi and cellular are custom views, so hiding only plain
     * ImageViews removes vibrate/silent/alarm without touching Wi-Fi or battery.
     */
    private static boolean isShadeSystemIcon(View view) {
        if (view.getClass().getName().contains("Compose")) return false;
        String own = view.getClass().getName();
        if (isConnectivityView(own)) return false;
        int depth = 0;
        for (android.view.ViewParent p = view.getParent();
             p instanceof View parent && depth < 8; p = parent.getParent(), depth++) {
            String parentClass = parent.getClass().getName();
            // Never touch anything inside the cellular, Wi-Fi or battery views.
            if (isConnectivityView(parentClass) || parentClass.endsWith("StatBatteryMeterView")) {
                return false;
            }
            if (parentClass.endsWith("StatusIconContainer")) return true;
            try {
                if (parent.getId() != View.NO_ID
                        && "statusIcons".equals(parent.getResources()
                        .getResourceEntryName(parent.getId()))) {
                    return true;
                }
            } catch (Throwable ignored) {
                // Not a resource id.
            }
        }
        return false;
    }

    private static boolean isConnectivityView(String className) {
        return className.contains("ModernStatusBarWifiView")
                || className.contains("ModernStatusBarMobileView");
    }

    private static boolean isBatteryPercent(View view) {
        int id = view.getId();
        if (id == View.NO_ID) return false;
        Boolean cached = BATTERY_PERCENT_IDS.get(id);
        if (cached == null) {
            boolean batteryPercent = false;
            try {
                String entry = view.getResources().getResourceEntryName(id);
                batteryPercent = "battery_percentage_view".equals(entry);
            } catch (Throwable ignored) {
                // Not a resource id, or not resolvable from this view.
            }
            BATTERY_PERCENT_IDS.put(id, batteryPercent);
            cached = batteryPercent;
        }
        return cached;
    }

    /** Carrier labels are TextViews identified by class name or a resource id containing "carrier". */
    private static boolean isCarrier(View view) {
        for (Class<?> type = view.getClass(); type != null && type != Object.class;
             type = type.getSuperclass()) {
            if (type.getName().endsWith("CarrierText")) return true;
        }
        int id = view.getId();
        if (id == View.NO_ID) return false;
        Boolean cached = CARRIER_IDS.get(id);
        if (cached == null) {
            boolean carrier = false;
            try {
                String entry = view.getResources().getResourceEntryName(id);
                carrier = entry != null && entry.contains("carrier");
            } catch (Throwable ignored) {
                // Not a resource id, or not resolvable from this view.
            }
            CARRIER_IDS.put(id, carrier);
            cached = carrier;
        }
        return cached;
    }
}
