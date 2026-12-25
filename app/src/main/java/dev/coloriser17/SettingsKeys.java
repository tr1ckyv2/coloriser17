package dev.coloriser17;

/** Preference keys shared by the settings app and the SystemUI hooks. */
public final class SettingsKeys {
    private SettingsKeys() {}

    public static final String PREFS = "coloriser17";
    public static final String MASTER = "master_enabled";

    // Settings app only
    public static final String LANGUAGE = "app_language";
    public static final String LANG_SYSTEM = "";
    public static final String LANG_EN = "en";
    public static final String LANG_ZH = "zh-CN";
    public static final String LANG_RU = "ru";
    public static final String LANG_TR = "tr";
    /** Language choices of the settings screen. Empty value means system default. */
    public static final String[] LANGUAGES = {
            LANG_SYSTEM, LANG_EN, LANG_ZH, LANG_RU, LANG_TR,
    };

    // Status bar
    public static final String STATUSBAR_CLOCK = "ios_statusbar_clock";
    public static final String STATUSBAR_BATTERY = "ios_statusbar_battery";
    public static final String STATUSBAR_ICONS = "ios_statusbar_icons";
    public static final String HIDE_CARRIER = "ios_hide_carrier";
    public static final String HIDE_NETSPEED = "ios_hide_netspeed";
    public static final String HIDE_NOTIFICATION_ICONS = "ios_hide_notification_icons";

    // Coloriser 17 preferences (SharedPreferences file "icons")
    public static final String IOS_PREFS = "icons";
    public static final String IOS_STYLE = "style";
    public static final String IOS_HIDE = "hide";
    public static final String IOS_LARGE = "large";
    public static final String IOS_APPLE_RAT = "apple_rat";
    public static final String IOS_APPLE_BATTERY = "apple_battery";
    public static final String IOS_ARROWS = "arrows";
    public static final String IOS_MERGE = "merge";
    public static final String IOS_INSIDE = "inside";
    public static final String IOS_AUTO_LOCATION = "clock_auto_location";
    public static final String IOS_GLYPHS = "clock_glyphs";
    public static final String IOS_ANIMATE = "clock_animate";
    public static final String IOS_CAPSULES = "clock_capsules";
    public static final String IOS_FOCUS = "clock_focus";
    public static final String IOS_HIDE_APPS = "clock_hide_apps";
    public static final String IOS_NOTIFICATION_SIZE = "notification_size";
    public static final String IOS_IMMERSIVE_NAV = "immersive_nav";
    public static final String IOS_RAT_WEIGHT_CUSTOM = "apple_rat_custom_weight";
    public static final String IOS_BAT_WEIGHT_CUSTOM = "apple_battery_custom_weight";
    public static final String IOS_RAT_WEIGHT = "apple_rat_weight";
    public static final String IOS_BAT_WEIGHT = "apple_battery_weight";
    public static final String IOS_NOTIFICATION_PERCENT = "notification_percent";
    public static final String IOS_HANDLE_LENGTH = "handle_length_dp";
    public static final String IOS_HANDLE_BOTTOM = "handle_bottom_tenths";
    public static final String IOS_CLOCK_SLOTS = "clock_slots_v2";
    public static final String IOS_CUSTOM_SYMBOL = "clock_custom";
    public static final String IOS_TUNE_PREFIX = "tune_";

    // Control center
    public static final String CC_RADIUS = "ios_cc_radius";
    public static final String CC_BLUE = "ios_cc_blue";
    public static final String CC_BLUR = "ios_cc_blur";
    public static final String CC_GLASS = "ios_cc_glass";

    // Notifications
    public static final String ROUND_CLEAR_ALL = "ios_round_clear_all";
    public static final String NOTIFICATION_CENTER = "ios_notification_center";

    // Lock screen
    public static final String LOCK_CLOCK_FONT = "ios_lock_clock_font";

    // Navigation
    public static final String HOME_INDICATOR = "ios_home_indicator";

    /** iOS system blue. */
    public static final int IOS_BLUE = 0xFF0A84FF;
    /** Corner radius used for control-center tiles and sliders. */
    public static final float CC_RADIUS_DP = 28f;
    /** Home indicator width on a typical 393dp-wide iPhone-like canvas. */
    public static final float HOME_INDICATOR_WIDTH_DP = 134f;
    /** Extra blur radius for the control-center backdrop. */
    public static final int CC_BLUR_RADIUS_DP = 120;

    /** Every feature toggle shown as a switch row. */
    public static final String[] FEATURES = {
            IOS_STYLE, IOS_HIDE, IOS_LARGE, IOS_APPLE_RAT, IOS_RAT_WEIGHT_CUSTOM,
            IOS_ARROWS, IOS_MERGE,
            IOS_INSIDE, IOS_APPLE_BATTERY, IOS_BAT_WEIGHT_CUSTOM,
            IOS_AUTO_LOCATION, IOS_GLYPHS, IOS_ANIMATE, IOS_CAPSULES, IOS_FOCUS,
            IOS_HIDE_APPS, IOS_NOTIFICATION_SIZE,
            IOS_IMMERSIVE_NAV,
    };

    /** Defaults follow Coloriser 17 Panel.kt: Apple font, charge inside, nav and clock extras are off. */
    public static boolean defaultValue(String key) {
        if (IOS_APPLE_RAT.equals(key) || IOS_APPLE_BATTERY.equals(key)
                || IOS_RAT_WEIGHT_CUSTOM.equals(key) || IOS_BAT_WEIGHT_CUSTOM.equals(key)
                || IOS_INSIDE.equals(key) || IOS_AUTO_LOCATION.equals(key)) {
            return IOS_AUTO_LOCATION.equals(key);
        }
        if (IOS_GLYPHS.equals(key) || IOS_ANIMATE.equals(key)) return true;
        if (IOS_CAPSULES.equals(key) || IOS_FOCUS.equals(key) || IOS_HIDE_APPS.equals(key)
                || IOS_NOTIFICATION_SIZE.equals(key) || IOS_IMMERSIVE_NAV.equals(key)) {
            return false;
        }
        return true;
    }
}
