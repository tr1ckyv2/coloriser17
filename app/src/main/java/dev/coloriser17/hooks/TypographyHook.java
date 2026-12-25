package dev.coloriser17.hooks;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Spanned;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import dev.coloriser17.IosText;
import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * iOS-style clock typography and 24-hour time formatting.
 * Only TextViews whose class belongs to a ColorOS status-bar or lock-screen clock are touched.
 */
public final class TypographyHook {
    private static final int STATUS = 1;
    private static final int LOCK = 2;
    // iOS 27 notification center text roles.
    private static final int SHADE_DATE = 1 << 4;
    private static final int SHADE_CLOCK = 1 << 5;
    private static final int SHADE_TITLE = 1 << 6;
    private static final int SHADE_BODY = 1 << 7;
    private static final int SHADE_TIME = 1 << 8;
    private static final int SHADE_SECTION = 1 << 9;

    private static final Set<String> STATUS_CLOCKS = new HashSet<>(Arrays.asList(
            "com.oplus.systemui.statusbar.widget.StatClock",
            "com.oplus.systemui.statusbar.widget.OplusKeyguardStatusBarClock",
            "com.oplus.systemui.qs.widget.OplusQSClock"));

    private static final Set<String> LOCK_CLOCKS = new HashSet<>(Arrays.asList(
            "com.oplus.keyguard.clock.base.ui.view.ClockTimeView",
            "com.oplus.keyguard.clock.digital.ui.view.ClockTimeView",
            "com.oplus.keyguard.clock.base.widget.CustomizedTextView",
            "com.oplus.keyguard.clock.digital.widget.MyCustomizedTextView"));

    /** Class -> STATUS/LOCK bit mask; cached because TextView.onMeasure runs for every text view. */
    private static final Map<Class<?>, Integer> KINDS = new ConcurrentHashMap<>();
    private static final WeakHashMap<TextView, Saved> SAVED = new WeakHashMap<>();
    private static final Typeface STATUS_FONT = Typeface.create(
            Typeface.create("sans-serif", Typeface.NORMAL), 600, false);
    private static final Typeface LOCK_FONT = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface SEMIBOLD_FONT = Typeface.create(
            Typeface.create("sans-serif", Typeface.NORMAL), 600, false);
    private static final Typeface REGULAR_FONT = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Map<TextView, Integer> SHADE_KINDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, ShadeSaved> SHADE_SAVED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private TypographyHook() {}

    private static final class Saved {
        Typeface originalFont;
        float originalSpacing;
        Typeface appliedFont;
        float appliedSpacing;
        boolean applied;
    }

    private static final class ShadeSaved {
        int kind;
        Typeface font;
        float textSize;
        float spacing;
        int color;
        boolean applied;
        boolean geomSaved;
        int gravity;
        int lpWidth;
    }

    public static void install(ClassLoader loader) {
        boolean measure = Xp.findAndHookMethod(TextView.class, "onMeasure", int.class, int.class,
                new HookCallback() {
                    @Override
                    protected void before(HookParam p) {
                        if (!(p.thisObject instanceof TextView view)) return;
                        apply(view);
                        applyShade(view);
                    }
                });
        HookCallback textCallback = new HookCallback() {
            @Override
            protected void before(HookParam p) {
                if (!(p.thisObject instanceof TextView view)) return;
                if (p.args == null || p.args.length == 0 || !(p.args[0] instanceof CharSequence text)) return;
                if ((kindOf(view) & STATUS) != 0 && Prefs.on(SettingsKeys.STATUSBAR_CLOCK)) {
                    String formatted = IosText.formatClock(text);
                    if (formatted != null && !formatted.contentEquals(text)) p.args[0] = formatted;
                }
                apply(view);
                if (Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
                    int shade = shadeKind(view);
                    if (shade == SHADE_DATE) {
                        String date = formatIosDate();
                        if (date != null) p.args[0] = date;
                    } else if (shade == SHADE_CLOCK) {
                        // Drop the native coloured spans so the whole clock uses one iOS colour.
                        String clock = IosText.formatClock(text.toString());
                        if (clock != null) p.args[0] = clock;
                    } else if (shade == SHADE_SECTION && text instanceof Spanned) {
                        // Section headers carry native size and colour spans; use our style.
                        p.args[0] = text.toString();
                    }
                    if (shade != 0) {
                        applyShadeStyle(view, shade);
                        NotificationCenterHook.onTextMeasured(view);
                    }
                } else {
                    restoreShade(view);
                }
            }
        };
        boolean twoArg = Xp.findAndHookMethod(TextView.class, "setText", CharSequence.class,
                TextView.BufferType.class, textCallback);
        boolean oneArg = Xp.findAndHookMethod(TextView.class, "setText", CharSequence.class, textCallback);
        Prefs.addFeatureListener(SettingsKeys.NOTIFICATION_CENTER,
                TypographyHook::onNotificationCenterChanged);
        Xp.log("Typography hooks: measure=" + measure + " setText=" + (twoArg || oneArg));
    }

    /** True when the iOS 27 shade typography is already applied to this text view. */
    public static boolean isStyled(TextView view) {
        ShadeSaved saved = SHADE_SAVED.get(view);
        return saved != null && saved.applied;
    }

    /** Re-applies the iOS typography or puts the native one back when the feature toggles. */
    private static void onNotificationCenterChanged() {
        boolean enabled = Prefs.on(SettingsKeys.NOTIFICATION_CENTER);
        java.util.ArrayList<TextView> views;
        synchronized (SHADE_SAVED) {
            views = new java.util.ArrayList<>(SHADE_SAVED.keySet());
        }
        for (TextView view : views) {
            try {
                if (enabled) styleShade(view);
                else restoreShade(view);
            } catch (Throwable ignored) {
                // View was detached.
            }
        }
    }

    /** Styles one shade text view (date, clock, notification title/body/time, section) if it matches. */
    public static void styleShade(TextView view) {
        if (!Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) return;
        int kind = shadeKind(view);
        if (kind == 0) return;
        if (kind == SHADE_DATE) {
            String date = formatIosDate();
            if (date != null && !date.contentEquals(view.getText())) view.setText(date);
        } else if (kind == SHADE_CLOCK) {
            String clock = IosText.formatClock(view.getText() == null ? "" : view.getText().toString());
            if (clock != null && !clock.contentEquals(view.getText())) view.setText(clock);
        }
        applyShadeStyle(view, kind);
    }

    private static void apply(TextView view) {
        int kind = kindOf(view);
        if (kind == 0) return;
        boolean statusClock = (kind & STATUS) != 0 && Prefs.on(SettingsKeys.STATUSBAR_CLOCK);
        boolean lockClock = (kind & LOCK) != 0 && Prefs.on(SettingsKeys.LOCK_CLOCK_FONT);
        if (!statusClock && !lockClock) {
            restore(view);
            return;
        }

        Typeface target = lockClock ? LOCK_FONT : STATUS_FONT;
        float spacing = lockClock ? -0.03f : -0.02f;

        Saved saved = SAVED.get(view);
        if (saved == null) {
            saved = new Saved();
            saved.originalFont = view.getTypeface();
            saved.originalSpacing = view.getLetterSpacing();
            SAVED.put(view, saved);
        }
        if (view.getTypeface() != target) view.setTypeface(target);
        if (Math.abs(view.getLetterSpacing() - spacing) > 0.0001f) view.setLetterSpacing(spacing);
        saved.applied = true;
        saved.appliedFont = target;
        saved.appliedSpacing = spacing;
    }

    /** ON-DEVICE CHECK: live clock-font restore on the next measure/setText is not yet verified on a ColorOS 17 device. */
    private static void restore(TextView view) {
        Saved saved = SAVED.get(view);
        if (saved == null || !saved.applied) return;
        if (view.getTypeface() == saved.appliedFont && saved.originalFont != null) {
            view.setTypeface(saved.originalFont);
        }
        if (Math.abs(view.getLetterSpacing() - saved.appliedSpacing) <= 0.0001f) {
            view.setLetterSpacing(saved.originalSpacing);
        }
        saved.applied = false;
    }

    // ------------------------------------------------------------------ iOS 27 notification center

    private static void applyShade(TextView view) {
        int shade = Prefs.on(SettingsKeys.NOTIFICATION_CENTER) ? shadeKind(view) : 0;
        if (shade != 0) {
            applyShadeStyle(view, shade);
            NotificationCenterHook.onTextMeasured(view);
        } else {
            restoreShade(view);
        }
    }

    private static void applyShadeStyle(TextView view, int kind) {
        ShadeSaved saved = SHADE_SAVED.get(view);
        if (saved == null) {
            saved = new ShadeSaved();
            saved.kind = kind;
            saved.font = view.getTypeface();
            saved.textSize = view.getTextSize();
            saved.spacing = view.getLetterSpacing();
            saved.color = view.getCurrentTextColor();
            SHADE_SAVED.put(view, saved);
        }
        if (kind == SHADE_SECTION && view.getText() instanceof Spanned) {
            // Some headers are set before hooks run; drop spans here so our style can apply.
            view.setText(view.getText().toString());
        }
        Typeface font;
        float spacing = Float.NaN;
        float sizeSp = -1f;
        if (kind == SHADE_DATE) {
            font = SEMIBOLD_FONT;
            spacing = -0.01f;
            sizeSp = 15f;
        } else if (kind == SHADE_CLOCK) {
            font = SEMIBOLD_FONT;
            spacing = -0.03f;
            // ColourOS centres and scales its own clock; we keep its view and animation
            // and let GlassClockHook replace only the drawing.
            if (!saved.geomSaved) {
                saved.gravity = view.getGravity();
                ViewGroup.LayoutParams original = view.getLayoutParams();
                saved.lpWidth = original == null ? Integer.MIN_VALUE : original.width;
                saved.geomSaved = true;
            }
            if (view.getGravity() != Gravity.CENTER) view.setGravity(Gravity.CENTER);
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null && lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                view.setLayoutParams(lp);
            }
        } else if (kind == SHADE_SECTION) {
            font = SEMIBOLD_FONT;
            spacing = -0.01f;
            sizeSp = 15f;
        } else if (kind == SHADE_TIME) {
            font = REGULAR_FONT;
            spacing = 0f;
            sizeSp = 13f;
        } else if (kind == SHADE_TITLE) {
            font = SEMIBOLD_FONT;
            spacing = 0f;
        } else {
            font = REGULAR_FONT;
            spacing = 0f;
        }

        if (view.getTypeface() != font) view.setTypeface(font);
        if (!Float.isNaN(spacing) && Math.abs(view.getLetterSpacing() - spacing) > 0.0001f) {
            view.setLetterSpacing(spacing);
        }
        if (sizeSp > 0f) {
            float target = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                    view.getResources().getDisplayMetrics());
            if (Math.abs(view.getTextSize() - target) > 0.5f) view.setTextSize(sizeSp);
        }
        // iOS 26/27 uses plain white text on the glass in dark mode (no app tint),
        // with the time and section labels dimmed; light mode mirrors it in near-black.
        boolean night = UiContext.night();
        int color;
        if (kind == SHADE_DATE || kind == SHADE_CLOCK || kind == SHADE_TITLE) {
            color = night ? 0xFFFFFFFF : 0xFF000000;
        } else if (kind == SHADE_BODY) {
            color = night ? 0xE6FFFFFF : 0xE6000000;
        } else if (kind == SHADE_TIME) {
            color = night ? 0x99FFFFFF : 0x993C3C43;
        } else {
            color = night ? 0x99FFFFFF : 0x993C3C43;
        }
        if (view.getCurrentTextColor() != color) view.setTextColor(color);
        saved.applied = true;
    }

    private static void restoreShade(TextView view) {
        ShadeSaved saved = SHADE_SAVED.get(view);
        if (saved == null || !saved.applied) return;
        if (saved.font != null) view.setTypeface(saved.font);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, saved.textSize);
        view.setLetterSpacing(saved.spacing);
        if (saved.kind == SHADE_DATE || saved.kind == SHADE_CLOCK) {
            // Date/clock colour comes from the shade animation; restore the native primary.
            view.setTextColor(UiContext.night() ? Color.WHITE : 0xFF1C1C1E);
        } else {
            view.setTextColor(saved.color);
        }
        if (saved.kind == SHADE_CLOCK && saved.geomSaved) {
            view.setGravity(saved.gravity);
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null && saved.lpWidth != Integer.MIN_VALUE && lp.width != saved.lpWidth) {
                lp.width = saved.lpWidth;
                view.setLayoutParams(lp);
            }
        }
        saved.applied = false;
    }

    private static int shadeKind(TextView view) {
        Integer cached = SHADE_KINDS.get(view);
        if (cached != null) return cached;
        int kind = computeShadeKind(view);
        if (kind != 0) SHADE_KINDS.put(view, kind);
        return kind;
    }

    private static int computeShadeKind(TextView view) {
        String name = idName(view);
        if ("oplus_date".equals(name)) return SHADE_DATE;
        if ("qs_footer_clock".equals(name)
                || view.getClass().getName().endsWith("OplusQSClock")) {
            // Only the notification-center clock; the control-center clock keeps its own style.
            return StatusBarVisibilityHook.insideShadeHeader(view) ? SHADE_CLOCK : 0;
        }
        if ("header_label".equals(name)) return SHADE_SECTION;
        if (!inNotificationShade(view)) return 0;
        if ("time".equals(name)) return SHADE_TIME;
        if ("title".equals(name) || "header_text".equals(name)
                || "notification_title".equals(name)) return SHADE_TITLE;
        if ("text".equals(name) || "notification_text".equals(name)) return SHADE_BODY;
        return 0;
    }

    private static boolean inNotificationShade(TextView view) {
        int depth = 0;
        for (android.view.ViewParent p = view.getParent();
             p instanceof android.view.View parent && depth < 18;
             p = parent.getParent(), depth++) {
            String id = idName(parent);
            if ("notification_panel".equals(id) || "notification_stack_scroller".equals(id)
                    || "qs_frame".equals(id) || "simple_qs_container".equals(id)
                    || "notification_container_parent".equals(id)) {
                return true;
            }
            if (parent.getClass().getName().contains("NotificationShadeWindowView")) return true;
        }
        return false;
    }

    private static String formatIosDate() {
        try {
            Locale locale = Locale.getDefault();
            String pattern = "tr".equals(locale.getLanguage())
                    ? "d MMMM EEEE" : "EEEE, MMMM d";
            return new SimpleDateFormat(pattern, locale).format(new Date());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String idName(android.view.View view) {
        try {
            if (view.getId() != android.view.View.NO_ID) {
                return view.getResources().getResourceEntryName(view.getId());
            }
        } catch (Throwable ignored) {
            // Unknown resource.
        }
        return "";
    }

    /** STATUS or LOCK bit for a TextView class, or 0 when it is not a clock. */
    private static int kindOf(TextView view) {
        Class<?> cls = view.getClass();
        Integer kind = KINDS.get(cls);
        if (kind == null) {
            kind = 0;
            for (Class<?> type = cls; type != null && type != Object.class; type = type.getSuperclass()) {
                String name = type.getName();
                if (STATUS_CLOCKS.contains(name)) {
                    kind = STATUS;
                    break;
                }
                if (LOCK_CLOCKS.contains(name)) {
                    kind = LOCK;
                    break;
                }
            }
            KINDS.put(cls, kind);
        }
        return kind;
    }
}
