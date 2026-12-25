package io.github.tr1ckyv2.coloriser17;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Replaces the ColorOS 17 Control Center content with an iOS-style panel.
 * The original view tree stays attached and keeps its swipe/touch handler; the native children
 * are only drawn invisible while the custom overlay (a child of the same root) hosts the panel.
 */
public final class IosQuickSettingsHook {
    private static final String COMPONENT = "com.oplus.systemui.plugins.qs.OplusQSRootViewComponent";
    private static final String ROOT_VIEW = "com.oplus.systemui.plugins.qs.OplusQSRootView";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<ViewGroup, IosControlCenterView> OVERLAYS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, Integer> NATIVE_VISIBILITY =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static SharedPreferences prefs;
    private static Field viewField;
    private static boolean started;

    private IosQuickSettingsHook() {}

    private static boolean enabled() {
        try {
            SharedPreferences p = prefs;
            return p != null && p.getBoolean(Protocol.IOS_CONTROL_CENTER, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void install(ClassLoader loader, SharedPreferences preferences) {
        prefs = preferences;
        try {
            if (prefs != null) {
                prefs.registerOnSharedPreferenceChangeListener(
                        (p, key) -> MAIN.post(IosQuickSettingsHook::refreshAll));
            }
        } catch (Throwable t) {
            Xp.log("iOS Quick Settings prefs listener unavailable", t);
        }
        Class<?> component = Xp.findClassIfExists(COMPONENT, loader);
        if (component == null) {
            Xp.log("iOS Quick Settings: " + COMPONENT + " not found");
            return;
        }
        try {
            viewField = Xp.findField(component, "mView");
        } catch (Throwable t) {
            Xp.log("iOS Quick Settings: mView not found", t);
            return;
        }
        boolean ok = false;
        ok |= Xp.findAndHookDeclaredMethod(component, "onViewAttached", new HookCallback() {
            @Override protected void after(HookParam param) {
                ensureFromComponent(param.thisObject);
            }
        });
        ok |= Xp.findAndHookDeclaredMethod(component, "onViewDetached", new HookCallback() {
            @Override protected void after(HookParam param) {
                detachFromComponent(param.thisObject);
            }
        });
        ok |= Xp.findAndHookDeclaredMethod(component, "updatePanelExpanded", boolean.class,
                new HookCallback() {
                    @Override protected void after(HookParam param) {
                        Object expanded = param.args.length > 0 ? param.args[0] : null;
                        if (Boolean.TRUE.equals(expanded)) ensureFromComponent(param.thisObject);
                        else refreshFromComponent(param.thisObject, false);
                    }
                });
        ok |= Xp.findAndHookDeclaredMethod(component, "setExpandedFraction", float.class,
                new HookCallback() {
                    @Override protected void after(HookParam param) {
                        float fraction = param.args.length > 0 && param.args[0] instanceof Float f
                                ? f : 0f;
                        IosControlCenterView overlay = overlayOf(param.thisObject);
                        if (overlay != null) overlay.setPanelFraction(fraction);
                    }
                });
        installTouchHooks(loader);
        Xp.log("iOS Quick Settings hook installed=" + ok);
        startPoller();
    }

    private static void installTouchHooks(ClassLoader loader) {
        for (String name : new String[]{
                "com.oplus.systemui.plugins.qs.OplusQSRootView",
                "com.oplus.systemui.separate.OplusPanelViewPager",
                "com.oplus.systemui.separate.OplusPanelViewPagerController$TouchHandler"}) {
            try {
                Class<?> cls = Xp.findClassIfExists(name, loader);
                if (cls == null) continue;
                Xp.findAndHookDeclaredMethod(cls, "onInterceptTouchEvent",
                        android.view.MotionEvent.class, new HookCallback() {
                            @Override protected void before(HookParam param) {
                                if (layersControlling()) param.setResult(Boolean.FALSE);
                            }
                        });
            } catch (Throwable t) {
                Xp.log("iOS Quick Settings touch hook skipped: " + name, t);
            }
        }
    }

    private static boolean layersControlling() {
        List<IosControlCenterView> views;
        synchronized (OVERLAYS) {
            views = new ArrayList<>(OVERLAYS.values());
        }
        for (IosControlCenterView view : views) {
            if (view.isControlling()) return true;
        }
        return false;
    }

    private static ViewGroup rootOf(Object component) {
        if (component == null || viewField == null) return null;
        try {
            Object value = viewField.get(component);
            if (value instanceof ViewGroup group) return group;
        } catch (Throwable ignored) {
            // Component not attached yet.
        }
        return null;
    }

    private static IosControlCenterView overlayOf(Object component) {
        ViewGroup root = rootOf(component);
        return root == null ? null : OVERLAYS.get(root);
    }

    private static void ensureFromComponent(Object component) {
        try {
            ViewGroup root = rootOf(component);
            if (root != null) ensureOverlay(root);
        } catch (Throwable t) {
            Xp.log("iOS Quick Settings attach failed", t);
        }
    }

    private static void detachFromComponent(Object component) {
        try {
            ViewGroup root = rootOf(component);
            if (root == null) return;
            IosControlCenterView overlay = OVERLAYS.remove(root);
            if (overlay != null) {
                restoreNative(root, overlay);
                try {
                    root.removeView(overlay);
                } catch (Throwable ignored) {
                    // Already detached.
                }
                overlay.release();
            }
            for (int i = 0; i < root.getChildCount(); i++) NATIVE_VISIBILITY.remove(root.getChildAt(i));
        } catch (Throwable t) {
            Xp.log("iOS Quick Settings detach failed", t);
        }
    }

    private static void refreshFromComponent(Object component, boolean ensure) {
        try {
            ViewGroup root = rootOf(component);
            if (root == null) return;
            if (ensure) ensureOverlay(root);
            IosControlCenterView overlay = OVERLAYS.get(root);
            if (overlay == null) return;
            if (enabled()) {
                hideNative(root, overlay);
                if (overlay.getVisibility() != View.VISIBLE) overlay.setVisibility(View.VISIBLE);
                overlay.refreshState();
                overlay.invalidate();
            } else {
                restoreNative(root, overlay);
                if (overlay.getVisibility() != View.GONE) overlay.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
            // Keep SystemUI stable.
        }
    }

    private static void ensureOverlay(ViewGroup root) {
        if (root == null) return;
        boolean want = enabled();
        IosControlCenterView overlay = OVERLAYS.get(root);
        if (!want) {
            if (overlay != null) {
                restoreNative(root, overlay);
                if (overlay.getVisibility() != View.GONE) overlay.setVisibility(View.GONE);
            }
            return;
        }
        if (overlay == null || overlay.getParent() != root) {
            if (overlay != null) {
                try {
                    root.removeView(overlay);
                } catch (Throwable ignored) {
                    // Not attached.
                }
                overlay.release();
            }
            try {
                Context context = root.getContext();
                overlay = new IosControlCenterView(context);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                root.addView(overlay, lp);
                OVERLAYS.put(root, overlay);
                final WeakReference<ViewGroup> rootRef = new WeakReference<>(root);
                final WeakReference<IosControlCenterView> overlayRef = new WeakReference<>(overlay);
                ViewTreeObserver observer = root.getViewTreeObserver();
                if (observer.isAlive()) {
                    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            ViewGroup r = rootRef.get();
                            IosControlCenterView o = overlayRef.get();
                            if (r == null || o == null) return true;
                            try {
                                if (enabled()) {
                                    hideNative(r, o);
                                    if (o.getParent() == r && r.indexOfChild(o) != r.getChildCount() - 1) {
                                        r.bringChildToFront(o);
                                    }
                                } else {
                                    restoreNative(r, o);
                                }
                            } catch (Throwable ignored) {
                                // Never break drawing.
                            }
                            return true;
                        }
                    });
                }
            } catch (Throwable t) {
                Xp.log("iOS Quick Settings overlay add failed", t);
                return;
            }
        }
        hideNative(root, overlay);
        if (overlay.getVisibility() != View.VISIBLE) overlay.setVisibility(View.VISIBLE);
        overlay.refreshState();
    }

    private static void hideNative(ViewGroup root, IosControlCenterView overlay) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child == overlay || child instanceof IosControlCenterView) continue;
            Integer saved = NATIVE_VISIBILITY.get(child);
            if (saved == null) {
                NATIVE_VISIBILITY.put(child, child.getVisibility());
            }
            if (child.getVisibility() == View.VISIBLE) child.setVisibility(View.INVISIBLE);
        }
    }

    private static void restoreNative(ViewGroup root, IosControlCenterView overlay) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child == overlay || child instanceof IosControlCenterView) continue;
            Integer saved = NATIVE_VISIBILITY.get(child);
            if (saved != null && child.getVisibility() != saved) child.setVisibility(saved);
        }
    }

    private static void refreshAll() {
        List<ViewGroup> roots;
        synchronized (OVERLAYS) {
            roots = new ArrayList<>(OVERLAYS.keySet());
        }
        for (ViewGroup root : roots) {
            try {
                ensureOverlay(root);
            } catch (Throwable ignored) {
                // Ignore one bad root.
            }
        }
        if (enabled()) scanWindowRoots();
    }

    private static void startPoller() {
        if (started) return;
        started = true;
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    if (enabled()) scanWindowRoots();
                } catch (Throwable ignored) {
                    // Keep polling.
                }
                MAIN.postDelayed(this, 700L);
            }
        }, 700L);
    }

    private static void scanWindowRoots() {
        try {
            Context context = UiContext.app();
            if (context == null) return;
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return;
            Object views = null;
            try {
                views = wm.getClass().getMethod("getWindowViews").invoke(wm);
            } catch (Throwable ignored) {
                // Fall back to the default display's window views.
            }
            if (views instanceof List<?> list) {
                for (Object item : new ArrayList<>(list)) {
                    if (item instanceof View window) findRoots(window);
                }
            }
        } catch (Throwable ignored) {
            // Window list unavailable.
        }
    }

    private static void findRoots(View view) {
        if (view == null) return;
        if (ROOT_VIEW.equals(view.getClass().getName()) && view instanceof ViewGroup group) {
            ensureOverlay(group);
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) findRoots(group.getChildAt(i));
        }
    }
}
