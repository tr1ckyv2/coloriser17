package dev.coloriser17;

/** Settings rows ported from Coloriser 17 Panel.kt. Every switch key lives in the icons prefs. */
public final class FeatureCatalog {
    private FeatureCatalog() {}

    public static final class Feature {
        public final String icon;
        public final int titleRes;
        public final int subtitleRes;
        public final String key;

        public Feature(String icon, int titleRes, int subtitleRes, String key) {
            this.icon = icon;
            this.titleRes = titleRes;
            this.subtitleRes = subtitleRes;
            this.key = key;
        }
    }

    public static final class Section {
        public final int headerRes;
        public final Feature[] features;

        public Section(int headerRes, Feature[] features) {
            this.headerRes = headerRes;
            this.features = features;
        }
    }

    public static Section[] sections() {
        return new Section[]{
                new Section(R.string.section_statusbar, new Feature[]{
                        new Feature("\uD83D\uDCF6", R.string.f_style_title,
                                R.string.f_style_subtitle, SettingsKeys.IOS_STYLE),
                        new Feature("\uD83D\uDD24", R.string.f_ios_hide_title,
                                R.string.f_ios_hide_subtitle, SettingsKeys.IOS_HIDE),
                        new Feature("\uD83D\uDCF4", R.string.f_large_title,
                                R.string.f_large_subtitle, SettingsKeys.IOS_LARGE),
                        new Feature("\uD83D\uDD24", R.string.f_apple_rat_title,
                                R.string.f_apple_rat_subtitle, SettingsKeys.IOS_APPLE_RAT),
                        new Feature("\u2699", R.string.f_rat_weight_title,
                                R.string.f_rat_weight_subtitle, SettingsKeys.IOS_RAT_WEIGHT_CUSTOM),
                        new Feature("\u21C4", R.string.f_arrows_title,
                                R.string.f_arrows_subtitle, SettingsKeys.IOS_ARROWS),
                        new Feature("\uD83D\uDD12", R.string.f_vpn_title,
                                R.string.f_vpn_subtitle, SettingsKeys.IOS_MERGE),
                }),
                new Section(R.string.section_battery, new Feature[]{
                        new Feature("\u26A1", R.string.f_inside_title,
                                R.string.f_inside_subtitle, SettingsKeys.IOS_INSIDE),
                        new Feature("\uD83D\uDD0B", R.string.f_apple_bat_title,
                                R.string.f_apple_bat_subtitle, SettingsKeys.IOS_APPLE_BATTERY),
                        new Feature("\u2699", R.string.f_bat_weight_title,
                                R.string.f_bat_weight_subtitle, SettingsKeys.IOS_BAT_WEIGHT_CUSTOM),
                }),
                new Section(R.string.section_clock_icons, new Feature[]{
                        new Feature("\uD83D\uDCCD", R.string.f_auto_loc_title,
                                R.string.f_auto_loc_subtitle, SettingsKeys.IOS_AUTO_LOCATION),
                        new Feature("\uD83C\uDF19", R.string.f_focus_title,
                                R.string.f_focus_subtitle, SettingsKeys.IOS_FOCUS),
                        new Feature("\u2728", R.string.f_glyphs_title,
                                R.string.f_glyphs_subtitle, SettingsKeys.IOS_GLYPHS),
                        new Feature("\uD83D\uDD04", R.string.f_animate_title,
                                R.string.f_animate_subtitle, SettingsKeys.IOS_ANIMATE),
                        new Feature("\uD83D\uDD34", R.string.f_capsules_title,
                                R.string.f_capsules_subtitle, SettingsKeys.IOS_CAPSULES),
                }),
                new Section(R.string.section_notifications, new Feature[]{
                        new Feature("\uD83D\uDD15", R.string.f_hide_apps_title,
                                R.string.f_hide_apps_subtitle, SettingsKeys.IOS_HIDE_APPS),
                        new Feature("\uD83D\uDCD0", R.string.f_notif_size_title,
                                R.string.f_notif_size_subtitle, SettingsKeys.IOS_NOTIFICATION_SIZE),
                }),
                new Section(R.string.section_navigation, new Feature[]{
                        new Feature("\uD83D\uDD14", R.string.f_ios_nav_title,
                                R.string.f_ios_nav_subtitle, SettingsKeys.IOS_IMMERSIVE_NAV),
                }),
        };
    }

    /** True when the feature key lives in the Coloriser 17 preferences file. */
    public static boolean isIosKey(String key) {
        for (String feature : SettingsKeys.FEATURES) {
            if (feature.equals(key)) return true;
        }
        return false;
    }
}
