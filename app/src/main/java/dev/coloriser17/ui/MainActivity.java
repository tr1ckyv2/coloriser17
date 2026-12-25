package dev.coloriser17.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.coloriser17.FeatureCatalog;
import dev.coloriser17.IosCatalog;
import dev.coloriser17.PrefsProvider;
import dev.coloriser17.R;
import dev.coloriser17.SettingsKeys;

/** Settings screen ported from Coloriser 17 Panel.kt. All controls write the "icons" preferences. */
public final class MainActivity extends Activity {
    private static final class Row {
        final View root;
        final Switch toggle;

        Row(View root, Switch toggle) {
            this.root = root;
            this.toggle = toggle;
        }
    }

    private static final int[] LANGUAGE_LABELS = {
            R.string.language_system,
            R.string.language_en,
            R.string.language_zh,
            R.string.language_ru,
            R.string.language_tr,
    };

    private final List<Row> rows = new ArrayList<>();
    private SharedPreferences prefs;
    private SharedPreferences iosPrefs;
    private LayoutInflater inflater;
    private LinearLayout content;

    /** Applies the saved app language before the views are inflated. */
    @Override
    protected void attachBaseContext(Context newBase) {
        SharedPreferences basePrefs = newBase.getSharedPreferences(
                SettingsKeys.PREFS, Context.MODE_PRIVATE);
        String choice = basePrefs.getString(SettingsKeys.LANGUAGE, SettingsKeys.LANG_SYSTEM);
        Locale locale = resolveLocale(newBase, choice);
        Configuration config = new Configuration(newBase.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        super.attachBaseContext(newBase.createConfigurationContext(config));
    }

    /**
     * Saved choice wins. System default follows zh, ru and tr and falls back to English
     * for every other phone language.
     */
    static Locale resolveLocale(Context context, String choice) {
        if (choice != null && !choice.isEmpty()) {
            return Locale.forLanguageTag(choice);
        }
        String system = context.getResources().getConfiguration()
                .getLocales().get(0).getLanguage();
        if ("zh".equals(system)) return Locale.forLanguageTag("zh-CN");
        if ("ru".equals(system)) return Locale.forLanguageTag("ru");
        if ("tr".equals(system)) return Locale.forLanguageTag("tr");
        return Locale.US;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences(SettingsKeys.PREFS, MODE_PRIVATE);
        iosPrefs = getSharedPreferences(SettingsKeys.IOS_PREFS, MODE_PRIVATE);
        ensureIosDefaults();

        ScrollView scroll = findViewById(R.id.scroll);
        content = findViewById(R.id.content);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });
        inflater = LayoutInflater.from(this);

        addHero(content);
        addLanguage(content);
        addMaster(content);
        for (FeatureCatalog.Section section : FeatureCatalog.sections()) {
            addSection(section);
            if (section.headerRes == R.string.section_statusbar) {
                addSliderCard(IosCatalog.ratWeightSlider());
            } else if (section.headerRes == R.string.section_battery) {
                addSliderCard(IosCatalog.batteryWeightSlider());
            } else if (section.headerRes == R.string.section_clock_icons) {
                addClockSlots();
            } else if (section.headerRes == R.string.section_notifications) {
                addSliderCard(IosCatalog.notificationPercentSlider());
            } else if (section.headerRes == R.string.section_navigation) {
                addNavigationControls();
            }
        }
        addLayoutSection();
        addFooter(content);
        updateRowsEnabled(prefs.getBoolean(SettingsKeys.MASTER, true));
    }

    private void addHero(LinearLayout content) {
        TextView kicker = new TextView(this);
        kicker.setText(R.string.hero_kicker);
        kicker.setTextColor(getColor(R.color.ios_blue));
        kicker.setTextSize(12f);
        kicker.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        kicker.setLetterSpacing(0.08f);
        content.addView(kicker, matchWrap(0));

        TextView title = new TextView(this);
        title.setText(R.string.hero_title);
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(34f);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        LinearLayout.LayoutParams titleParams = matchWrap(0);
        titleParams.topMargin = dp(2);
        content.addView(title, titleParams);

        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.hero_subtitle);
        subtitle.setTextColor(getColor(R.color.text_secondary));
        subtitle.setTextSize(14f);
        subtitle.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams subtitleParams = matchWrap(0);
        subtitleParams.topMargin = dp(4);
        subtitleParams.bottomMargin = dp(24);
        content.addView(subtitle, subtitleParams);
    }

    private void addLanguage(LinearLayout content) {
        View card = inflater.inflate(R.layout.item_choice, content, false);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClipToOutline(true);
        bind(card, "\uD83C\uDF10", R.string.language_title, R.string.language_subtitle);
        TextView value = card.findViewById(R.id.value);
        bindLanguageValue(value);
        card.setOnClickListener(v -> showLanguageDialog());
        LinearLayout.LayoutParams params = matchWrap(0);
        params.bottomMargin = dp(12);
        content.addView(card, params);
    }

    private void bindLanguageValue(TextView value) {
        String current = prefs.getString(SettingsKeys.LANGUAGE, SettingsKeys.LANG_SYSTEM);
        int label = LANGUAGE_LABELS[0];
        for (int i = 0; i < SettingsKeys.LANGUAGES.length; i++) {
            if (SettingsKeys.LANGUAGES[i].equals(current)) {
                label = LANGUAGE_LABELS[i];
                break;
            }
        }
        value.setText(label);
    }

    private void showLanguageDialog() {
        String current = prefs.getString(SettingsKeys.LANGUAGE, SettingsKeys.LANG_SYSTEM);
        int checked = 0;
        String[] labels = new String[SettingsKeys.LANGUAGES.length];
        for (int i = 0; i < SettingsKeys.LANGUAGES.length; i++) {
            labels[i] = getString(LANGUAGE_LABELS[i]);
            if (SettingsKeys.LANGUAGES[i].equals(current)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.language_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    prefs.edit().putString(SettingsKeys.LANGUAGE,
                            SettingsKeys.LANGUAGES[which]).apply();
                    notifyPrefsChanged();
                    dialog.dismiss();
                    recreate();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void addMaster(LinearLayout content) {
        View card = inflater.inflate(R.layout.item_switch, content, false);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClipToOutline(true);
        bind(card, "\uD83D\uDCF1", R.string.master_title, R.string.master_subtitle);
        Switch toggle = card.findViewById(R.id.switch_button);
        toggle.setChecked(prefs.getBoolean(SettingsKeys.MASTER, true));
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(SettingsKeys.MASTER, isChecked).apply();
            applyMasterToIos(isChecked);
            notifyPrefsChanged();
            updateRowsEnabled(isChecked);
        });
        content.addView(card);
    }

    private void addHeader(int titleRes) {
        TextView header = (TextView) inflater.inflate(R.layout.item_header, content, false);
        header.setText(titleRes);
        content.addView(header);
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClipToOutline(true);
        content.addView(card, matchWrap(0));
        return card;
    }

    private void addDivider(LinearLayout card) {
        card.addView(inflater.inflate(R.layout.item_divider, card, false));
    }

    private void addSection(FeatureCatalog.Section section) {
        addHeader(section.headerRes);
        LinearLayout card = newCard();
        for (int i = 0; i < section.features.length; i++) {
            FeatureCatalog.Feature feature = section.features[i];
            if (i > 0) addDivider(card);
            View row = inflater.inflate(R.layout.item_switch, card, false);
            bind(row, feature.icon, feature.titleRes, feature.subtitleRes);
            Switch toggle = row.findViewById(R.id.switch_button);
            toggle.setChecked(iosPrefs.getBoolean(feature.key,
                    SettingsKeys.defaultValue(feature.key)));
            toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                iosPrefs.edit().putBoolean(feature.key, isChecked).apply();
                notifyPrefsChanged();
            });
            card.addView(row);
            rows.add(new Row(row, toggle));
        }
    }

    private void addSliderCard(IosCatalog.Slider... sliders) {
        LinearLayout card = newCard();
        for (int i = 0; i < sliders.length; i++) {
            if (i > 0) addDivider(card);
            card.addView(buildSlider(sliders[i]));
        }
    }

    private View buildSlider(IosCatalog.Slider slider) {
        View row = inflater.inflate(R.layout.item_slider, content, false);
        TextView title = row.findViewById(R.id.slider_title);
        TextView value = row.findViewById(R.id.slider_value);
        SeekBar bar = row.findViewById(R.id.slider_bar);
        title.setText(slider.titleRes);
        int current = iosPrefs.getInt(slider.key, slider.initial);
        int clamped = Math.max(slider.min, Math.min(slider.max, current));
        int steps = Math.max(1, (slider.max - slider.min) / slider.step);
        bar.setMax(steps);
        bar.setProgress((clamped - slider.min) / slider.step);
        value.setText(slider.display(clamped));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = slider.min + progress * slider.step;
                value.setText(slider.display(v));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int v = slider.min + seekBar.getProgress() * slider.step;
                iosPrefs.edit().putInt(slider.key, v).apply();
                notifyPrefsChanged();
            }
        });
        return row;
    }

    private void addClockSlots() {
        addHeader(R.string.section_clock_slots);
        LinearLayout card = newCard();
        int mask = iosPrefs.getInt(SettingsKeys.IOS_CLOCK_SLOTS, 0);
        IosCatalog.Slot[] slots = IosCatalog.clockSlots();
        for (int i = 0; i < slots.length; i++) {
            IosCatalog.Slot slot = slots[i];
            if (i > 0) addDivider(card);
            View row = inflater.inflate(R.layout.item_switch, card, false);
            ((TextView) row.findViewById(R.id.icon)).setText("\u2022");
            ((TextView) row.findViewById(R.id.title)).setText(slot.titleRes);
            Switch toggle = row.findViewById(R.id.switch_button);
            toggle.setChecked((mask & slot.bit) != 0);
            toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                int currentMask = iosPrefs.getInt(SettingsKeys.IOS_CLOCK_SLOTS, 0);
                int next = isChecked ? (currentMask | slot.bit) : (currentMask & ~slot.bit);
                iosPrefs.edit().putInt(SettingsKeys.IOS_CLOCK_SLOTS, next).apply();
                notifyPrefsChanged();
            });
            card.addView(row);
            rows.add(new Row(row, toggle));
        }
        addDivider(card);
        View choice = inflater.inflate(R.layout.item_choice, card, false);
        bind(choice, "\u2B50", R.string.row_custom_title, R.string.row_custom_sub);
        TextView value = choice.findViewById(R.id.value);
        String current = iosPrefs.getString(SettingsKeys.IOS_CUSTOM_SYMBOL, "NONE");
        value.setText(IosCatalog.symbolTitle(this, current));
        choice.setOnClickListener(v -> showCustomSymbolDialog(value));
        card.addView(choice);
    }

    private void showCustomSymbolDialog(TextView valueView) {
        IosCatalog.Choice[] choices = IosCatalog.customSymbols();
        String current = iosPrefs.getString(SettingsKeys.IOS_CUSTOM_SYMBOL, "NONE");
        int checked = 0;
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) {
            labels[i] = getString(choices[i].titleRes);
            if (choices[i].value.equals(current)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.row_custom_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    iosPrefs.edit().putString(SettingsKeys.IOS_CUSTOM_SYMBOL,
                            choices[which].value).apply();
                    valueView.setText(labels[which]);
                    notifyPrefsChanged();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void addNavigationControls() {
        LinearLayout card = newCard();
        addSliderRow(card, IosCatalog.handleLengthSlider(), true);
        addSliderRow(card, IosCatalog.handleBottomSlider(), false);
        addDivider(card);
        View reset = inflater.inflate(R.layout.item_choice, card, false);
        bind(reset, "\u21BA", R.string.row_reset_nav_title, R.string.row_reset_nav_sub);
        reset.findViewById(R.id.value).setVisibility(View.GONE);
        reset.findViewById(R.id.chevron).setVisibility(View.GONE);
        reset.setOnClickListener(v -> {
            iosPrefs.edit()
                    .remove(SettingsKeys.IOS_HANDLE_LENGTH)
                    .remove(SettingsKeys.IOS_HANDLE_BOTTOM)
                    .apply();
            notifyPrefsChanged();
            recreate();
        });
        card.addView(reset);
    }

    private void addSliderRow(LinearLayout card, IosCatalog.Slider slider, boolean divider) {
        if (divider) addDivider(card);
        card.addView(buildSlider(slider));
    }

    private void addLayoutSection() {
        addHeader(R.string.section_layout);
        LinearLayout card = newCard();
        IosCatalog.Slider[] sliders = IosCatalog.layoutSliders();
        for (int i = 0; i < sliders.length; i++) {
            if (i > 0) addDivider(card);
            card.addView(buildSlider(sliders[i]));
        }
    }

    private void addFooter(LinearLayout content) {
        TextView note = new TextView(this);
        note.setText(R.string.apply_note);
        note.setTextColor(getColor(R.color.text_secondary));
        note.setTextSize(12f);
        note.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams noteParams = matchWrap(0);
        noteParams.topMargin = dp(18);
        noteParams.leftMargin = dp(6);
        noteParams.rightMargin = dp(6);
        content.addView(note, noteParams);

        TextView footer = new TextView(this);
        footer.setText(R.string.footer);
        footer.setTextColor(getColor(R.color.text_secondary));
        footer.setTextSize(11f);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(0f, 1.25f);
        LinearLayout.LayoutParams footerParams = matchWrap(0);
        footerParams.topMargin = dp(28);
        content.addView(footer, footerParams);
    }

    private void bind(View row, String icon, int titleRes, int subtitleRes) {
        ((TextView) row.findViewById(R.id.icon)).setText(icon);
        ((TextView) row.findViewById(R.id.title)).setText(titleRes);
        ((TextView) row.findViewById(R.id.subtitle)).setText(subtitleRes);
    }

    private void updateRowsEnabled(boolean enabled) {
        for (Row row : rows) {
            row.toggle.setEnabled(enabled);
            row.root.setAlpha(enabled ? 1f : 0.45f);
        }
    }

    /** Creates the Coloriser 17 preference file on first launch and fills the defaults. */
    private void ensureIosDefaults() {
        if (iosPrefs.contains(SettingsKeys.IOS_STYLE)) return;
        SharedPreferences.Editor edit = iosPrefs.edit();
        for (String key : SettingsKeys.FEATURES) {
            edit.putBoolean(key, SettingsKeys.defaultValue(key));
        }
        edit.putInt(SettingsKeys.IOS_HANDLE_LENGTH, 92)
                .putInt(SettingsKeys.IOS_HANDLE_BOTTOM, 22)
                .putInt(SettingsKeys.IOS_NOTIFICATION_PERCENT, 100)
                .putInt(SettingsKeys.IOS_RAT_WEIGHT, 400)
                .putInt(SettingsKeys.IOS_BAT_WEIGHT, 400)
                .putInt(SettingsKeys.IOS_CLOCK_SLOTS, 0)
                .putString(SettingsKeys.IOS_CUSTOM_SYMBOL, "NONE");
        for (IosCatalog.Slider slider : IosCatalog.layoutSliders()) {
            edit.putInt(slider.key, slider.initial);
        }
        edit.apply();
    }

    /** The master switch pauses the main Coloriser 17 status-bar features. */
    private void applyMasterToIos(boolean enabled) {
        iosPrefs.edit()
                .putBoolean(SettingsKeys.IOS_STYLE, enabled)
                .putBoolean(SettingsKeys.IOS_HIDE, enabled)
                .putBoolean(SettingsKeys.IOS_LARGE, enabled)
                .putBoolean(SettingsKeys.IOS_ARROWS, enabled)
                .putBoolean(SettingsKeys.IOS_MERGE, enabled)
                .apply();
    }

    private void notifyPrefsChanged() {
        try {
            ContentResolver resolver = getContentResolver();
            resolver.notifyChange(PrefsProvider.CONTENT_URI, null);
        } catch (Throwable ignored) {
            // The SystemUI poll still picks up the change.
        }
    }

    private LinearLayout.LayoutParams matchWrap(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = topMargin;
        return params;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
