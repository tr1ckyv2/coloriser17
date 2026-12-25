package dev.coloriser17;

/** Slider and choice metadata ported from Coloriser 17 Tuning.java, Panel.kt and Protocol.java. */
public final class IosCatalog {
    private IosCatalog() {}

    public static final class Slider {
        public final String key;
        public final int titleRes;
        public final int min;
        public final int max;
        public final int step;
        public final int initial;
        /** 0 = plain number, 1 = tenths of dp, 2 = percent, 3 = dp. */
        public final int format;

        public Slider(String key, int titleRes, int min, int max, int step, int initial,
                      int format) {
            this.key = key;
            this.titleRes = titleRes;
            this.min = min;
            this.max = max;
            this.step = step;
            this.initial = initial;
            this.format = format;
        }

        public String display(int value) {
            switch (format) {
                case 1: return String.format(java.util.Locale.ROOT, "%.1f dp", value / 10f);
                case 2: return value + "%";
                case 3: return value + " dp";
                default: return Integer.toString(value);
            }
        }
    }

    public static final class Choice {
        public final String value;
        public final int titleRes;

        public Choice(String value, int titleRes) {
            this.value = value;
            this.titleRes = titleRes;
        }
    }

    public static final Slider[] layoutSliders() {
        return new Slider[]{
                new Slider("tune_SIZE", R.string.t_size, 0, 300, 10, 0, 1),
                new Slider("tune_WEIGHT", R.string.t_weight, 0, 900, 100, 0, 0),
                new Slider("tune_TOP", R.string.t_top, 0, 300, 10, 0, 1),
                new Slider("tune_BOTTOM", R.string.t_bottom, 0, 300, 10, 0, 1),
                new Slider("tune_LEFT", R.string.t_left, 0, 300, 10, 0, 1),
                new Slider("tune_RIGHT", R.string.t_right, 0, 300, 10, 0, 1),
                new Slider("tune_ALL", R.string.t_all, 70, 130, 5, 100, 2),
                new Slider("tune_SIGNAL", R.string.t_signal, 70, 130, 5, 100, 2),
                new Slider("tune_RAT", R.string.t_rat, 70, 130, 5, 100, 2),
                new Slider("tune_WIFI", R.string.t_wifi, 70, 130, 5, 100, 2),
                new Slider("tune_BATTERY", R.string.t_battery, 70, 130, 5, 100, 2),
                new Slider("tune_SIGNAL_WIFI", R.string.t_sig_wifi, -30, 100, 5, 0, 1),
                new Slider("tune_WIFI_BATTERY", R.string.t_wifi_bat, -30, 100, 5, 0, 1),
                new Slider("tune_SIGNAL_RAT", R.string.t_sig_rat, -30, 100, 5, 0, 1),
                new Slider("tune_RAT_BATTERY", R.string.t_rat_bat, -30, 100, 5, 0, 1),
                new Slider("tune_ICON_TOP", R.string.t_icon_top, 0, 100, 5, 0, 1),
                new Slider("tune_ICON_BOTTOM", R.string.t_icon_bottom, 0, 100, 5, 0, 1),
                new Slider("tune_ICON_LEFT", R.string.t_icon_left, 0, 100, 5, 0, 1),
                new Slider("tune_ICON_RIGHT", R.string.t_icon_right, 0, 300, 5, 0, 1),
        };
    }

    public static Slider ratWeightSlider() {
        return new Slider(SettingsKeys.IOS_RAT_WEIGHT, R.string.t_rat_weight,
                100, 900, 5, 400, 0);
    }

    public static Slider batteryWeightSlider() {
        return new Slider(SettingsKeys.IOS_BAT_WEIGHT, R.string.t_bat_weight,
                100, 900, 5, 400, 0);
    }

    public static Slider notificationPercentSlider() {
        return new Slider(SettingsKeys.IOS_NOTIFICATION_PERCENT,
                R.string.t_notif_percent, 70, 130, 1, 100, 2);
    }

    public static Slider handleLengthSlider() {
        return new Slider(SettingsKeys.IOS_HANDLE_LENGTH, R.string.t_handle_len,
                40, 200, 1, 92, 3);
    }

    public static Slider handleBottomSlider() {
        return new Slider(SettingsKeys.IOS_HANDLE_BOTTOM, R.string.t_handle_bottom,
                0, 120, 1, 22, 1);
    }

    /** Clock-side status slots (without location, which has its own switch). */
    public static final class Slot {
        public final int bit;
        public final int titleRes;

        Slot(int bit, int titleRes) {
            this.bit = bit;
            this.titleRes = titleRes;
        }
    }

    public static final Slot[] clockSlots() {
        return new Slot[]{
                new Slot(1, R.string.slot_zen),
                new Slot(2, R.string.slot_silent),
                new Slot(4, R.string.slot_vibrate),
                new Slot(8, R.string.slot_alarm),
                new Slot(16, R.string.slot_headset),
                new Slot(32, R.string.slot_nfc),
                new Slot(64, R.string.slot_bluetooth),
        };
    }

    public static final Choice[] customSymbols() {
        return new Choice[]{
                new Choice("NONE", R.string.sym_none),
                new Choice("HEART", R.string.sym_heart),
                new Choice("STAR", R.string.sym_star),
                new Choice("PERSON", R.string.sym_person),
                new Choice("WORK", R.string.sym_work),
                new Choice("BED", R.string.sym_bed),
                new Choice("CAR", R.string.sym_car),
                new Choice("GAME", R.string.sym_game),
                new Choice("PLANE", R.string.sym_plane),
        };
    }

    public static String symbolTitle(android.content.Context context, String value) {
        for (Choice choice : customSymbols()) {
            if (choice.value.equals(value)) return context.getString(choice.titleRes);
        }
        return context.getString(R.string.sym_none);
    }

    public static String label(android.content.Context context, Slider slider, int value) {
        return slider.display(value);
    }
}
