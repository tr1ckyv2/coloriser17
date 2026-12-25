package dev.coloriser17.hooks;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * iOS 27 Liquid Glass look for the notification center.
 * Replaces the native notification card background with a translucent glass panel
 * (vertical glass fill, top sheen and a lit rim), removes the dark row shadow,
 * restyles the clear-all button as glass and lets TypographyHook/StatusBarVisibilityHook
 * handle the white text, date, clock and hidden chrome.
 */
public final class NotificationCenterHook {
    /** Native background per styled view, restored live when the setting is turned off. */
    private static final Map<View, Drawable> NATIVE =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** Native elevation/translationZ per notification row ancestor, restored live. */
    private static final Map<View, float[]> ROW_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** Native icon tint of the clear-all button. */
    private static final Map<View, ClearState> CLEAR_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** Root view -> last time the shade chrome sweep ran. */
    private static final Map<View, Long> LAST_SWEEP =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** iOS-style centred date and clock views, with their native gravity/offset. */
    private static final Map<TextView, HeaderState> HEADER_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static boolean sSweepPending;
    private static boolean sPollerStarted;
    private static long sLastShadeSweep;

    private NotificationCenterHook() {}

    /** Marker for drawables this hook owns. */
    private interface Glass {}

    private static final class ClearState {
        ColorFilter filter;
        boolean applied;
    }

    private static final class HeaderState {
        int gravity;
        int width;
        boolean widthApplied;
        float translationX;
        boolean applied;
        View.OnLayoutChangeListener listener;
    }

    public static void install(ClassLoader loader) {
        Prefs.addFeatureListener(SettingsKeys.NOTIFICATION_CENTER,
                NotificationCenterHook::applyTracked);

        HookCallback background = new HookCallback() {
            @Override
            protected void before(HookParam p) {
                try {
                    if (!(p.thisObject instanceof View view)) return;
                    if (p.args == null || p.args.length == 0) return;
                    Drawable requested = p.args[0] instanceof Drawable d ? d : null;
                    if (requested instanceof Glass) return;
                    boolean clear = isClearAll(view);
                    boolean card = !clear && isNotificationCard(view);
                    boolean badge = !clear && isGroupCountBadge(view);
                    if (!card && !badge && !clear) return;
                    // Remember the native drawable even while the feature is off.
                    if (!NATIVE.containsKey(view)) NATIVE.put(view, requested);
                    if (Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
                        p.args[0] = card ? makeCard()
                                : badge ? makeBadge()
                                : makeClearButton();
                    }
                } catch (Throwable t) {
                    Xp.log("Notification card background failed", t);
                }
            }
        };
        boolean drawable = Xp.findAndHookMethod(View.class, "setBackgroundDrawable",
                Drawable.class, background);
        boolean direct = Xp.findAndHookMethod(View.class, "setBackground",
                Drawable.class, background);

        Xp.log("Notification center hooks: background=" + (drawable || direct));
        startShadePoller();
    }

    /**
     * ColorOS pre-inflates the shade before module hooks finish installing, so its views
     * never hit our attach hook. Poll the visible SystemUI windows and restyle the shade
     * chrome whenever the notification center is present.
     */
    private static void startShadePoller() {
        if (sPollerStarted) return;
        sPollerStarted = true;
        android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable poll = new Runnable() {
            @Override
            public void run() {
                try {
                    if (Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
                        long now = android.os.SystemClock.uptimeMillis();
                        java.util.List<View> roots = windowRoots();
                        if (now - sLastShadeSweep >= 450L) {
                            for (View root : roots) {
                                View bell = findById(root, "settings_button");
                                View section = findById(root, "header_label");
                                if (bell == null && section == null) continue;
                                boolean bellVisible = bell != null && bell.getVisibility() != View.GONE;
                                boolean needsSection = section instanceof android.widget.TextView text
                                        && section.getVisibility() != View.GONE
                                        && !TypographyHook.isStyled(text);
                                boolean needsClear = false;
                                if (!bellVisible && !needsSection) {
                                    View clear = findById(root, "clear_all");
                                    needsClear = clear != null
                                            && clear.getVisibility() == View.VISIBLE
                                            && !(clear.getBackground() instanceof Glass);
                                }
                                if (bellVisible || needsSection || needsClear) {
                                    sLastShadeSweep = now;
                                    StatusBarVisibilityHook.sweepSystemIcons(root);
                                }
                                break;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // Retry on the next tick.
                }
                handler.postDelayed(this, 600L);
            }
        };
        handler.postDelayed(poll, 700L);
    }

    private static java.util.List<View> windowRoots() {
        java.util.ArrayList<View> out = new java.util.ArrayList<>();
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object instance = wmg.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = wmg.getDeclaredField("mViews");
            field.setAccessible(true);
            Object value = field.get(instance);
            if (value instanceof java.util.List<?> list) {
                synchronized (list) {
                    for (Object o : list) {
                        if (o instanceof View v) out.add(v);
                    }
                }
            }
        } catch (Throwable ignored) {
            // Window list unavailable on this build.
        }
        return out;
    }

    private static View findById(View root, String idName) {
        if (root == null) return null;
        try {
            View rootView = root.getRootView();
            if (idName.equals(idName(rootView))) return rootView;
            int id = root.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (id == 0) return null;
            return root.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Runs when notification-center text is measured. This is the reliable moment to hide
     * the ColorOS settings bell and chevrons, because the shade hierarchy is already built.
     */
    public static void onTextMeasured(View view) {
        if (!Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) return;
        try {
            View root = view;
            for (android.view.ViewParent p = view.getParent();
                 p instanceof View parent; p = parent.getParent()) {
                root = parent;
            }
            // Ignore text measured during inflation before the view is in the window.
            if (!view.isAttachedToWindow() || root == view) return;
            final View top = root;
            long now = android.os.SystemClock.uptimeMillis();
            Long last = LAST_SWEEP.get(top);
            if (last != null && now - last < 700L) return;
            LAST_SWEEP.put(top, now);
            if (sSweepPending) return;
            sSweepPending = true;
            top.post(() -> {
                sSweepPending = false;
                StatusBarVisibilityHook.sweepSystemIcons(top);
            });
        } catch (Throwable ignored) {
            sSweepPending = false;
        }
    }

    /** Sweep hook: styles cards, red count badges, the clear button and text directly. */
    public static void onSweepView(View view) {
        if (!Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) return;
        try {
            boolean clear = isClearAll(view);
            boolean badge = !clear && isGroupCountBadge(view);
            boolean card = !clear && !badge && isNotificationCard(view);
            if (card || badge || clear) {
                Drawable current = view.getBackground();
                boolean night = UiContext.night();
                boolean wrongNight = current instanceof GlassCard glass && glass.night != night;
                boolean needs;
                if (card) needs = !(current instanceof GlassCard) || wrongNight;
                else if (badge) needs = !(current instanceof GlassBadge);
                else needs = !(current instanceof GlassCard) || wrongNight;
                if (needs) {
                    if (!NATIVE.containsKey(view)) NATIVE.put(view, current);
                    view.setBackground(card ? makeCard() : badge ? makeBadge() : makeClearButton());
                }
                if (card) clearRowShadow(view);
                else if (clear) applyClearTint(view, night);
            }
            if (view instanceof TextView text) {
                TypographyHook.styleShade(text);
                centerShadeHeader(text);
            }
        } catch (Throwable ignored) {
            // Row is being rebuilt.
        }
    }

    /** iOS centres the date over the notification stack. */
    private static void centerShadeHeader(TextView view) {
        if (!Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) return;
        String id = idName(view);
        if (!"oplus_date".equals(id)) return;
        if (!hasAncestorId(view, "simple_qs_container", 8)) return;
        HeaderState state = HEADER_STATE.get(view);
        if (state == null) {
            state = new HeaderState();
            state.gravity = view.getGravity();
            state.translationX = view.getTranslationX();
            state.listener = (v, l, t, r, b, ol, ot, or, ob) -> layoutShadeHeader((TextView) v);
            HEADER_STATE.put(view, state);
            view.addOnLayoutChangeListener(state.listener);
        }
        int target = Gravity.CENTER_HORIZONTAL | (state.gravity & Gravity.VERTICAL_GRAVITY_MASK);
        if (view.getGravity() != target) view.setGravity(target);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null) {
            if (!state.widthApplied) {
                state.width = lp.width;
                state.widthApplied = true;
            }
            if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                view.setLayoutParams(lp);
            }
        }
        state.applied = true;
        layoutShadeHeader(view);
    }

    private static void layoutShadeHeader(TextView view) {
        HeaderState state = HEADER_STATE.get(view);
        if (state == null) return;
        if (!state.applied || !Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) {
            if (view.getTranslationX() != state.translationX) {
                view.setTranslationX(state.translationX);
            }
            return;
        }
        if (!(view.getParent() instanceof View parent)) return;
        int parentW = parent.getWidth();
        int w = view.getWidth();
        if (parentW <= 0 || w <= 0) return;
        float desiredLeft = (parentW - w) / 2f;
        view.setTranslationX(desiredLeft - view.getLeft());
    }

    private static void restoreShadeHeaders() {
        ArrayList<TextView> headers;
        synchronized (HEADER_STATE) {
            headers = new ArrayList<>(HEADER_STATE.keySet());
        }
        for (TextView view : headers) {
            HeaderState state = HEADER_STATE.get(view);
            if (view == null || state == null) continue;
            try {
                if (view.getGravity() != state.gravity) view.setGravity(state.gravity);
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                if (state.widthApplied && lp != null && lp.width != state.width) {
                    lp.width = state.width;
                    view.setLayoutParams(lp);
                }
                view.setTranslationX(state.translationX);
                state.applied = false;
            } catch (Throwable ignored) {
                // View detached.
            }
        }
    }

    private static void reapplyShadeHeaders() {
        ArrayList<TextView> headers;
        synchronized (HEADER_STATE) {
            headers = new ArrayList<>(HEADER_STATE.keySet());
        }
        for (TextView view : headers) {
            try {
                centerShadeHeader(view);
            } catch (Throwable ignored) {
                // View detached.
            }
        }
    }

    private static boolean hasAncestorId(View view, String id, int maxDepth) {
        int depth = 0;
        for (ViewParent p = view.getParent();
             p instanceof View parent && depth < maxDepth; p = parent.getParent(), depth++) {
            if (id.equals(idName(parent))) return true;
        }
        return false;
    }

    /** Called when any view attaches, so existing notification rows also get the glass card. */
    public static void onAttach(View view) {
        try {
            if ("quick_qs_status_icons".equals(idName(view))) {
                // The shade header attaches before some hooks run; sweep the whole shade
                // so the settings bell and chevrons are hidden on first open.
                View root = view;
                for (android.view.ViewParent p = view.getParent();
                     p instanceof View parent; p = parent.getParent()) {
                    root = parent;
                }
                final View top = root;
                top.post(() -> StatusBarVisibilityHook.sweepSystemIcons(top));
                top.postDelayed(() -> StatusBarVisibilityHook.sweepSystemIcons(top), 400L);
                top.postDelayed(() -> StatusBarVisibilityHook.sweepSystemIcons(top), 1200L);
            }
            if (!Prefs.on(SettingsKeys.NOTIFICATION_CENTER)) return;
            if (!isNotificationCard(view)) return;
            if (!NATIVE.containsKey(view)) NATIVE.put(view, view.getBackground());
            if (!(view.getBackground() instanceof GlassCard)) {
                view.setBackground(makeCard());
            }
            clearRowShadow(view);
        } catch (Throwable ignored) {
            // The row will be bound again and the background hook retries.
        }
    }

    /** Re-applies the glass style to every seen view; puts the native look back when off. */
    private static void applyTracked() {
        boolean enabled = Prefs.on(SettingsKeys.NOTIFICATION_CENTER);
        boolean night = UiContext.night();
        Map.Entry<View, Drawable>[] entries;
        synchronized (NATIVE) {
            @SuppressWarnings("unchecked")
            Map.Entry<View, Drawable>[] copy =
                    NATIVE.entrySet().toArray(new Map.Entry[0]);
            entries = copy;
        }
        for (Map.Entry<View, Drawable> entry : entries) {
            View view = entry.getKey();
            if (view == null) continue;
            try {
                boolean clear = isClearAll(view);
                boolean badge = !clear && isGroupCountBadge(view);
                Drawable current = view.getBackground();
                if (enabled) {
                    if (clear) {
                        if (!(current instanceof GlassCard)) {
                            view.setBackground(makeClearButton());
                        }
                        applyClearTint(view, night);
                    } else if (badge) {
                        if (!(current instanceof GlassBadge)) {
                            view.setBackground(makeBadge());
                        }
                    } else if (!(current instanceof GlassCard)) {
                        view.setBackground(makeCard());
                        clearRowShadow(view);
                    }
                } else {
                    if (current instanceof Glass) view.setBackground(entry.getValue());
                    if (clear) restoreClearTint(view);
                }
            } catch (Throwable ignored) {
                // Row detached.
            }
        }
        Map.Entry<View, float[]>[] rows;
        synchronized (ROW_STATE) {
            @SuppressWarnings("unchecked")
            Map.Entry<View, float[]>[] copy =
                    ROW_STATE.entrySet().toArray(new Map.Entry[0]);
            rows = copy;
        }
        for (Map.Entry<View, float[]> entry : rows) {
            View view = entry.getKey();
            float[] state = entry.getValue();
            if (view == null || state == null) continue;
            try {
                view.setElevation(enabled ? 0f : state[0]);
                view.setTranslationZ(enabled ? 0f : state[1]);
            } catch (Throwable ignored) {
                // Row detached.
            }
        }
        if (enabled) {
            reapplyShadeHeaders();
        } else {
            restoreShadeHeaders();
        }
    }

    /**
     * iOS cards sit on the blurred wallpaper with no dark drop shadow.
     * Zeroes elevation on the card and its row ancestors, and remembers the native values.
     */
    private static void clearRowShadow(View card) {
        View current = card;
        for (int depth = 0; current != null && depth < 6; depth++) {
            boolean row = "expandableNotificationRow".equals(idName(current))
                    || current.getClass().getSimpleName().contains("ExpandableNotificationRow");
            if (current.getElevation() != 0f || current.getTranslationZ() != 0f) {
                if (!ROW_STATE.containsKey(current)) {
                    ROW_STATE.put(current,
                            new float[]{current.getElevation(), current.getTranslationZ()});
                }
                current.setElevation(0f);
                current.setTranslationZ(0f);
            }
            if (row) break;
            android.view.ViewParent parent = current.getParent();
            if (!(parent instanceof View)) break;
            current = (View) parent;
        }
    }

    private static void applyClearTint(View view, boolean night) {
        if (!(view instanceof ImageView image)) return;
        ClearState state = CLEAR_STATE.get(view);
        if (state == null) {
            state = new ClearState();
            state.filter = image.getColorFilter();
            CLEAR_STATE.put(view, state);
        }
        state.applied = true;
        image.setColorFilter(night ? Color.WHITE : 0xFF1C1C1E);
    }

    private static void restoreClearTint(View view) {
        if (!(view instanceof ImageView image)) return;
        ClearState state = CLEAR_STATE.get(view);
        if (state == null || !state.applied) return;
        image.setColorFilter(state.filter);
        state.applied = false;
    }

    /** iOS group badges are red circles with a white count. */
    private static GlassBadge makeBadge() {
        GlassBadge badge = new GlassBadge();
        badge.setShape(GradientDrawable.OVAL);
        badge.setColor(0xFFFF3B30);
        return badge;
    }

    private static boolean isClearAll(View view) {
        return "clear_all".equals(idName(view)) && view instanceof ImageView;
    }

    private static boolean isGroupCountBadge(View view) {
        String id = idName(view);
        return "oplus_expand_button_pill".equals(id)
                || "oplus_expand_button_number".equals(id);
    }

    /** Liquid Glass notification card: vertical glass fill, top sheen, lit rim. */
    private static GlassCard makeCard() {
        return new GlassCard(GlassCard.MODE_CARD, UiContext.night());
    }

    /** Liquid Glass circular clear-all button. */
    private static GlassCard makeClearButton() {
        return new GlassCard(GlassCard.MODE_CLEAR, UiContext.night());
    }

    private static boolean isNotificationCard(View view) {
        if (!"backgroundNormal".equals(idName(view))) return false;
        int depth = 0;
        for (android.view.ViewParent p = view.getParent();
             p instanceof View parent && depth < 5; p = parent.getParent(), depth++) {
            if ("expandableNotificationRow".equals(idName(parent))
                    || parent.getClass().getSimpleName().contains("ExpandableNotificationRow")) {
                return true;
            }
        }
        return false;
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

    /** Red group count badge; kept as GradientDrawable so the oval and fill stay exact. */
    private static final class GlassBadge extends GradientDrawable implements Glass {
    }

    /**
     * Draws the iOS 27 Liquid Glass surface with the values PenguinOS uses for its
     * notification preview card (28dp corners, vertical frost, top sheen, lit rim).
     */
    private static final class GlassCard extends Drawable implements Glass {
        static final int MODE_CARD = 0;
        static final int MODE_CLEAR = 1;

        final int mode;
        final boolean night;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF rimRect = new RectF();
        private final Path path = new Path();
        private final Path rimPath = new Path();
        private int alpha = 255;
        private ColorFilter colorFilter;
        private int cachedW;
        private int cachedH;
        private Shader fillShader;
        private Shader sheenShader;
        private Shader rimShader;
        private int radiusPx;

        GlassCard(int mode, boolean night) {
            this.mode = mode;
            this.night = night;
            rimPaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty() || alpha <= 0) return;
            float d = UiContext.density();
            boolean oval = mode == MODE_CLEAR;
            float radius = oval ? Math.min(b.width(), b.height()) * 0.5f
                    : (radiusPx > 0 ? radiusPx : 28f * d);
            if (radiusPx <= 0) radiusPx = Math.round(radius);
            ensureShaders(b);
            if (colorFilter != null) {
                fillPaint.setColorFilter(colorFilter);
                sheenPaint.setColorFilter(colorFilter);
                rimPaint.setColorFilter(colorFilter);
            }
            rect.set(b.left, b.top, b.right, b.bottom);
            path.reset();
            path.addRoundRect(rect, radius, radius, Path.Direction.CW);

            fillPaint.setAlpha(alpha);
            canvas.drawPath(path, fillPaint);

            int save = canvas.save();
            canvas.clipPath(path);
            sheenPaint.setAlpha(alpha);
            canvas.drawRect(b, sheenPaint);
            canvas.restoreToCount(save);

            float stroke = Math.max(1f, 1.0f * d);
            rimPaint.setStrokeWidth(stroke);
            rimPaint.setAlpha(alpha);
            float in = stroke * 0.5f;
            rimRect.set(b.left + in, b.top + in, b.right - in, b.bottom - in);
            rimPath.reset();
            rimPath.addRoundRect(rimRect, Math.max(0f, radius - in), Math.max(0f, radius - in),
                    Path.Direction.CW);
            canvas.drawPath(rimPath, rimPaint);
        }

        private void ensureShaders(Rect b) {
            if (cachedW == b.width() && cachedH == b.height() && fillShader != null) return;
            cachedW = b.width();
            cachedH = b.height();
            float top = b.top;
            float bottom = b.bottom;
            float sheenEnd = mode == MODE_CLEAR
                    ? top + b.height() * 0.72f
                    : top + b.height() * 0.52f;
            if (mode == MODE_CLEAR) {
                if (night) {
                    fillShader = new LinearGradient(0, top, 0, bottom,
                            0x47FFFFFF, 0x1FFFFFFF, Shader.TileMode.CLAMP);
                    sheenShader = new LinearGradient(0, top, 0, sheenEnd,
                            0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                    rimShader = rimGradient(b, 0x99FFFFFF, 0x2EFFFFFF, 0x40FFFFFF);
                } else {
                    fillShader = new LinearGradient(0, top, 0, bottom,
                            0x99FFFFFF, 0x5CFFFFFF, Shader.TileMode.CLAMP);
                    sheenShader = new LinearGradient(0, top, 0, sheenEnd,
                            0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                    rimShader = rimGradient(b, 0xCCFFFFFF, 0x33FFFFFF, 0x66FFFFFF);
                }
            } else if (night) {
                // Dark Liquid Glass: translucent dark frost, bright top-left rim, soft sheen.
                fillShader = new LinearGradient(0, top, 0, bottom,
                        0xA83A3A45, 0x8F1A1A21, Shader.TileMode.CLAMP);
                sheenShader = new LinearGradient(0, top, 0, sheenEnd,
                        0x3AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                rimShader = rimGradient(b, 0xB8FFFFFF, 0x2EFFFFFF, 0x59FFFFFF);
            } else {
                // Light Liquid Glass: frosted white glass with a bright top edge.
                fillShader = new LinearGradient(0, top, 0, bottom,
                        0xD9FFFFFF, 0xB3ECECF2, Shader.TileMode.CLAMP);
                sheenShader = new LinearGradient(0, top, 0, sheenEnd,
                        0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                rimShader = rimGradient(b, 0xE6FFFFFF, 0x4DFFFFFF, 0x3DFFFFFF);
            }
            fillPaint.setShader(fillShader);
            sheenPaint.setShader(sheenShader);
            rimPaint.setShader(rimShader);
        }

        private static Shader rimGradient(Rect b, int topColor, int midColor, int bottomColor) {
            return new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{topColor, midColor, bottomColor},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public void setAlpha(int value) {
            if (alpha != value) {
                alpha = value;
                invalidateSelf();
            }
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            colorFilter = filter;
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
