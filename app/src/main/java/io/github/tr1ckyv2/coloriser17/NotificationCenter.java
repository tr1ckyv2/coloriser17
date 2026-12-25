package io.github.tr1ckyv2.coloriser17;

import android.animation.ValueAnimator;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spanned;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * iOS notification center for ColorOS 17 SystemUI:
 * Liquid Glass cards, circular clear-all, iOS centred date/clock header, group badge,
 * white text, hidden settings/expand chrome, and a lock-screen notification bottom margin
 * (the ColorOS_Notification_Sinking "keyguard_status_view_bottom_margin" technique).
 */
public final class NotificationCenter {
    private static final String SYSTEM = "com.android.systemui";

    private static final Map<View, Drawable> NATIVE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, float[]> ROW_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, ClearState> CLEAR_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, Integer> CLEAR_WIDTH =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, Integer> HIDDEN =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, ShadeSaved> SHADE_SAVED =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, Integer> SHADE_KINDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, HeaderState> HEADER_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Class<?>, GroupFields> GROUP_FIELDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, StackState> STACK_STATES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ViewGroup, Integer> STACK_TOTAL =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<View> STACK_WATCHED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Map<ViewGroup, Boolean> STACK_LOCKED =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<View> HIDE_TARGETS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<View> HEADER_WATCHED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Map<View, float[]> HEADER_SAVED =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> INTERNAL = new ThreadLocal<>();

    private static SharedPreferences prefs;
    private static Handler main;
    private static boolean poller;
    private static boolean lastCenter, lastClear, lastMargin;
    private static long lastSweep;

    private NotificationCenter() {}

    private interface Glass {}

    private static final class ClearState {
        ColorFilter filter;
        boolean applied;
    }

    private static final class HeaderState {
        int gravity, width;
        boolean widthApplied;
        float translationX;
        boolean applied;
    }

    private static final class ShadeSaved {
        int kind, color, gravity, lpWidth;
        Typeface font;
        float size, spacing;
        boolean applied, geomSaved;
    }

    private static boolean on(String key, boolean fallback) {
        try {
            SharedPreferences p = prefs;
            return p == null ? fallback : p.getBoolean(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean centerOn() { return on(Protocol.NOTIFICATION_CENTER, true); }
    private static boolean clearOn() { return on(Protocol.ROUND_CLEAR_ALL, true); }
    private static boolean marginOn() { return on(Protocol.LOCK_NOTIF_BOTTOM, true); }

    private static int marginDp() {
        int value = Protocol.LOCK_BOTTOM_DEFAULT;
        try {
            SharedPreferences p = prefs;
            if (p != null) value = p.getInt(Protocol.LOCK_NOTIF_BOTTOM_DP, Protocol.LOCK_BOTTOM_DEFAULT);
        } catch (Throwable ignored) {}
        return Protocol.lockBottom(value);
    }

    public static void install(ClassLoader loader, SharedPreferences preferences) {
        prefs = preferences;
        main = new Handler(Looper.getMainLooper());
        lastCenter = centerOn();
        lastClear = clearOn();
        lastMargin = marginOn();
        try {
            Xp.findAndHookMethod(View.class, "setTranslationY", float.class, new HookCallback() {
                @Override protected void after(HookParam p) {
                    try {
                        if (LOCK_GUARD.get()) return;
                        if (!(p.thisObject instanceof View v) || !LOCK_APPLIED.containsKey(v)) return;
                        float t = ((Number) p.args[0]).floatValue();
                        float want = lockShift(v);
                        if (want == 0f) return;
                        setStackTranslation(v, t + want);
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            Xp.log("Notification margin translation hook unavailable", t);
        }

        HookCallback background = new HookCallback() {
            @Override protected void before(HookParam p) {
                try {
                    if (!(p.thisObject instanceof View view)) return;
                    if (p.args == null || p.args.length == 0) return;
                    Drawable requested = p.args[0] instanceof Drawable d ? d : null;
                    if (requested instanceof Glass) return;
                    boolean clear = isClearAll(view);
                    boolean badge = !clear && isGroupCountBadge(view);
                    boolean card = !clear && !badge && isNotificationCard(view);
                    if (!card && !badge && !clear) return;
                    if (!NATIVE.containsKey(view)) NATIVE.put(view, requested);
                    if (clear && clearOn()) p.args[0] = makeClearButton();
                    else if (centerOn()) {
                        if (card) p.args[0] = makeCard();
                        else if (badge) p.args[0] = makeBadge();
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

        Xp.findAndHookMethod(View.class, "onAttachedToWindow", new HookCallback() {
            @Override protected void after(HookParam p) {
                try {
                    if (p.thisObject instanceof View view) onAttach(view);
                } catch (Throwable ignored) {}
            }
        });

        Xp.findAndHookMethod(View.class, "setVisibility", int.class, new HookCallback() {
            @Override protected void before(HookParam p) {
                if (Boolean.TRUE.equals(INTERNAL.get())) return;
                if (!(p.thisObject instanceof View view) || !(p.args[0] instanceof Integer requested)) return;
                if (requested == View.GONE) {
                    HIDDEN.remove(view);
                    return;
                }
                if (!shouldHide(view)) return;
                HIDDEN.put(view, requested);
                p.args[0] = View.GONE;
            }
        });

        Xp.findAndHookMethod(View.class, "draw", Canvas.class, new HookCallback() {
            @Override protected void before(HookParam p) {
                if (p.thisObject instanceof View view && HIDE_TARGETS.contains(view)) p.setResult(null);
            }
        });

        HookCallback text = new HookCallback() {
            @Override protected void before(HookParam p) {
                if (!(p.thisObject instanceof TextView view)) return;
                try {
                    style(view, p.args);
                } catch (Throwable ignored) {}
            }
        };
        Xp.findAndHookMethod(TextView.class, "onMeasure", int.class, int.class, text);
        Xp.findAndHookMethod(TextView.class, "setText", CharSequence.class, text);
        Xp.findAndHookMethod(TextView.class, "setText", CharSequence.class,
                TextView.BufferType.class, text);

        try {
            Class<?> container = Class.forName(CONTAINER, false, loader);
            Class<?> row = Class.forName(ROW, false, loader);
            boolean height = Xp.findAndHookDeclaredMethod(container, "getCollapsedHeight",
                    new HookCallback() {
                        @Override protected void after(HookParam p) {
                            try {
                                if (p.thisObject instanceof ViewGroup group && centerOn()
                                        && p.getResult() instanceof Integer base && isCollapsedGroup(group, null)) {
                                    p.setResult(base + stackTail(group));
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
            boolean layout = Xp.findAndHookDeclaredMethod(row, "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class,
                    new HookCallback() {
                        @Override protected void after(HookParam p) {
                            try {
                                if (p.thisObject instanceof View rowView) syncStackForeground(rowView);
                            } catch (Throwable ignored) {}
                        }
                    });
            Xp.log("iOS notification group stack hooks: height=" + height + " layout=" + layout);
        } catch (Throwable t) {
            Xp.log("Notification group stack unavailable", t);
        }

        try {
            Class<?> stack = Class.forName(STACK, false, loader);
            boolean stackLayout = Xp.findAndHookDeclaredMethod(stack, "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class,
                    new HookCallback() {
                        @Override protected void after(HookParam p) {
                            try {
                                if (p.thisObject instanceof ViewGroup st) layoutStack(st);
                            } catch (Throwable ignored) {}
                        }
                    });
            Xp.findAndHookDeclaredMethod(stack, "dispatchTouchEvent", MotionEvent.class,
                    new HookCallback() {
                        private float downX, downY;
                        private boolean disallowed;

                        @Override protected void before(HookParam p) {
                            try {
                                MotionEvent ev = (MotionEvent) p.args[0];
                                int action = ev.getActionMasked();
                                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                                    listTouchActive = false;
                                    disallowed = false;
                                }
                                if (!centerOn()) return;
                                if (action == MotionEvent.ACTION_DOWN) {
                                    if (p.thisObject instanceof ViewGroup st) {
                                        Rect clip = st.getClipBounds();
                                        if (clip != null && (ev.getY() < clip.top || ev.getY() > clip.bottom)) {
                                            listTouchActive = false;
                                            p.setResult(false);
                                            return;
                                        }
                                        scrollStack = st;
                                    }
                                    downX = ev.getX();
                                    downY = ev.getY();
                                    listDownX = ev.getRawX();
                                    listDownY = ev.getRawY();
                                    disallowed = false;
                                    listTouchActive = true;
                                } else if (action == MotionEvent.ACTION_MOVE && !disallowed) {
                                    if (p.thisObject instanceof ViewGroup st && st.getParent() != null
                                            && isListDrag(st, ev, downX, downY)) {
                                        st.getParent().requestDisallowInterceptTouchEvent(true);
                                        disallowed = true;
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }

                        /** The list scrolls itself, but once it cannot scroll further the panel may intercept. */
                        @Override protected void after(HookParam p) {
                            try {
                                if (!centerOn() || !(p.thisObject instanceof ViewGroup st) || st.getParent() == null) return;
                                if (!(p.args[0] instanceof MotionEvent ev)
                                        || ev.getActionMasked() != MotionEvent.ACTION_MOVE) return;
                                if (isListDrag(st, ev, downX, downY)) return;
                                st.getParent().requestDisallowInterceptTouchEvent(false);
                                disallowed = false;
                            } catch (Throwable ignored) {}
                        }
                    });
            try {
                Class<?> panel = Class.forName("com.android.systemui.shade.NotificationPanelView", false, loader);
                Xp.findAndHookDeclaredMethod(panel, "onInterceptTouchEvent", MotionEvent.class,
                        new HookCallback() {
                            @Override protected void before(HookParam p) {
                                try {
                                    if (!centerOn() || !listTouchActive || !(p.args[0] instanceof MotionEvent ev)) return;
                                    float dx = Math.abs(ev.getRawX() - listDownX);
                                    float dy = Math.abs(ev.getRawY() - listDownY);
                                    if (dy > dx && dy > 4f && scrollStack != null
                                            && listCanScroll(scrollStack, ev.getRawY() - listDownY)) {
                                        p.setResult(false);
                                    }
                                } catch (Throwable ignored) {}
                            }
                        });
            } catch (Throwable ignored) {}
            boolean rangeHook = Xp.findAndHookDeclaredMethod(stack, "getScrollRange",
                    new HookCallback() {
                        @Override protected void after(HookParam p) {
                            try {
                                if (!centerOn() || !(p.thisObject instanceof ViewGroup st)) return;
                                Integer range = SCROLL_RANGES.get(st);
                                if (range == null) return;
                                p.setResult(range);
                            } catch (Throwable ignored) {}
                        }
                    });
            Xp.log("iOS notification stack layout hook=" + stackLayout + " range=" + rangeHook);
        } catch (Throwable t) {
            Xp.log("Notification stack layout hook unavailable", t);
        }

        Xp.log("iOS notification center hooks: background=" + (drawable || direct));
        startPoller();
    }

    private static void startPoller() {
        if (poller) return;
        poller = true;
        main.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    boolean c = centerOn(), r = clearOn(), m = marginOn();
                    boolean centerChanged = c != lastCenter || r != lastClear;
                    boolean changed = centerChanged || m != lastMargin;
                    lastCenter = c; lastClear = r; lastMargin = m;
                    if (centerChanged) applyTracked();
                    long now = SystemClock.uptimeMillis();
                    if (changed || ((c || r || m) && now - lastSweep >= 450L)) {
                        lastSweep = now;
                        for (View root : windowRoots()) sweep(root, 0);
                    }
                    if (c) refreshShadeHold();
                } catch (Throwable ignored) {}
                main.postDelayed(this, 600L);
            }
        }, 700L);
    }

    private static ArrayList<View> windowRoots() {
        ArrayList<View> out = new ArrayList<>();
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object instance = wmg.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = wmg.getDeclaredField("mViews");
            field.setAccessible(true);
            if (field.get(instance) instanceof java.util.List<?> list) {
                synchronized (list) {
                    for (Object o : list) if (o instanceof View v) out.add(v);
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static boolean SWEEPING;

    private static void sweep(View view, int depth) {
        if (view == null || depth > 80) return;
        boolean top = depth == 0;
        if (top) {
            if (SWEEPING) return;
            SWEEPING = true;
        }
        try {
            try {
                if (centerOn() || clearOn() || marginOn() || "notification_stack_scroller".equals(idName(view)))
                    onSweepView(view);
                if (centerOn()) applyHide(view);
            } catch (Throwable ignored) {}
            if (view instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) sweep(group.getChildAt(i), depth + 1);
            }
        } finally {
            if (top) SWEEPING = false;
        }
    }

    private static void applyHide(View view) { hideNow(view); }

    private static void hideNow(View view) {
        if (!shouldHide(view)) return;
        HIDE_TARGETS.add(view);
        if (view.getVisibility() == View.GONE) return;
        INTERNAL.set(Boolean.TRUE);
        try {
            if (!HIDDEN.containsKey(view)) HIDDEN.put(view, view.getVisibility());
            view.setVisibility(View.GONE);
        } finally {
            INTERNAL.remove();
        }
    }

    private static boolean shouldHide(View view) {
        String id = idName(view);
        if ("settings_button".equals(id) || "expand_button_pill".equals(id)
                || "expand_button_icon".equals(id) || "clear_all".equals(id)) return centerOn();
        if (!centerOn()) return false;
        if ("oplus_notification_expand_group_header".equals(id) && insideNotificationPanel(view)) {
            return !groupExpandedAncestor(view);
        }
        if ("header_label".equals(id) && insideNotificationPanel(view)) return true;
        return "qs_carrier_text".equals(id) && insideShadeHeader(view);
    }

    /** True when the notification row that owns this view has its group children expanded. */
    private static boolean groupExpandedAncestor(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent(); p instanceof View parent && depth < 12;
             p = parent.getParent(), depth++) {
            if (ROW.equals(parent.getClass().getName())) {
                try {
                    RowFields rf = rowFields(parent.getClass());
                    return rf.expanded != null && rf.expanded.getBoolean(parent);
                } catch (Throwable ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    private static boolean insideNotificationPanel(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent(); p instanceof View parent && depth < 12;
             p = parent.getParent(), depth++) {
            String id = idName(parent);
            if ("notification_panel".equals(id) || "notification_stack_scroller".equals(id)) return true;
        }
        return false;
    }

    private static boolean insideShadeHeader(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent(); p instanceof View parent && depth < 8;
             p = parent.getParent(), depth++) {
            if ("simple_qs_container".equals(idName(parent))) return true;
        }
        return false;
    }

    private static boolean inNotificationShade(View view) {
        int depth = 0;
        for (ViewParent p = view.getParent(); p instanceof View parent && depth < 18;
             p = parent.getParent(), depth++) {
            String id = idName(parent);
            if ("notification_panel".equals(id) || "notification_stack_scroller".equals(id)
                    || "qs_frame".equals(id) || "simple_qs_container".equals(id)
                    || "notification_container_parent".equals(id)) return true;
            if (parent.getClass().getName().contains("NotificationShadeWindowView")) return true;
        }
        return false;
    }

    private static void onAttach(View view) {
        if (!centerOn() && !clearOn() && !marginOn()) return;
        try {
            if (marginOn() && "notification_stack_scroller".equals(idName(view))) {
                applyLockStack(view);
                if (centerOn() && view instanceof ViewGroup st
                        && STACK.equals(st.getClass().getName())) {
                    watchStack(st);
                    layoutStack(st);
                }
            }
            if (centerOn() && shouldHide(view)) {
                hideNow(view);
                return;
            }
            if (centerOn()) {
                if ("oplus_date".equals(idName(view)) && view instanceof TextView date
                        && insideShadeHeader(date)) {
                    styleShade(date);
                    centerShadeHeader(date);
                }
                if ("quick_qs_status_icons".equals(idName(view))) {
                    View parent = view;
                    for (ViewParent up = view.getParent(); up instanceof View v; up = v.getParent()) {
                        parent = v;
                        if ("simple_qs_container".equals(idName(v))) {
                            if (v instanceof ViewGroup header) watchHeader(header);
                            break;
                        }
                    }
                }
                boolean clear = isClearAll(view);
                boolean badge = !clear && isGroupCountBadge(view);
                boolean card = !clear && !badge && isNotificationCard(view);
                if (card || badge || clear) {
                    if (!NATIVE.containsKey(view)) NATIVE.put(view, view.getBackground());
                    if (clear && clearOn()) view.setBackground(makeClearButton());
                    else if (centerOn()) view.setBackground(card ? makeCard() : makeBadge());
                    if (card) clearRowShadow(view);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static final Map<View, Float> LOCK_APPLIED =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ViewGroup, Integer> LOCK_CLIP_SAVED =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> LOCK_GUARD = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static float lockShift(View v) {
        if (!marginOn() || !keyguardLocked(v.getContext())) return 0f;
        float d = v.getResources().getDisplayMetrics().density;
        return -(marginDp() - Protocol.LOCK_BOTTOM_MIN) * d;
    }

    private static void setStackTranslation(View stack, float ty) {
        LOCK_GUARD.set(Boolean.TRUE);
        try {
            stack.setTranslationY(ty);
        } finally {
            LOCK_GUARD.set(Boolean.FALSE);
        }
    }

    /** Moves the lock screen notification stack up by the configured margin, and restores it when off. */
    private static void applyLockStack(View stack) {
        float want = stack.getVisibility() == View.VISIBLE ? lockShift(stack) : 0f;
        if (want == 0f) {
            if (LOCK_APPLIED.remove(stack) != null) {
                setStackTranslation(stack, 0f);
                if (LOCK_APPLIED.isEmpty()) restoreLockClip();
            }
            return;
        }
        Float prev = LOCK_APPLIED.put(stack, want);
        if (prev == null || prev != want) setStackTranslation(stack, want);
        // The stack moves above its parent bounds, so do not clip it.
        ViewParent p = stack.getParent();
        for (int guard = 0; p instanceof ViewGroup pg && guard < 12; guard++, p = pg.getParent()) {
            if (!LOCK_CLIP_SAVED.containsKey(pg)) {
                int flags = (pg.getClipChildren() ? 1 : 0) | (pg.getClipToPadding() ? 2 : 0);
                LOCK_CLIP_SAVED.put(pg, flags);
            }
            pg.setClipChildren(false);
            pg.setClipToPadding(false);
        }
    }

    private static void restoreLockClip() {
        for (Map.Entry<ViewGroup, Integer> entry : snapshot(LOCK_CLIP_SAVED)) {
            ViewGroup group = entry.getKey();
            Integer flags = entry.getValue();
            if (group == null || flags == null) continue;
            group.setClipChildren((flags & 1) != 0);
            group.setClipToPadding((flags & 2) != 0);
        }
        LOCK_CLIP_SAVED.clear();
    }

    private static void restoreHiddenView(View view) {
        Integer visibility = HIDDEN.remove(view);
        HIDE_TARGETS.remove(view);
        if (visibility == null) return;
        INTERNAL.set(Boolean.TRUE);
        try {
            if (view.getVisibility() == View.GONE) view.setVisibility(visibility);
        } finally {
            INTERNAL.remove();
        }
    }

    private static void onSweepView(View view) {
        if (centerOn() && HIDDEN.containsKey(view) && !shouldHide(view)) restoreHiddenView(view);
        if ("notification_stack_scroller".equals(idName(view))) applyLockStack(view);
        if (centerOn() && ROW.equals(view.getClass().getName())) syncStackForeground(view);
        if (view instanceof ViewGroup st && STACK.equals(view.getClass().getName())) {
            watchStack(st);
            layoutStack(st);
        }
        if (view instanceof ViewGroup header && centerOn()
                && "simple_qs_container".equals(idName(header))) {
            watchHeader(header);
        }
        boolean clear = isClearAll(view);
        boolean badge = !clear && isGroupCountBadge(view);
        boolean card = !clear && !badge && isNotificationCard(view);
        if (clear && clearOn()) {
            if (!NATIVE.containsKey(view)) NATIVE.put(view, view.getBackground());
            if (!(view.getBackground() instanceof GlassCard)) view.setBackground(makeClearButton());
            applyClearTint(view);
            applyClearWidth(view);
        } else if (centerOn() && (card || badge)) {
            if (!NATIVE.containsKey(view)) NATIVE.put(view, view.getBackground());
            if (card) {
                if (!(view.getBackground() instanceof GlassCard)) view.setBackground(makeCard());
                clearRowShadow(view);
            } else if (!(view.getBackground() instanceof GlassBadge)) {
                view.setBackground(makeBadge());
            }
        }
        if (view instanceof TextView text && centerOn()) {
            styleShade(text);
            centerShadeHeader(text);
        }
    }

    private static void style(TextView view, Object[] args) {
        boolean c = centerOn();
        if (!c) {
            restoreShade(view);
            return;
        }
        if (isBadgeNumber(view)) styleBadgeNumber(view, args);
        int kind = shadeKind(view);
        if (kind == 0) return;
        if (args != null && args.length > 0 && args[0] instanceof CharSequence text) {
            if (kind == SHADE_DATE) {
                String date = formatIosDate();
                if (date != null) args[0] = date;
            } else if (kind == SHADE_CLOCK) {
                String clock = formatClock(text.toString());
                if (clock != null) args[0] = clock;
            } else if (kind == SHADE_SECTION && text instanceof Spanned) {
                args[0] = text.toString();
            }
        }
        applyShadeStyle(view, kind);
        centerShadeHeader(view);
    }

    private static final int SHADE_DATE = 1 << 4, SHADE_CLOCK = 1 << 5, SHADE_TITLE = 1 << 6,
            SHADE_BODY = 1 << 7, SHADE_TIME = 1 << 8, SHADE_SECTION = 1 << 9;
    private static final Typeface SEMIBOLD = Typeface.create(
            Typeface.create("sans-serif", Typeface.NORMAL), 600, false);
    private static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private static int shadeKind(TextView view) {
        Integer cached = SHADE_KINDS.get(view);
        if (cached != null) return cached;
        int kind = computeShadeKind(view);
        if (kind != 0) SHADE_KINDS.put(view, kind);
        return kind;
    }

    private static int computeShadeKind(TextView view) {
        String id = idName(view);
        if ("oplus_date".equals(id)) return SHADE_DATE;
        if ("qs_footer_clock".equals(id) || view.getClass().getName().endsWith("OplusQSClock")
                || view.getClass().getName().endsWith("SimpleQsClock"))
            return insideShadeHeader(view) ? SHADE_CLOCK : 0;
        if ("header_label".equals(id)) return SHADE_SECTION;
        if (!inNotificationShade(view)) return 0;
        if ("time".equals(id)) return SHADE_TIME;
        if ("title".equals(id) || "header_text".equals(id) || "notification_title".equals(id))
            return SHADE_TITLE;
        if ("text".equals(id) || "notification_text".equals(id)) return SHADE_BODY;
        return 0;
    }

    private static void styleShade(TextView view) {
        if (!centerOn()) return;
        int kind = shadeKind(view);
        if (kind == 0) return;
        if (kind == SHADE_DATE) {
            String date = formatIosDate();
            if (date != null && !date.contentEquals(view.getText())) view.setText(date);
        } else if (kind == SHADE_CLOCK) {
            String clock = formatClock(view.getText() == null ? "" : view.getText().toString());
            if (clock != null && !clock.contentEquals(view.getText())) view.setText(clock);
        }
        applyShadeStyle(view, kind);
    }

    private static void applyShadeStyle(TextView view, int kind) {
        ShadeSaved saved = SHADE_SAVED.get(view);
        if (saved == null) {
            saved = new ShadeSaved();
            saved.kind = kind;
            saved.font = view.getTypeface();
            saved.size = view.getTextSize();
            saved.spacing = view.getLetterSpacing();
            saved.color = view.getCurrentTextColor();
            saved.gravity = view.getGravity();
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            saved.lpWidth = lp == null ? Integer.MIN_VALUE : lp.width;
            SHADE_SAVED.put(view, saved);
        }
        if (kind == SHADE_SECTION && view.getText() instanceof Spanned)
            view.setText(view.getText().toString());
        Typeface font = (kind == SHADE_TIME || kind == SHADE_BODY || kind == SHADE_DATE
                || kind == SHADE_CLOCK) ? REGULAR : SEMIBOLD;
        float spacing = kind == SHADE_CLOCK ? -0.03f : kind == SHADE_DATE || kind == SHADE_SECTION ? -0.01f : 0f;
        float sizeSp = kind == SHADE_DATE || kind == SHADE_SECTION ? 15f : kind == SHADE_TIME ? 13f : -1f;
        if (view.getTypeface() != font) view.setTypeface(font);
        if (Math.abs(view.getLetterSpacing() - spacing) > 0.0001f) view.setLetterSpacing(spacing);
        if (sizeSp > 0f) {
            float target = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                    view.getResources().getDisplayMetrics());
            if (Math.abs(view.getTextSize() - target) > 0.5f) view.setTextSize(sizeSp);
        }
        if (kind == SHADE_CLOCK) {
            if (!saved.geomSaved) {
                saved.geomSaved = true;
                saved.gravity = view.getGravity();
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                saved.lpWidth = lp == null ? Integer.MIN_VALUE : lp.width;
            }
            if (view.getGravity() != Gravity.CENTER) view.setGravity(Gravity.CENTER);
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null && lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                view.setLayoutParams(lp);
            }
        }
        boolean night = UiContext.night();
        int color;
        if (kind == SHADE_DATE || kind == SHADE_CLOCK || kind == SHADE_TITLE)
            color = night ? 0xFFFFFFFF : 0xFF000000;
        else if (kind == SHADE_BODY)
            color = night ? 0xE6FFFFFF : 0xE6000000;
        else
            color = night ? 0x99FFFFFF : 0x993C3C43;
        if (view.getCurrentTextColor() != color) view.setTextColor(color);
        saved.applied = true;
    }

    private static void restoreShade(TextView view) {
        ShadeSaved saved = SHADE_SAVED.get(view);
        if (saved == null || !saved.applied) return;
        if (saved.font != null) view.setTypeface(saved.font);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, saved.size);
        view.setLetterSpacing(saved.spacing);
        view.setTextColor(saved.color);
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

    private static void centerShadeHeader(TextView view) {
        if (!"oplus_date".equals(idName(view))) return;
        if (!insideShadeHeader(view)) return;
        HeaderState state = HEADER_STATE.get(view);
        if (state == null) {
            state = new HeaderState();
            state.gravity = view.getGravity();
            state.translationX = view.getTranslationX();
            // Re-centre before every frame, so the first visible frame is already centred.
            view.getViewTreeObserver().addOnPreDrawListener(() -> {
                layoutHeader(view);
                return true;
            });
            HEADER_STATE.put(view, state);
        }
        int target = Gravity.CENTER_HORIZONTAL | (state.gravity & Gravity.VERTICAL_GRAVITY_MASK);
        if (view.getGravity() != target) view.setGravity(target);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null) {
            if (!state.widthApplied) { state.width = lp.width; state.widthApplied = true; }
            if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                view.setLayoutParams(lp);
            }
        }
        state.applied = true;
        layoutHeader(view);
    }

    private static void layoutHeader(TextView view) {
        HeaderState state = HEADER_STATE.get(view);
        if (state == null) return;
        if (!state.applied || !centerOn()) {
            if (view.getTranslationX() != state.translationX) view.setTranslationX(state.translationX);
            return;
        }
        if (!(view.getParent() instanceof View parent)) return;
        int pw = parent.getWidth(), w = view.getWidth();
        if (pw <= 0 || w <= 0) return;
        float target = (pw - w) / 2f - view.getLeft();
        if (Math.abs(view.getTranslationX() - target) > 0.01f) view.setTranslationX(target);
    }

    private static String formatIosDate() {
        try {
            Locale locale = Locale.getDefault();
            String pattern = "tr".equals(locale.getLanguage()) ? "d MMMM EEEE" : "EEEE, MMMM d";
            return new SimpleDateFormat(pattern, locale).format(new Date());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String formatClock(String text) {
        String s = text == null ? "" : text.trim();
        if (s.matches("0\\d:\\d\\d")) return s.substring(1);
        return null;
    }

    private static void clearRowShadow(View card) {
        View current = card;
        for (int depth = 0; current != null && depth < 6; depth++) {
            boolean row = "expandableNotificationRow".equals(idName(current))
                    || current.getClass().getSimpleName().contains("ExpandableNotificationRow");
            if (current.getElevation() != 0f || current.getTranslationZ() != 0f) {
                if (!ROW_STATE.containsKey(current))
                    ROW_STATE.put(current, new float[]{current.getElevation(), current.getTranslationZ()});
                current.setElevation(0f);
                current.setTranslationZ(0f);
            }
            if (row) break;
            ViewParent parent = current.getParent();
            if (!(parent instanceof View)) break;
            current = (View) parent;
        }
    }

    private static void applyClearTint(View view) {
        if (!(view instanceof ImageView image)) return;
        ClearState state = CLEAR_STATE.get(view);
        if (state == null) {
            state = new ClearState();
            state.filter = image.getColorFilter();
            CLEAR_STATE.put(view, state);
        }
        state.applied = true;
        image.setColorFilter(UiContext.night() ? Color.WHITE : 0xFF1C1C1E);
    }

    private static void applyClearWidth(View view) {
        try {
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp == null) return;
            int h = view.getHeight();
            if (h <= 0) h = lp.height > 0 ? lp.height : 0;
            if (h <= 0 || lp.width == h) return;
            if (!CLEAR_WIDTH.containsKey(view)) CLEAR_WIDTH.put(view, lp.width);
            lp.width = h;
            view.setLayoutParams(lp);
            view.invalidateOutline();
        } catch (Throwable ignored) {}
    }

    private static void restoreClearWidth(View view) {
        try {
            Integer original = CLEAR_WIDTH.remove(view);
            if (original == null) return;
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null && lp.width != original) {
                lp.width = original;
                view.setLayoutParams(lp);
                view.invalidateOutline();
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreClearTint(View view) {
        if (!(view instanceof ImageView image)) return;
        ClearState state = CLEAR_STATE.get(view);
        if (state == null || !state.applied) return;
        image.setColorFilter(state.filter);
        state.applied = false;
    }

    private static boolean isClearAll(View view) {
        return "clear_all".equals(idName(view)) && view instanceof ImageView;
    }

    private static boolean isGroupCountBadge(View view) {
        String id = idName(view);
        return "oplus_expand_button_pill".equals(id) || "oplus_expand_button_number".equals(id)
                || "oplus_top_right_badge_pill".equals(id) || "oplus_top_right_badge_number".equals(id);
    }

    private static boolean isBadgeNumber(View view) {
        String id = idName(view);
        return "oplus_expand_button_number".equals(id) || "oplus_top_right_badge_number".equals(id)
                || "expand_button_number".equals(id);
    }

    private static boolean isNotificationCard(View view) {
        if (!"backgroundNormal".equals(idName(view))) return false;
        int depth = 0;
        for (ViewParent p = view.getParent(); p instanceof View parent && depth < 6;
             p = parent.getParent(), depth++) {
            if ("expandableNotificationRow".equals(idName(parent))
                    || parent.getClass().getSimpleName().contains("ExpandableNotificationRow")) return true;
        }
        return false;
    }

    private static String idName(View view) {
        try {
            if (view.getId() != View.NO_ID)
                return view.getResources().getResourceEntryName(view.getId());
        } catch (Throwable ignored) {}
        return "";
    }

    private static GlassCard makeCard() { return new GlassCard(GlassCard.MODE_CARD, UiContext.night()); }
    private static GlassCard makeClearButton() { return new GlassCard(GlassCard.MODE_CLEAR, UiContext.night()); }

    private static GlassBadge makeBadge() {
        GlassBadge badge = new GlassBadge();
        badge.setShape(GradientDrawable.OVAL);
        badge.setColor(0xFFFF3B30);
        return badge;
    }

    private static void applyTracked() {
        boolean c = centerOn(), r = clearOn(), night = UiContext.night();
        for (Map.Entry<View, Drawable> entry : snapshot(NATIVE)) {
            View view = entry.getKey();
            if (view == null) continue;
            try {
                boolean clear = isClearAll(view);
                boolean badge = !clear && isGroupCountBadge(view);
                Drawable current = view.getBackground();
                if (clear) {
                    if (r) {
                        if (!(current instanceof GlassCard)) view.setBackground(makeClearButton());
                        applyClearTint(view);
                        applyClearWidth(view);
                    } else {
                        if (current instanceof Glass) view.setBackground(entry.getValue());
                        restoreClearTint(view);
                        restoreClearWidth(view);
                    }
                } else if (c) {
                    if (badge) {
                        if (!(current instanceof GlassBadge)) view.setBackground(makeBadge());
                    } else if (!(current instanceof GlassCard)) {
                        view.setBackground(makeCard());
                        clearRowShadow(view);
                    }
                } else if (current instanceof Glass) {
                    view.setBackground(entry.getValue());
                }
            } catch (Throwable ignored) {}
        }
        for (Map.Entry<View, float[]> entry : snapshot(ROW_STATE)) {
            View view = entry.getKey();
            float[] state = entry.getValue();
            if (view == null || state == null) continue;
            try {
                view.setElevation(c ? 0f : state[0]);
                view.setTranslationZ(c ? 0f : state[1]);
            } catch (Throwable ignored) {}
        }
        for (Map.Entry<TextView, ShadeSaved> entry : snapshot(SHADE_SAVED)) {
            TextView view = entry.getKey();
            if (view == null) continue;
            try {
                if (c) styleShade(view);
                else restoreShade(view);
            } catch (Throwable ignored) {}
        }
        for (Map.Entry<TextView, HeaderState> entry : snapshot(HEADER_STATE)) {
            TextView view = entry.getKey();
            if (view == null) continue;
            try {
                if (c) centerShadeHeader(view);
                else {
                    HeaderState state = HEADER_STATE.get(view);
                    if (state != null) {
                        if (view.getGravity() != state.gravity) view.setGravity(state.gravity);
                        ViewGroup.LayoutParams lp = view.getLayoutParams();
                        if (state.widthApplied && lp != null && lp.width != state.width) {
                            lp.width = state.width;
                            view.setLayoutParams(lp);
                        }
                        view.setTranslationX(state.translationX);
                        state.applied = false;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (!c) {
            restoreHidden();
            restoreAllHeaderPins();
            restoreNativeStatusBar();
        }
    }

    private static final float PIN_ICONS_CENTER_DP = 19.5f;
    private static final float PIN_DATE_CENTER_DP = 108f;

    private static void watchHeader(ViewGroup header) {
        if (!HEADER_WATCHED.add(header)) return;
        header.getViewTreeObserver().addOnDrawListener(() -> {
            try {
                applyHeaderPin(header);
            } catch (Throwable ignored) {}
        });
    }

    private static View findHeaderView(View view, String id, int depth) {
        return findViewWithId(view, id, depth, 8);
    }

    private static View findViewWithId(View view, String id, int depth, int maxDepth) {
        if (view == null || depth > maxDepth) return null;
        if (id.equals(idName(view))) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewWithId(group.getChildAt(i), id, depth + 1, maxDepth);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findClearAllButton() {
        View fallback = null;
        for (View root : windowRoots()) {
            View found = findViewWithId(root, "clear_all", 0, 30);
            if (found == null) continue;
            if (inNotificationShade(found) || insideShadeHeader(found)) return found;
            if (fallback == null) fallback = found;
        }
        return fallback;
    }

    private static float ancestorScale(View view, boolean x) {
        float s = 1f;
        for (ViewParent p = view.getParent(); p instanceof View parent; p = parent.getParent()) {
            s *= x ? parent.getScaleX() : parent.getScaleY();
        }
        return Math.abs(s) < 0.01f ? 1f : s;
    }

    private static void pinCenter(View view, float targetCenterX, float targetCenterY,
                                 boolean useX, boolean useY) {
        if (view.getWidth() <= 0 || view.getHeight() <= 0) return;
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        float curX = loc[0] + view.getWidth() / 2f;
        float curY = loc[1] + view.getHeight() / 2f;
        if (useX) {
            float dx = (targetCenterX - curX) / ancestorScale(view, true);
            if (Math.abs(dx) > 0.3f) view.setTranslationX(view.getTranslationX() + dx);
        }
        if (useY) {
            float dy = (targetCenterY - curY) / ancestorScale(view, false);
            if (Math.abs(dy) > 0.3f) view.setTranslationY(view.getTranslationY() + dy);
        }
    }

    private static void rememberHeader(View view) {
        if (HEADER_SAVED.containsKey(view)) return;
        HEADER_SAVED.put(view, new float[]{view.getTranslationX(), view.getTranslationY(),
                view.getScaleX(), view.getScaleY(), view.getPivotX(), view.getPivotY(), view.getAlpha()});
    }

    private static final float CLOCK_SIZE_SP = 88f;
    private static final float CLOCK_CENTER_DP = 155f;
    private static final Map<View, Float> CLOCK_OPEN_SCALES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, Float> CLOCK_CLOSED_YS =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Called from the shade fraction listener so the header overlays redraw during the open/close animation. */
    public static void onShadeChanged() {
        try {
            refreshShadeHold();
        } catch (Throwable ignored) {}
        invalidateOverlays();
    }

    /**
     * Keeps exactly one status strip visible. While the notification page is open our overlay row
     * owns it; when the page is gone (or closed) the native status bar comes back.
     */
    private static void refreshShadeHold() {
        if (!centerOn()) {
            restoreNativeStatusBar();
            return;
        }
        boolean held = false;
        for (ViewGroup header : new ArrayList<>(HEADER_OVERLAYS.keySet())) {
            if (header == null || !header.isAttachedToWindow() || header.getWidth() <= 0) continue;
            int[] loc = new int[2];
            header.getLocationOnScreen(loc);
            if (loc[1] <= 3 || !inOpenShadePager(header) || headerAlpha(header) <= 0.01f) continue;
            held = true;
            if (controlCenterShowing(header)) hideNativeStatusBar();
            else holdNativeStatusBar();
            hideFakeStatusLayer(header);
        }
        if (!held) restoreNativeStatusBar();
    }

    /** Reads the native clock's own open scale from its settled open state, never a constant. */
    private static float clockOpenScale(View clock) {
        float scale = clock.getScaleX();
        float ty = clock.getTranslationY();
        if (Math.abs(ty) < 0.5f && scale > 1.05f) CLOCK_OPEN_SCALES.put(clock, scale);
        return CLOCK_OPEN_SCALES.getOrDefault(clock, 0f);
    }

    private static float clockProgress(View clock) {
        float scale = clock.getScaleX();
        float ty = clock.getTranslationY();
        if (scale <= 1.05f && ty < -1f) CLOCK_CLOSED_YS.put(clock, ty);
        float openScale = clockOpenScale(clock);
        if (openScale > 1.001f) {
            float progress = (scale - 1f) / (openScale - 1f);
            return Math.max(0f, Math.min(1f, progress));
        }
        float closedY = CLOCK_CLOSED_YS.getOrDefault(clock, 0f);
        if (closedY < -1f && ty <= 0f) {
            return Math.max(0f, Math.min(1f, (ty - closedY) / -closedY));
        }
        return 0f;
    }

    private static final float STRIP_RIGHT_DP = 24f;
    private static final android.os.Handler OVERLAY_HANDLER =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static final Map<ViewGroup, HeaderOverlayView> HEADER_OVERLAYS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    /** True while the lock screen is showing; the shade overlay must not draw over its clock. */
    private static boolean keyguardLocked(Context context) {
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float clockFade(View clock) {
        if (clock == null) return 1f;
        return clamp01((clockProgress(clock) - 0.93f) / 0.07f);
    }

    private static View shadePage(View header) {
        View page = header;
        for (ViewParent p = header.getParent(); p instanceof View pv; p = pv.getParent()) {
            if ("panel_view_pager".equals(idName(pv))) return page;
            page = pv;
        }
        return null;
    }

    private static float viewAlphaUntil(View view, View stopAt) {
        float alpha = 1f;
        for (View v = view; v != null && v != stopAt; v = v.getParent() instanceof View p ? p : null) {
            alpha *= v.getAlpha() * v.getTransitionAlpha();
            if (alpha < 0.01f) return 0f;
        }
        return clamp01(alpha);
    }

    private static boolean controlCenterShowing(View header) {
        View page = shadePage(header);
        if (page == null || !(page.getParent() instanceof ViewGroup pager)) return false;
        for (int i = 0; i < pager.getChildCount(); i++) {
            View sibling = pager.getChildAt(i);
            if (sibling == page || sibling.getVisibility() != View.VISIBLE || sibling.getWidth() <= 0) continue;
            if (sibling.getAlpha() * sibling.getTransitionAlpha() > 0.01f) return true;
        }
        return false;
    }

    /** Matches the header date's visibility; the clock and strip never come before the shade content. */
    private static float overlayContentAlpha(View header, View host, View clock) {
        float alpha = viewAlphaUntil(header, host);
        if (alpha <= 0.01f) return 0f;
        // Keep the clock/strip rendered while the control center covers the notification page,
        // so they are already present when that page slides back into view.
        if (controlCenterShowing(header)) return clamp01(alpha);
        View date = findHeaderView(header, "oplus_date", 0);
        alpha *= date != null && date.getVisibility() == View.VISIBLE
                ? viewAlphaUntil(date, header) : clockFade(clock);
        return clamp01(alpha);
    }

    private static void invalidateOverlays() {
        for (HeaderOverlayView o : new ArrayList<>(HEADER_OVERLAYS.values())) o.refresh();
    }

    private static void scheduleOverlayTick() {
        if (!centerOn()) return;
        long now = System.currentTimeMillis();
        OVERLAY_HANDLER.removeCallbacks(OVERLAY_TICK);
        OVERLAY_HANDLER.postDelayed(OVERLAY_TICK, 60000L - now % 60000L + 50L);
    }

    private static final Runnable OVERLAY_TICK = new Runnable() {
        @Override public void run() {
            if (centerOn()) invalidateOverlays();
            scheduleOverlayTick();
        }
    };

    private static void watchHeaderOverlay(ViewGroup header, View icons, View clock) {
        HeaderOverlayView overlay = HEADER_OVERLAYS.get(header);
        if (overlay == null) {
            View page = shadePage(header);
            if (!(page instanceof ViewGroup pg)) return;
            overlay = new HeaderOverlayView(header, pg);
            try {
                pg.addView(overlay, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                HEADER_OVERLAYS.put(header, overlay);
                scheduleOverlayTick();
            } catch (Throwable ignored) {
                return;
            }
        }
        if (icons != null) overlay.icons = new java.lang.ref.WeakReference<>(icons);
        if (clock != null) overlay.clock = new java.lang.ref.WeakReference<>(clock);
    }

    /** Real child of the notification page, so pager translation/clipping/occlusion move it with the cards. */
    private static final class HeaderOverlayView extends View {
        private final java.lang.ref.WeakReference<View> header;
        private final java.lang.ref.WeakReference<View> host;
        private final ViewTreeObserver.OnPreDrawListener translationSync =
                new ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        syncHeaderTranslation();
                        syncGeometry();
                        return true;
                    }
                };
        private java.lang.ref.WeakReference<View> icons;
        private java.lang.ref.WeakReference<View> clock;
        private java.lang.ref.WeakReference<View> stackRef;
        private int pressed = -1;
        private final float[] scales = {1f, 1f, 1f};
        private ValueAnimator pressAnim;
        private boolean torchOn;
        private float lastWidth, lastHeight;
        private int lastBaseline, lastNight, lastTorch, lastHasRow, lastLocked;

        HeaderOverlayView(View header, View host) {
            super(header.getContext());
            this.header = new java.lang.ref.WeakReference<>(header);
            this.host = new java.lang.ref.WeakReference<>(host);
            setWillNotDraw(false);
            setClickable(false);
            setLongClickable(false);
            setFocusable(false);
            setFocusableInTouchMode(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(translationSync);
            syncHeaderTranslation();
        }

        @Override protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(translationSync);
            super.onDetachedFromWindow();
        }

        private void syncHeaderTranslation() {
            View h = header.get();
            if (h == null) return;
            float tx = h.getTranslationX();
            if (getTranslationX() != tx) setTranslationX(tx);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!centerOn()) return false;
            int action = event.getActionMasked();
            float x = event.getX(), y = event.getY();
            if (action == MotionEvent.ACTION_DOWN) {
                int hit = hitButton(x, y);
                if (hit < 0) return false;
                pressed = hit;
                animatePress(hit, PRESS_SCALE, 90L, new DecelerateInterpolator());
                return true;
            }
            if (pressed < 0) return false;
            if (action == MotionEvent.ACTION_MOVE) {
                if (hitButton(x, y) != pressed) releasePress(160L);
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                int which = pressed;
                releasePress(240L);
                if (hitButton(x, y) == which) performButton(which);
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                releasePress(160L);
                return true;
            }
            return true;
        }

        private void releasePress(long duration) {
            int which = pressed;
            pressed = -1;
            animatePress(which, 1f, duration, new OvershootInterpolator(2.5f));
        }

        private int hitButton(float x, float y) {
            Geom g = geom();
            float slop = 8f * g.d;
            if (g.hasRow && inCircle(x, y, g.clearCx, g.clearCy, g.clearR + slop)) return BTN_CLEAR;
            if (inCircle(x, y, g.camCx, g.camCy, g.bottomR + slop)) return BTN_CAMERA;
            if (inCircle(x, y, g.flashCx, g.flashCy, g.bottomR + slop)) return BTN_FLASHLIGHT;
            return -1;
        }

        private static boolean inCircle(float x, float y, float cx, float cy, float r) {
            float dx = x - cx, dy = y - cy;
            return dx * dx + dy * dy <= r * r;
        }

        private void animatePress(int which, float target, long duration,
                                  Interpolator interpolator) {
            if (which < 0 || which > 2) return;
            if (pressAnim != null) pressAnim.cancel();
            final int index = which;
            float from = scales[index];
            if (Math.abs(from - target) < 0.001f) return;
            ValueAnimator a = ValueAnimator.ofFloat(from, target);
            a.setDuration(duration);
            a.setInterpolator(interpolator);
            a.addUpdateListener(anim -> {
                scales[index] = (Float) anim.getAnimatedValue();
                invalidate();
            });
            pressAnim = a;
            a.start();
        }

        private void performButton(int which) {
            if (which == BTN_CLEAR) {
                if (clearAllNotifications()) postDelayed(this::invalidate, 350L);
            } else if (which == BTN_CAMERA) {
                // Wait for the finger to lift before the shade collapses, so no touch
                // leaks to the launcher icon underneath the camera button.
                postDelayed(this::openCamera, 180L);
            } else if (which == BTN_FLASHLIGHT) {
                toggleFlashlight();
            }
        }

        private boolean clearAllNotifications() {
            View s = stack();
            if (s != null) {
                try {
                    s.getClass().getMethod("clearNotifications", boolean.class).invoke(s, true);
                    return true;
                } catch (Throwable ignored) {}
            }
            View button = findClearAllButton();
            return button != null && button.performClick();
        }

        private void openCamera() {
            try {
                Intent intent = new Intent("android.media.action.STILL_IMAGE_CAMERA");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                if (!startWithActivityStarter(intent)) {
                    collapseShade();
                    postDelayed(() -> {
                        try {
                            getContext().startActivity(intent);
                        } catch (Throwable ignored) {}
                    }, 350L);
                }
            } catch (Throwable ignored) {}
        }

        private void collapseShade() {
            try {
                Object sbm = getContext().getSystemService(Context.STATUS_BAR_SERVICE);
                if (sbm != null) sbm.getClass().getMethod("collapsePanels").invoke(sbm);
            } catch (Throwable ignored) {}
        }

        /** Uses SystemUI's own ActivityStarter so the shade collapses and the camera comes to front. */
        private boolean startWithActivityStarter(Intent intent) {
            try {
                ClassLoader loader = getContext().getClassLoader();
                Class<?> dex = loader.loadClass("com.android.systemui.DependencyEx");
                java.lang.reflect.Field instance = dex.getDeclaredField("sDependency");
                instance.setAccessible(true);
                Object holder = instance.get(null);
                if (holder == null) return false;
                Class<?> starterType = loader.loadClass("com.android.systemui.plugins.ActivityStarter");
                Object starter = dex.getMethod("getDependency", Class.class).invoke(holder, starterType);
                if (starter == null) return false;
                starterType.getMethod("startActivity", Intent.class, boolean.class)
                        .invoke(starter, intent, true);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private void toggleFlashlight() {
            try {
                CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
                if (cm == null) return;
                String chosen = null;
                for (String id : cm.getCameraIdList()) {
                    CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                    if (!Boolean.TRUE.equals(cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) continue;
                    if (chosen == null) chosen = id;
                    Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        chosen = id;
                        break;
                    }
                }
                if (chosen == null) return;
                boolean next = !torchOn;
                cm.setTorchMode(chosen, next);
                torchOn = next;
                invalidate();
            } catch (Throwable ignored) {}
        }

        private void syncGeometry() {
            if (!centerOn() || !isAttachedToWindow()) return;
            Geom g = geom();
            int baseline = Math.round(g.titleBaseline);
            int night = UiContext.night() ? 1 : 0;
            int torch = torchOn ? 1 : 0;
            int hasRow = g.hasRow ? 1 : 0;
            int locked = keyguardLocked(getContext()) ? 1 : 0;
            if (g.width != lastWidth || g.height != lastHeight || baseline != lastBaseline
                    || night != lastNight || torch != lastTorch || hasRow != lastHasRow
                    || locked != lastLocked) {
                lastWidth = g.width;
                lastHeight = g.height;
                lastBaseline = baseline;
                lastNight = night;
                lastTorch = torch;
                lastHasRow = hasRow;
                lastLocked = locked;
                invalidate();
            }
        }

        private static final class Geom {
            boolean hasRow;
            float titleBaseline, clearCx, clearCy, clearR;
            float camCx, camCy, flashCx, flashCy, bottomR;
            float width, height, d;
        }

        private Geom geom() {
            Geom g = new Geom();
            DisplayMetrics dm = getResources().getDisplayMetrics();
            g.d = dm.density;
            g.width = getWidth() > 0 ? getWidth() : dm.widthPixels;
            g.height = getHeight() > 0 ? getHeight() : dm.heightPixels;
            float d = g.d;
            g.clearR = CLEAR_DIAMETER_DP * 0.5f * d;
            g.bottomR = BOTTOM_DIAMETER_DP * 0.5f * d;
            g.clearCx = g.width - TITLE_SIDE_DP * d - g.clearR;
            g.camCx = g.width - BOTTOM_SIDE_DP * d - g.bottomR;
            g.flashCx = BOTTOM_SIDE_DP * d + g.bottomR;
            g.camCy = g.flashCy = g.height - BOTTOM_CENTER_FROM_BOTTOM_DP * d;
            float top = topRowTop();
            if (top > 0f) {
                g.hasRow = true;
                g.titleBaseline = Math.max(top - TITLE_GAP_DP * d, TITLE_MIN_Y_DP * d);
                g.clearCy = g.titleBaseline - CLEAR_LIFT_DP * d;
            }
            return g;
        }

        private float topRowTop() {
            View s = stack();
            if (!(s instanceof ViewGroup sg)) return -1f;
            int[] myLoc = new int[2];
            getLocationOnScreen(myLoc);
            float minTop = STACK_CLIP_TOP_DP * UiContext.density();
            for (int i = 0; i < sg.getChildCount(); i++) {
                View child = sg.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || child.getHeight() <= 0) continue;
                if (!ROW.equals(child.getClass().getName())) continue;
                int[] rl = new int[2];
                child.getLocationOnScreen(rl);
                float top = rl[1] - myLoc[1];
                if (top < minTop) top = minTop;
                return top;
            }
            return -1f;
        }

        private View stack() {
            View s = stackRef == null ? null : stackRef.get();
            if (s == null || !s.isAttachedToWindow()) {
                View page = host.get();
                s = page == null ? null
                        : findViewWithId(page, "notification_stack_scroller", 0, 16);
                if (s != null) stackRef = new java.lang.ref.WeakReference<>(s);
            }
            return s;
        }

        void refresh() {
            View h = header.get();
            if (h == null || !h.isAttachedToWindow()) return;
            int[] loc = new int[2];
            h.getLocationOnScreen(loc);
            if (loc[1] <= 3) return;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            try {
                if (!centerOn()) return;
                View h = header.get();
                View container = host.get();
                if (h == null || container == null) return;
                int[] loc = new int[2];
                h.getLocationOnScreen(loc);
                if (loc[1] <= 3 || keyguardLocked(getContext())) return;
                View row = icons == null ? null : icons.get();
                View c = clock == null ? null : clock.get();
                boolean ccShowing = controlCenterShowing(h);
                float alpha = overlayContentAlpha(h, container, c);
                if (alpha <= 0.01f && ccShowing) return;
                // The notification center strip stays fixed while the page opens; it must not
                // fade with the header date/clock, and the native bar is held hidden meanwhile.
                float stripAlpha = ccShowing ? alpha : 1f;
                DisplayMetrics dm = getResources().getDisplayMetrics();
                float density = dm.density;
                int width = getWidth() > 0 ? getWidth() : dm.widthPixels;
                int height = getHeight() > 0 ? getHeight() : dm.heightPixels;
                if (row != null && row.getWidth() > 0 && row.getHeight() > 0
                        && row.getVisibility() != View.GONE) {
                    if (!ccShowing) {
                        hideNativeStrip(row);
                        holdNativeStatusBar();
                        hideFakeStatusLayer(h);
                    }
                    float left = width - STRIP_RIGHT_DP * density - row.getWidth();
                    float top = PIN_ICONS_CENTER_DP * density - row.getHeight() / 2f;
                    int layer = canvas.saveLayerAlpha(0f, 0f, width, height,
                            Math.round(stripAlpha * 255f));
                    canvas.translate(left, top);
                    row.draw(canvas);
                    canvas.restoreToCount(layer);
                }
                boolean night = UiContext.night();
                if (alpha > 0.01f && c != null) {
                    String text = "";
                    if (c instanceof TextView t && t.getText() != null) text = t.getText().toString().trim();
                    if (!text.isEmpty()) {
                        String clockText = formatClock(text);
                        if (clockText != null) text = clockText;
                        GlassClockDraw.draw(canvas, text, width / 2f, CLOCK_CENTER_DP * density,
                                CLOCK_SIZE_SP * density, alpha, night, density, 1f);
                    }
                }
                Geom g = geom();
                float stripW = row != null && row.getWidth() > 0 ? row.getWidth() : 40f * density;
                drawStripLine(canvas, g, stripAlpha, night,
                        width - STRIP_RIGHT_DP * density - stripW / 2f,
                        Math.max(10f * density, stripW * 0.28f));
                if (alpha <= 0.01f) return;
                if (g.hasRow) {
                    drawTitle(canvas, g, alpha, night);
                    drawGlass(canvas, g.clearCx, g.clearCy, g.clearR, scales[BTN_CLEAR],
                            alpha, night);
                    drawXGlyph(canvas, g.clearCx, g.clearCy, g.d, scales[BTN_CLEAR],
                            alpha, night);
                }
                drawGlass(canvas, g.camCx, g.camCy, g.bottomR, scales[BTN_CAMERA],
                        alpha, night);
                drawCameraGlyph(canvas, g.camCx, g.camCy, g.bottomR, g.d, scales[BTN_CAMERA],
                        alpha, night);
                drawGlass(canvas, g.flashCx, g.flashCy, g.bottomR, scales[BTN_FLASHLIGHT],
                        alpha, night);
                drawFlashlightGlyph(canvas, g.flashCx, g.flashCy, g.bottomR, g.d,
                        scales[BTN_FLASHLIGHT], alpha, night, torchOn);
            } catch (Throwable ignored) {}
        }
    }

    private static final int BTN_CLEAR = 0, BTN_CAMERA = 1, BTN_FLASHLIGHT = 2;
    private static final float TITLE_SIDE_DP = 24f;
    private static final float TITLE_SIZE_SP = 17f;
    private static final float TITLE_GAP_DP = 22f;
    private static volatile boolean listTouchActive;
    private static volatile float listDownX, listDownY;

    private static final float TITLE_MIN_Y_DP = CLOCK_CENTER_DP + 63f;
    private static final float CLEAR_DIAMETER_DP = 30f;
    private static final float CLEAR_LIFT_DP = 6f;
    private static final float BOTTOM_DIAMETER_DP = 54f;
    private static final float BOTTOM_SIDE_DP = 24f;
    private static final float BOTTOM_CENTER_FROM_BOTTOM_DP = 92f;
    private static final float BOTTOM_EDGE_DP = BOTTOM_CENTER_FROM_BOTTOM_DP + BOTTOM_DIAMETER_DP / 2f + 10f;
    private static final float STRIP_LINE_Y_DP = 40f;
    private static final float STRIP_LINE_THICK_DP = 3f;
    private static final float PRESS_SCALE = 0.82f;
    private static final float GLYPH_BOUND_PAD_DP = 4f;
    private static final Paint TITLE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint GLYPH_FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint GLYPH_STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint GLYPH_CLEAR = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF GLYPH_RECT = new RectF();
    private static final Path GLYPH_PATH = new Path();
    private static GlassCard GLASS_NIGHT, GLASS_DAY;

    static {
        TITLE_PAINT.setTypeface(SEMIBOLD);
        TITLE_PAINT.setTextAlign(Paint.Align.LEFT);
        TITLE_PAINT.setLetterSpacing(-0.01f);
        GLYPH_STROKE.setStyle(Paint.Style.STROKE);
        GLYPH_STROKE.setStrokeCap(Paint.Cap.ROUND);
        GLYPH_STROKE.setStrokeJoin(Paint.Join.ROUND);
        GLYPH_CLEAR.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    private static String notificationCenterTitle() {
        String lang = Locale.getDefault().getLanguage();
        if ("tr".equals(lang)) return "Bildirim Merkezi";
        if ("zh".equals(lang)) return "通知中心";
        if ("ru".equals(lang)) return "Центр уведомлений";
        return "Notification Center";
    }

    private static int nightColor(boolean night) {
        return night ? 0xFFFFFFFF : 0xFF000000;
    }

    private static void drawTitle(Canvas canvas, HeaderOverlayView.Geom g, float alpha, boolean night) {
        TITLE_PAINT.setTextSize(TITLE_SIZE_SP * g.d);
        TITLE_PAINT.setColor(nightColor(night));
        TITLE_PAINT.setAlpha(Math.round(alpha * 255f));
        canvas.drawText(notificationCenterTitle(), TITLE_SIDE_DP * g.d, g.titleBaseline,
                TITLE_PAINT);
    }

    private static void drawStripLine(Canvas canvas, HeaderOverlayView.Geom g, float alpha,
                                      boolean night, float centerX, float half) {
        GLYPH_STROKE.setColor(nightColor(night));
        GLYPH_STROKE.setAlpha(Math.round(alpha * 0.55f * 255f));
        GLYPH_STROKE.setStrokeWidth(STRIP_LINE_THICK_DP * g.d);
        float y = STRIP_LINE_Y_DP * g.d;
        canvas.drawLine(centerX - half, y, centerX + half, y, GLYPH_STROKE);
    }

    private static GlassCard glassFor(boolean night) {
        if (night) {
            if (GLASS_NIGHT == null) GLASS_NIGHT = new GlassCard(GlassCard.MODE_CLEAR, true);
            return GLASS_NIGHT;
        }
        if (GLASS_DAY == null) GLASS_DAY = new GlassCard(GlassCard.MODE_CLEAR, false);
        return GLASS_DAY;
    }

    private static void drawGlass(Canvas canvas, float cx, float cy, float r, float scale,
                                  float alpha, boolean night) {
        float rr = r * scale;
        GlassCard glass = glassFor(night);
        glass.setAlpha(Math.round(alpha * 255f));
        glass.setBounds(Math.round(cx - rr), Math.round(cy - rr), Math.round(cx + rr),
                Math.round(cy + rr));
        glass.draw(canvas);
    }

    private static void drawXGlyph(Canvas canvas, float cx, float cy, float d, float scale,
                                   float alpha, boolean night) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        GLYPH_STROKE.setColor(nightColor(night));
        GLYPH_STROKE.setAlpha(Math.round(alpha * 255f));
        GLYPH_STROKE.setStrokeWidth(2.1f * d);
        float arm = 5.4f * d;
        canvas.drawLine(-arm, -arm, arm, arm, GLYPH_STROKE);
        canvas.drawLine(-arm, arm, arm, -arm, GLYPH_STROKE);
        canvas.restore();
    }

    private static void drawCameraGlyph(Canvas canvas, float cx, float cy, float r, float d,
                                        float scale, float alpha, boolean night) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        float bound = r + GLYPH_BOUND_PAD_DP * d;
        int layer = canvas.saveLayer(-bound, -bound, bound, bound, null);
        GLYPH_FILL.setColor(nightColor(night));
        GLYPH_FILL.setAlpha(Math.round(alpha * 255f));
        GLYPH_RECT.set(-10.2f * d, -6.6f * d, 10.2f * d, 7.4f * d);
        canvas.drawRoundRect(GLYPH_RECT, 3.2f * d, 3.2f * d, GLYPH_FILL);
        GLYPH_RECT.set(-4f * d, -9.3f * d, 4f * d, -5.8f * d);
        canvas.drawRoundRect(GLYPH_RECT, 1.9f * d, 1.9f * d, GLYPH_FILL);
        canvas.drawCircle(0f, 0.5f * d, 4.1f * d, GLYPH_CLEAR);
        canvas.drawCircle(5.7f * d, -3f * d, 0.85f * d, GLYPH_CLEAR);
        canvas.drawCircle(0f, 0.5f * d, 2.5f * d, GLYPH_FILL);
        canvas.restoreToCount(layer);
        canvas.restore();
    }

    private static void drawFlashlightGlyph(Canvas canvas, float cx, float cy, float r, float d,
                                            float scale, float alpha, boolean night, boolean on) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        float bound = r + GLYPH_BOUND_PAD_DP * d;
        int layer = canvas.saveLayer(-bound, -bound, bound, bound, null);
        GLYPH_FILL.setColor(on ? 0xFFFFC83D : nightColor(night));
        GLYPH_FILL.setAlpha(Math.round(alpha * 255f));
        GLYPH_RECT.set(-6.4f * d, -10.2f * d, 6.4f * d, -7.2f * d);
        canvas.drawRoundRect(GLYPH_RECT, 2f * d, 2f * d, GLYPH_FILL);
        Path p = GLYPH_PATH;
        p.reset();
        p.moveTo(-6f * d, -6.4f * d);
        p.lineTo(6f * d, -6.4f * d);
        p.quadTo(3.4f * d, -5.4f * d, 3f * d, -3.2f * d);
        p.lineTo(3f * d, 6.8f * d);
        p.quadTo(3f * d, 9.8f * d, 0f, 9.8f * d);
        p.quadTo(-3f * d, 9.8f * d, -3f * d, 6.8f * d);
        p.lineTo(-3f * d, -3.2f * d);
        p.quadTo(-3.4f * d, -5.4f * d, -6f * d, -6.4f * d);
        p.close();
        canvas.drawPath(p, GLYPH_FILL);
        GLYPH_RECT.set(-1.5f * d, -4.6f * d, 1.5f * d, -0.4f * d);
        canvas.drawRoundRect(GLYPH_RECT, 1.5f * d, 1.5f * d, GLYPH_CLEAR);
        canvas.drawCircle(0f, -1.7f * d, 0.95f * d, GLYPH_FILL);
        canvas.restoreToCount(layer);
        canvas.restore();
    }

    private static float headerAlpha(View header) {
        float alpha = 1f;
        for (View v = header; v != null; v = v.getParent() instanceof View p ? p : null) {
            alpha *= v.getAlpha();
            if (alpha < 0.01f) return 0f;
        }
        return alpha;
    }

    private static final android.os.Handler STATUS_BAR_HANDLER =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static java.lang.ref.WeakReference<View> sNativeStatusBar =
            new java.lang.ref.WeakReference<>(null);
    private static boolean sNativeStatusBarHidden;
    private static final Map<View, Integer> NATIVE_STRIP_VISIBILITY =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, Float> FAKE_STATUS_ALPHA =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Runnable RESTORE_NATIVE_STATUS_BAR = NotificationCenter::restoreNativeStatusBar;

    private static void setVisibilityInternal(View view, int visibility) {
        INTERNAL.set(Boolean.TRUE);
        try {
            view.setVisibility(visibility);
        } finally {
            INTERNAL.remove();
        }
    }

    /** Hides the native header strip while the root-overlay copy is visible. */
    private static void hideNativeStrip(View icons) {
        if (icons == null) return;
        if (!NATIVE_STRIP_VISIBILITY.containsKey(icons)) {
            NATIVE_STRIP_VISIBILITY.put(icons, icons.getVisibility());
        }
        if (icons.getVisibility() != View.INVISIBLE) {
            setVisibilityInternal(icons, View.INVISIBLE);
        }
    }

    private static void restoreNativeStrip() {
        for (Map.Entry<View, Integer> entry : snapshot(NATIVE_STRIP_VISIBILITY)) {
            View view = entry.getKey();
            Integer visibility = entry.getValue();
            if (view == null || visibility == null) continue;
            try {
                if (view.getVisibility() == View.INVISIBLE) {
                    setVisibilityInternal(view, visibility);
                }
            } catch (Throwable ignored) {}
        }
        NATIVE_STRIP_VISIBILITY.clear();
    }

    /** Hides ColorOS's own status bar while the shade is drawn so only the pinned header row shows. */
    private static void hideNativeStatusBar() {
        View bar = sNativeStatusBar.get();
        if (bar == null || !bar.isAttachedToWindow()) {
            if (bar != null && sNativeStatusBarHidden) {
                try {
                    if (bar.getAlpha() <= 0.01f) bar.setAlpha(1f);
                } catch (Throwable ignored) {}
            }
            sNativeStatusBarHidden = false;
            bar = findNativeStatusBar();
            if (bar == null) return;
            sNativeStatusBar = new java.lang.ref.WeakReference<>(bar);
        }
        try {
            // Hide only a bar that is visible. If SystemUI has already faded the bar out,
            // leave it alone so a later restore can never write back a zero alpha.
            if (bar.getAlpha() > 0.01f) {
                bar.setAlpha(0f);
                sNativeStatusBarHidden = true;
            }
        } catch (Throwable ignored) {}
        STATUS_BAR_HANDLER.removeCallbacks(RESTORE_NATIVE_STATUS_BAR);
        STATUS_BAR_HANDLER.postDelayed(RESTORE_NATIVE_STATUS_BAR, 180L);
    }

    /** Hides ColorOS's status bar without a timed restore; used while the notification page holds our strip. */
    private static void holdNativeStatusBar() {
        View bar = sNativeStatusBar.get();
        if (bar == null || !bar.isAttachedToWindow()) {
            if (bar != null && sNativeStatusBarHidden) {
                try {
                    if (bar.getAlpha() <= 0.01f) bar.setAlpha(1f);
                } catch (Throwable ignored) {}
            }
            sNativeStatusBarHidden = false;
            bar = findNativeStatusBar();
            if (bar == null) return;
            sNativeStatusBar = new java.lang.ref.WeakReference<>(bar);
        }
        try {
            if (bar.getAlpha() > 0.01f) {
                bar.setAlpha(0f);
                sNativeStatusBarHidden = true;
            }
        } catch (Throwable ignored) {}
        STATUS_BAR_HANDLER.removeCallbacks(RESTORE_NATIVE_STATUS_BAR);
    }

    /** Hides the shade's native fake status layer (moving clock/strip ghost) while our header draws. */
    private static void hideFakeStatusLayer(View header) {
        try {
            View root = header;
            for (ViewParent up = header.getParent(); up instanceof View parent; up = parent.getParent()) {
                root = parent;
            }
            for (String id : new String[]{"simple_qs_fixed_fake_status_layout",
                    "simple_qs_fake_status_layout", "separateqs_fake_status_layout"}) {
                int res = root.getResources().getIdentifier(id, "id", "com.android.systemui");
                if (res == 0) continue;
                View layer = root.findViewById(res);
                if (layer == null) continue;
                if (!FAKE_STATUS_ALPHA.containsKey(layer)) FAKE_STATUS_ALPHA.put(layer, layer.getAlpha());
                if (layer.getAlpha() != 0f) layer.setAlpha(0f);
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreFakeStatusLayer() {
        for (Map.Entry<View, Float> entry : snapshot(FAKE_STATUS_ALPHA)) {
            View layer = entry.getKey();
            Float alpha = entry.getValue();
            if (layer == null || alpha == null) continue;
            try {
                if (layer.getAlpha() != alpha) layer.setAlpha(alpha);
            } catch (Throwable ignored) {}
        }
        FAKE_STATUS_ALPHA.clear();
    }

    private static void restoreNativeStatusBar() {
        View bar = sNativeStatusBar.get();
        if (bar != null && sNativeStatusBarHidden) {
            try {
                // Restore to the normal visible alpha, and only when the bar is still hidden.
                // SystemUI may have shown the bar itself while the shade was closing; a saved
                // alpha from mid-animation (often 0) must not be written back.
                if (bar.getAlpha() <= 0.01f) bar.setAlpha(1f);
            } catch (Throwable ignored) {}
        }
        sNativeStatusBarHidden = false;
        STATUS_BAR_HANDLER.removeCallbacks(RESTORE_NATIVE_STATUS_BAR);
        restoreNativeStrip();
        restoreFakeStatusLayer();
    }

    private static View findNativeStatusBar() {
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object instance = wmg.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = wmg.getDeclaredField("mViews");
            field.setAccessible(true);
            Object value = field.get(instance);
            if (value instanceof java.util.List<?> list) {
                synchronized (list) {
                    for (Object o : list) {
                        if (!(o instanceof View root)) continue;
                        if ("status_bar".equals(idName(root))) return root;
                        try {
                            int id = root.getResources().getIdentifier("status_bar", "id", "com.android.systemui");
                            if (id != 0) {
                                View found = root.findViewById(id);
                                if (found != null) return found;
                            }
                        } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void applyHeaderPin(ViewGroup header) {
        if (!centerOn()) {
            restoreNativeStatusBar();
            restoreHeaderPin(header);
            return;
        }
        if (!header.isAttachedToWindow() || header.getWidth() <= 0) return;
        int[] headerLoc = new int[2];
        header.getLocationOnScreen(headerLoc);
        boolean shadeActive = headerLoc[1] > 3
                && inOpenShadePager(header) && headerAlpha(header) > 0.01f;
        if (shadeActive) {
            if (controlCenterShowing(header)) hideNativeStatusBar();
            else holdNativeStatusBar();
            hideFakeStatusLayer(header);
        } else {
            restoreNativeStatusBar();
        }
        DisplayMetrics dm = header.getResources().getDisplayMetrics();
        float density = dm.density;
        View icons = findHeaderView(header, "quick_qs_status_icons", 0);
        View clock = findHeaderView(header, "qs_footer_clock", 0);
        if (clock != null) HIDE_TARGETS.add(clock);
        View strip = icons != null && icons.getVisibility() != View.GONE ? icons : null;
        if (strip != null || clock != null) watchHeaderOverlay(header, strip, clock);
        if (strip != null) {
            rememberHeader(strip);
            pinCenter(strip, 0f, PIN_ICONS_CENTER_DP * density, false, true);
            if (shadeActive) hideNativeStrip(strip);
            else restoreNativeStrip();
        }
        View date = findHeaderView(header, "oplus_date", 0);
        if (date != null && date.getVisibility() == View.VISIBLE) {
            rememberHeader(date);
            pinCenter(date, 0f, PIN_DATE_CENTER_DP * density, false, true);
            float dateAlpha = clockFade(clock);
            if (Math.abs(date.getAlpha() - dateAlpha) > 0.01f) date.setAlpha(dateAlpha);
        }
    }

    private static boolean inOpenShadePager(View header) {
        View page = shadePage(header);
        return page != null && page.isAttachedToWindow() && page.getWidth() > 0
                && page.getHeight() > 0 && page.getVisibility() == View.VISIBLE;
    }

    private static void restoreHeaderPin(ViewGroup header) {
        for (String id : new String[]{"quick_qs_status_icons", "qs_footer_clock", "oplus_date"}) {
            View view = findHeaderView(header, id, 0);
            if (view != null) restoreHeaderView(view);
        }
    }

    private static void restoreHeaderView(View view) {
        float[] saved = HEADER_SAVED.remove(view);
        if (saved == null) return;
        view.setTranslationX(saved[0]);
        view.setTranslationY(saved[1]);
        view.setScaleX(saved[2]);
        view.setScaleY(saved[3]);
        view.setPivotX(saved[4]);
        view.setPivotY(saved[5]);
        if (saved.length > 6) view.setAlpha(saved[6]);
    }

    private static void restoreAllHeaderPins() {
        for (Map.Entry<View, float[]> entry : snapshot(HEADER_SAVED)) {
            View view = entry.getKey();
            if (view != null) restoreHeaderView(view);
        }
        HIDE_TARGETS.removeIf(v -> v instanceof TextView && "qs_footer_clock".equals(idName(v)));
    }

    private static void restoreHidden() {
        INTERNAL.set(Boolean.TRUE);
        try {
            for (Map.Entry<View, Integer> entry : snapshot(HIDDEN)) {
                View view = entry.getKey();
                if (view == null) continue;
                if (shouldHide(view)) continue;
                if (view.getVisibility() == View.GONE) view.setVisibility(entry.getValue());
            }
            HIDDEN.clear();
            HIDE_TARGETS.clear();
        } finally {
            INTERNAL.remove();
        }
    }

    private static <K, V> ArrayList<Map.Entry<K, V>> snapshot(Map<K, V> map) {
        synchronized (map) {
            return new ArrayList<>(map.entrySet());
        }
    }

    private static final String CONTAINER =
            "com.android.systemui.statusbar.notification.stack.NotificationChildrenContainer";
    private static final String ROW =
            "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow";
    private static final String STACK =
            "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout";
    private static final float KEYGUARD_RESERVE_DP = 170f;
    private static final float SHADE_RESERVE_DP = 235f;
    private static final float STACK_TOP_DP = 103f;
    private static final float STACK_CLIP_TOP_DP = 229f;
    /** Lowest screen edge for keyguard cards when they are raised; keeps the clock visible. */
    private static final float CLOCK_GUARD_DP = 200f;

    private static final class StackState {
        final ViewGroup container;
        final List<View> hidden = new ArrayList<>();
        int base, total;
        String written;

        StackState(ViewGroup container) { this.container = container; }
    }

    private static final class GroupFields {
        Field attached, expanded, swiping;
    }

    private static final class RowFields {
        Field container, expanded, changing, swiping, summary;
    }

    private static final Map<Class<?>, RowFields> ROW_FIELDS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    private static GroupFields groupFields(Class<?> type) {
        GroupFields f = GROUP_FIELDS.get(type);
        if (f == null) {
            f = new GroupFields();
            f.attached = findField(type, "mAttachedChildren");
            f.expanded = findField(type, "mChildrenExpanded");
            f.swiping = findField(type, "mIsUserSwipingToExpandRow");
            GROUP_FIELDS.put(type, f);
        }
        return f;
    }

    private static RowFields rowFields(Class<?> type) {
        RowFields f = ROW_FIELDS.get(type);
        if (f == null) {
            f = new RowFields();
            f.container = findField(type, "mChildrenContainer");
            f.expanded = findField(type, "mChildrenExpanded");
            f.changing = findField(type, "mGroupExpansionChanging");
            f.swiping = findField(type, "mIsUserSwipingToExpandRow");
            f.summary = findField(type, "mIsSummaryWithChildren");
            ROW_FIELDS.put(type, f);
        }
        return f;
    }

    private static ViewGroup groupContainer(View row) {
        RowFields f = rowFields(row.getClass());
        try {
            if (f.container != null && f.container.get(row) instanceof ViewGroup group) return group;
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isSummaryRow(View row) {
        try {
            RowFields f = rowFields(row.getClass());
            return f.summary != null && f.summary.getBoolean(row);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String callString(Object target, String method) {
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String groupKey(View row) {
        try {
            Object adapter = row.getClass().getMethod("getEntryAdapter").invoke(row);
            if (adapter == null) return null;
            Object sbn = adapter.getClass().getMethod("getSbn").invoke(adapter);
            return sbn == null ? null : callString(sbn, "getGroupKey");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String rowKey(View row) { return callString(row, "getKey"); }

    private static int distinctHidden(List<View> hidden) {
        java.util.HashSet<String> keys = new java.util.HashSet<>();
        int unknown = 0;
        for (View row : hidden) {
            String key = row == null ? null : rowKey(row);
            if (key == null) unknown++;
            else keys.add(key);
        }
        return keys.size() + unknown;
    }

    private static int groupSize(ViewGroup container) {
        try {
            GroupFields f = groupFields(container.getClass());
            if (f.attached != null && f.attached.get(container) instanceof List<?> list) {
                int n = 0;
                for (Object o : list) if (o instanceof View v && v.getVisibility() != View.GONE) n++;
                if (n > 0) return n;
            }
            int n = 0;
            for (int i = 0; i < container.getChildCount(); i++)
                if (container.getChildAt(i).getVisibility() != View.GONE) n++;
            return n;
        } catch (Throwable ignored) {
            return container.getChildCount();
        }
    }

    private static int effectiveCount(ViewGroup container) {
        Integer total = STACK_TOTAL.get(container);
        return total != null ? total : groupSize(container);
    }

    private static boolean isCollapsedGroup(ViewGroup container, View row) {
        try {
            GroupFields f = groupFields(container.getClass());
            if (f.expanded != null && f.expanded.getBoolean(container)) return false;
            if (f.swiping != null && f.swiping.getBoolean(container)) return false;
            if (row != null) {
                RowFields rf = rowFields(row.getClass());
                if (rf.expanded != null && rf.expanded.getBoolean(row)) return false;
                if (rf.changing != null && rf.changing.getBoolean(row)) return false;
                if (rf.swiping != null && rf.swiping.getBoolean(row)) return false;
            }
            return groupSize(container) >= 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void setRowVisible(View row, boolean visible) {
        int target = visible ? View.VISIBLE : View.GONE;
        if (row.getVisibility() == target) return;
        INTERNAL.set(Boolean.TRUE);
        try {
            row.setVisibility(target);
        } finally {
            INTERNAL.remove();
        }
    }

    private static void restoreStack(StackState state) {
        for (View child : state.hidden) if (child != null) setRowVisible(child, true);
        STACK_TOTAL.remove(state.container);
    }

    private static void restoreHiddenStacks() {
        for (Map.Entry<View, StackState> entry : snapshot(STACK_STATES)) {
            restoreStack(entry.getValue());
            STACK_STATES.remove(entry.getKey());
        }
    }

    /** ColorOS shows the newest child as a separate row above the bundle summary row; merge it into the stack. */
    private static void syncStackRows(ViewGroup stack) {
        if (!centerOn()) {
            restoreHiddenStacks();
            return;
        }
        for (Map.Entry<View, StackState> entry : snapshot(STACK_STATES)) {
            View summary = entry.getKey();
            StackState state = entry.getValue();
            String key = summary == null ? null : groupKey(summary);
            boolean active = summary != null && summary.getParent() == stack && key != null
                    && isCollapsedGroup(state.container, summary) && groupSize(state.container) >= 1;
            if (active) {
                state.hidden.removeIf(child -> child == null || child.getParent() != stack
                        || !key.equals(groupKey(child)) || child.getVisibility() != View.GONE);
            }
            if (!active || state.hidden.isEmpty()) {
                restoreStack(state);
                STACK_STATES.remove(summary);
            }
        }
        for (int i = 0; i < stack.getChildCount(); i++) {
            View summary = stack.getChildAt(i);
            if (summary.getVisibility() != View.VISIBLE || !ROW.equals(summary.getClass().getName())
                    || !isSummaryRow(summary)) continue;
            ViewGroup container = groupContainer(summary);
            if (container == null || !isCollapsedGroup(container, summary) || groupSize(container) < 1)
                continue;
            String key = groupKey(summary);
            if (key == null) continue;
            StackState state = STACK_STATES.get(summary);
            List<View> pending = new ArrayList<>();
            for (int j = 0; j < stack.getChildCount(); j++) {
                View other = stack.getChildAt(j);
                if (other != summary && other.getVisibility() == View.VISIBLE
                        && ROW.equals(other.getClass().getName()) && !isSummaryRow(other)
                        && key.equals(groupKey(other))
                        && (state == null || !state.hidden.contains(other))) pending.add(other);
            }
            if (state == null && pending.isEmpty()) continue;
            if (state == null) {
                state = new StackState(container);
                STACK_STATES.put(summary, state);
            }
            for (View other : pending) {
                setRowVisible(other, false);
                state.hidden.add(other);
            }
            TextView badge = findBadge(container, 0);
            String text = badge == null || badge.getText() == null ? "" : badge.getText().toString().trim();
            if (!text.equals(state.written)) {
                try {
                    state.base = Integer.parseInt(text);
                } catch (NumberFormatException ignored) {
                    state.base = groupSize(container);
                }
            }
            state.total = state.base + distinctHidden(state.hidden);
            state.written = BadgeText.label(state.total);
            STACK_TOTAL.put(container, state.total);
            if (badge != null && !state.written.contentEquals(badge.getText())) badge.setText(state.written);
        }
    }

    /** Keeps the stack anchored to the bottom on every frame while the shade expands or scrolls. */
    private static void watchStack(final ViewGroup stack) {
        if (!STACK_WATCHED.add(stack)) return;
        stack.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                try {
                    if (centerOn()) alignStackBottom(stack);
                    else {
                        if (stack.getTranslationY() != 0f) stack.setTranslationY(0f);
                        SCROLL_RANGES.remove(stack);
                    }
                } catch (Throwable ignored) {}
                return true;
            }
        });
    }

    private static void layoutStack(ViewGroup stack) {
        if (!centerOn()) {
            stack.setTranslationY(0f);
            stack.setClipBounds(null);
            SCROLL_RANGES.remove(stack);
            restoreHiddenStacks();
            return;
        }
        STACK_LOCKED.put(stack, keyguardLocked(stack));
        syncStackRows(stack);
        alignStackBottom(stack);
    }

    /**
     * Keeps the cards inside the visible viewport (below the clock, above the bottom reserve).
     * The stack keeps its native height so ColorOS can lay out expanded groups; the viewport is
     * trimmed with clip bounds and the scroll range is limited to the same bottom edge.
     */
    private static void alignStackBottom(ViewGroup stack) {
        int screenHeight = stack.getRootView().getHeight();
        if (screenHeight <= 0 || stack.getHeight() <= 0) return;
        Boolean locked = STACK_LOCKED.get(stack);
        float reserve = (locked != null ? locked : keyguardLocked(stack))
                ? KEYGUARD_RESERVE_DP : SHADE_RESERVE_DP;
        float density = UiContext.density();
        int topInset = Math.round(STACK_TOP_DP * density);
        int wantBottom = Math.max(1, Math.round(screenHeight - reserve * density));
        int bottomEdge = Math.max(wantBottom, Math.round(screenHeight - BOTTOM_EDGE_DP * density));
        int[] loc = new int[2];
        stack.getLocationOnScreen(loc);
        int baseTop = loc[1] - Math.round(stack.getTranslationY());
        float tr = topInset - baseTop;
        if (Math.abs(stack.getTranslationY() - tr) > 0.5f) stack.setTranslationY(tr);
        float contentBottom = Float.NEGATIVE_INFINITY, contentTop = Float.POSITIVE_INFINITY;
        for (int i = 0; i < stack.getChildCount(); i++) {
            View child = stack.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || !ROW.equals(child.getClass().getName())) continue;
            float top = topInset + child.getTop() + child.getTranslationY();
            contentTop = Math.min(contentTop, top);
            float visualBottom = child.getHeight();
            if (isSummaryRow(child)) {
                ViewGroup container = groupContainer(child);
                if (container != null && isCollapsedGroup(container, child)) {
                    RectF front = frontRect(child, container);
                    if (front.height() > 0f) visualBottom = front.bottom + 18f * density;
                } else if (container != null) {
                    float bottom = 0f;
                    for (int j = 0; j < container.getChildCount(); j++) {
                        View kid = container.getChildAt(j);
                        if (kid.getVisibility() != View.VISIBLE) continue;
                        bottom = Math.max(bottom, visibleBottom(kid, child));
                    }
                    if (bottom > 0f) visualBottom = bottom;
                }
            }
            contentBottom = Math.max(contentBottom, top + visualBottom);
        }
        int osy = ownScrollY(stack);
        float finalTr = tr;
        if (osy <= 0 && contentBottom > 0f && contentBottom < wantBottom - 1f) {
            finalTr = tr + (wantBottom - contentBottom);
        }
        // The keyguard raise translates the stack up by the lock margin. Keep the content below
        // the clock there, so a taller (or not yet grouped) list does not cover the clock.
        float shift = lockShift(stack);
        if (shift < 0f && contentTop < Float.POSITIVE_INFINITY) {
            float guard = Math.round(CLOCK_GUARD_DP * density);
            float contentTopScreen = baseTop + finalTr + shift + (contentTop - topInset);
            if (contentTopScreen < guard) finalTr += guard - contentTopScreen;
        }
        if (Math.abs(stack.getTranslationY() - finalTr) > 0.5f) stack.setTranslationY(finalTr);
        // The range is measured only at the scroll top, before any elastic displacement.
        if (osy == 0 && contentBottom > 0f) {
            SCROLL_RANGES.put(stack, Math.max(0, Math.round(contentBottom - bottomEdge)));
        }
        int clipScreenTop = Math.round((shift < 0f ? CLOCK_GUARD_DP : STACK_CLIP_TOP_DP) * density);
        int stackScreenTop = Math.round(topInset + (finalTr - tr) + (shift < 0f ? shift : 0f));
        int clipLocalTop = clipScreenTop - stackScreenTop;
        int clipLocalBottom = bottomEdge - stackScreenTop;
        Rect clip = new Rect(0, Math.max(0, clipLocalTop), stack.getWidth(),
                Math.min(stack.getHeight(), clipLocalBottom));
        if (stack.getWidth() > 0 && stack.getHeight() > 0 && clip.top < clip.bottom) {
            if (!clip.equals(stack.getClipBounds())) stack.setClipBounds(clip);
        } else if (stack.getClipBounds() != null) {
            stack.setClipBounds(null);
        }
    }

    private static final Map<View, Integer> SCROLL_RANGES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile ViewGroup scrollStack;

    /** True when the finger moves mostly vertically and the list can still scroll that way. */
    private static boolean isListDrag(ViewGroup stack, MotionEvent ev, float downX, float downY) {
        float dx = Math.abs(ev.getX() - downX);
        float dy = Math.abs(ev.getY() - downY);
        return dy > dx && dy > 4f && listCanScroll(stack, ev.getY() - downY);
    }

    /** True when the notification list can still consume a vertical drag in this direction. */
    private static boolean listCanScroll(ViewGroup stack, float fingerDy) {
        Integer range = SCROLL_RANGES.get(stack);
        if (range == null || range <= 0) return false;
        int osy = ownScrollY(stack);
        return fingerDy < 0f ? osy < range : osy > 0;
    }

    /** Bottom of a visible view subtree, in coordinates relative to {@code ancestor}. */
    private static float visibleBottom(View view, View ancestor) {
        float y = 0f;
        for (View v = view; v != null && v != ancestor; v = v.getParent() instanceof View p ? p : null) {
            y += v.getTop() + v.getTranslationY();
        }
        float bottom = y + view.getHeight();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View kid = group.getChildAt(i);
                if (kid.getVisibility() != View.VISIBLE) continue;
                bottom = Math.max(bottom, visibleBottom(kid, ancestor));
            }
        }
        return bottom;
    }

    private static Method OWN_SCROLL;
    private static int ownScrollY(ViewGroup stack) {
        try {
            Method m = OWN_SCROLL;
            if (m == null) {
                m = stack.getClass().getMethod("getOwnScrollY");
                OWN_SCROLL = m;
            }
            Object value = m.invoke(stack);
            return value instanceof Integer i ? i : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean keyguardLocked(View view) {
        try {
            KeyguardManager km = (KeyguardManager) view.getContext()
                    .getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int layerGap() {
        return Math.round(5f * UiContext.density());
    }

    private static int stackDepth(ViewGroup container) {
        int count = effectiveCount(container);
        return count <= 2 ? 0 : Math.min(count - 1, 2);
    }

    private static int stackTail(ViewGroup container) {
        return layerGap() * stackDepth(container);
    }

    private static View firstVisible(ViewGroup container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.getVisibility() != View.GONE) return child;
        }
        return null;
    }

    private static void offsetTo(View view, View ancestor, int[] out) {
        int x = 0, y = 0;
        for (View v = view; v != null && v != ancestor; v = v.getParent() instanceof View p ? p : null) {
            x += v.getLeft();
            y += v.getTop();
        }
        out[0] = x;
        out[1] = y;
    }

    /** Bounds of the front card in row coordinates. */
    private static RectF frontRect(View row, ViewGroup container) {
        int[] off = new int[2];
        offsetTo(container, row, off);
        View front = firstVisible(container);
        RectF r = new RectF();
        if (front != null && front.getWidth() > 0 && front.getHeight() > 0) {
            r.set(off[0] + front.getLeft(), off[1] + front.getTop(),
                    off[0] + front.getRight(), off[1] + front.getBottom());
        } else {
            int tail = stackTail(container);
            r.set(off[0] + container.getPaddingLeft(), off[1] + container.getPaddingTop(),
                    off[0] + container.getWidth() - container.getPaddingRight(),
                    off[1] + Math.max(container.getHeight() - tail, container.getPaddingTop()));
        }
        return r;
    }

    private static void syncStackForeground(View row) {
        try {
            ViewGroup container = groupContainer(row);
            boolean collapsed = centerOn() && container != null && isCollapsedGroup(container, row);
            Drawable foreground = row.getForeground();
            if (collapsed) {
                if (!(foreground instanceof StackForeground)) row.setForeground(new StackForeground(row));
            } else if (foreground instanceof StackForeground) {
                row.setForeground(null);
            }
            if (centerOn() && container != null) {
                View header = findViewWithId(row, "oplus_notification_expand_group_header", 0, 10);
                if (header != null) {
                    if (collapsed) hideNow(header);
                    else if (HIDDEN.containsKey(header)) restoreHiddenView(header);
                }
            }
        } catch (Throwable ignored) {}
    }

    /** Foreground overlay on a collapsed group row: rear glass layers and the count badge. */
    private static final class StackForeground extends Drawable {
        private final java.lang.ref.WeakReference<View> rowRef;

        StackForeground(View row) { rowRef = new java.lang.ref.WeakReference<>(row); }

        @Override public void draw(Canvas canvas) {
            View row = rowRef.get();
            if (row == null || !centerOn()) return;
            ViewGroup container = groupContainer(row);
            if (container == null || !isCollapsedGroup(container, row)) return;
            RectF base = frontRect(row, container);
            if (base.width() <= 0 || base.height() <= 0) return;
            drawStackBacking(base, container, canvas);
            drawStackBadge(base, container, canvas);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void drawStackBacking(RectF base, ViewGroup container, Canvas canvas) {
        int depth = stackDepth(container);
        if (depth <= 0) return;
        float d = UiContext.density();
        float gap = layerGap();
        int save = canvas.save();
        canvas.clipRect(base.left, base.bottom, base.right, base.bottom + gap * depth + 1f);
        boolean night = UiContext.night();
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, d));
        float radius = 28f * d;
        for (int layer = depth; layer >= 1; layer--) {
            float scale = 1f - 0.04f * layer;
            float inset = base.width() * (1f - scale) / 2f;
            float bottom = base.bottom + gap * layer;
            RectF r = new RectF(base.left + inset, bottom - base.height() * scale,
                    base.right - inset, bottom);
            fill.setColor(night ? (layer == 1 ? 0xFF3A3A45 : 0xFF2A2A33)
                    : (layer == 1 ? 0xFFECECF2 : 0xFFDCDCE4));
            canvas.drawRoundRect(r, radius, radius, fill);
            rim.setColor(night ? 0x66FFFFFF : 0x88FFFFFF);
            canvas.drawRoundRect(r, radius, radius, rim);
        }
        canvas.restoreToCount(save);
    }

    private static void drawStackBadge(RectF base, ViewGroup container, Canvas canvas) {
        int count = effectiveCount(container);
        if (count < 2 || findBadge(container, 0) != null) return;
        String text = BadgeText.label(count);
        float d = UiContext.density();
        float radius = 10.5f * d;
        float cx = base.right - 16f * d;
        float cy = base.top + 16f * d;
        Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        circle.setColor(0xFFFF3B30);
        canvas.drawCircle(cx, cy, radius, circle);
        Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
        digits.setColor(Color.WHITE);
        digits.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        digits.setTextAlign(Paint.Align.CENTER);
        digits.setTextSize(11f * d);
        Paint.FontMetrics fm = digits.getFontMetrics();
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, digits);
    }

    private static TextView findBadge(View view, int depth) {
        if (depth > 6) return null;
        if (view instanceof TextView tv && isBadgeNumber(tv) && tv.getVisibility() == View.VISIBLE) {
            CharSequence text = tv.getText();
            if (text != null && text.length() > 0) return tv;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findBadge(group.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void styleBadgeNumber(TextView view, Object[] args) {
        if (args != null && args.length > 0 && args[0] instanceof CharSequence text) {
            try {
                args[0] = BadgeText.label(Integer.parseInt(text.toString().trim()));
            } catch (NumberFormatException ignored) {}
        }
        Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
        if (view.getTypeface() != bold) view.setTypeface(bold);
        if (view.getCurrentTextColor() != Color.WHITE) view.setTextColor(Color.WHITE);
        if (Math.abs(view.getTextSize() - TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f,
                view.getResources().getDisplayMetrics())) > 0.5f) view.setTextSize(11f);
    }

    private static final class GlassBadge extends GradientDrawable implements Glass {}

    /** iOS 27 Liquid Glass surface: 28dp round glass fill, top sheen and lit rim. */
    private static final class GlassCard extends Drawable implements Glass {
        static final int MODE_CARD = 0, MODE_CLEAR = 1;
        final int mode;
        final boolean night;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF(), rimRect = new RectF();
        private final Path path = new Path(), rimPath = new Path();
        private int alpha = 255;
        private ColorFilter filter;
        private int cachedW, cachedH;
        private float cachedTop;

        GlassCard(int mode, boolean night) {
            this.mode = mode;
            this.night = night;
            rim.setStyle(Paint.Style.STROKE);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty() || alpha <= 0) return;
            float d = UiContext.density();
            boolean oval = mode == MODE_CLEAR;
            float radius = oval ? Math.min(b.width(), b.height()) * 0.5f : 28f * d;
            ensure(b);
            if (filter != null) {
                fill.setColorFilter(filter);
                sheen.setColorFilter(filter);
                rim.setColorFilter(filter);
            }
            rect.set(b.left, b.top, b.right, b.bottom);
            path.reset();
            path.addRoundRect(rect, radius, radius, Path.Direction.CW);
            fill.setAlpha(alpha);
            canvas.drawPath(path, fill);
            int save = canvas.save();
            canvas.clipPath(path);
            sheen.setAlpha(alpha);
            canvas.drawRect(b, sheen);
            canvas.restoreToCount(save);
            float stroke = Math.max(1f, d);
            rim.setStrokeWidth(stroke);
            rim.setAlpha(alpha);
            float in = stroke * 0.5f;
            rimRect.set(b.left + in, b.top + in, b.right - in, b.bottom - in);
            rimPath.reset();
            rimPath.addRoundRect(rimRect, Math.max(0f, radius - in), Math.max(0f, radius - in), Path.Direction.CW);
            canvas.drawPath(rimPath, rim);
        }

        private void ensure(Rect b) {
            if (cachedW == b.width() && cachedH == b.height() && cachedTop == b.top
                    && fill.getShader() != null) return;
            cachedW = b.width();
            cachedH = b.height();
            cachedTop = b.top;
            float t = b.top, bo = b.bottom;
            float sheenEnd = mode == MODE_CLEAR ? t + b.height() * 0.72f : t + b.height() * 0.52f;
            int top, bottom, sheenTop;
            if (mode == MODE_CLEAR) {
                if (night) {
                    top = 0x47FFFFFF; bottom = 0x1FFFFFFF; sheenTop = 0x38FFFFFF;
                    rim.setShader(rimGradient(b, 0x99FFFFFF, 0x2EFFFFFF, 0x40FFFFFF));
                } else {
                    top = 0x99FFFFFF; bottom = 0x5CFFFFFF; sheenTop = 0x66FFFFFF;
                    rim.setShader(rimGradient(b, 0xCCFFFFFF, 0x33FFFFFF, 0x66FFFFFF));
                }
            } else if (night) {
                top = 0xA83A3A45; bottom = 0x8F1A1A21; sheenTop = 0x3AFFFFFF;
                rim.setShader(rimGradient(b, 0xB8FFFFFF, 0x2EFFFFFF, 0x59FFFFFF));
            } else {
                top = 0xD9FFFFFF; bottom = 0xB3ECECF2; sheenTop = 0x66FFFFFF;
                rim.setShader(rimGradient(b, 0xE6FFFFFF, 0x4DFFFFFF, 0x3DFFFFFF));
            }
            fill.setShader(new LinearGradient(0, t, 0, bo, top, bottom, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(0, t, 0, sheenEnd, sheenTop, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        private static Shader rimGradient(Rect b, int top, int mid, int bottom) {
            return new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{top, mid, bottom}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override public void setAlpha(int value) {
            if (alpha != value) { alpha = value; invalidateSelf(); }
        }
        @Override public int getAlpha() { return alpha; }
        @Override public void setColorFilter(ColorFilter f) { filter = f; invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
