package dev.coloriser17.hooks;

import android.content.Context;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/** ColorOS 17 separated-shade 2x1 cards (Wi-Fi, Bluetooth) use their own path provider. */
final class CardRadiusHook {
    private static final String CARD_CLASS =
            "com.oplus.systemui.plugins.qs.customize.view.tile.OplusQSResizeableTileViewTwoXOne";

    private static final class CardState {
        WeakReference<Object> drawable;
        Object nativeOutline;
        Object appliedOutline;

        CardState(Object drawable, Object nativeOutline) {
            this.drawable = new WeakReference<>(drawable);
            this.nativeOutline = nativeOutline;
        }
    }

    private static final Map<View, CardState> CARDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static Class<?> sConstant;

    private CardRadiusHook() {}

    static int install(ClassLoader loader, Class<?> constant) {
        sConstant = constant;
        Prefs.addFeatureListener(SettingsKeys.CC_RADIUS, CardRadiusHook::refresh);
        Class<?> card = Xp.findClassIfExists(CARD_CLASS, loader);
        if (card == null) return 0;
        HookCallback update = new HookCallback() {
            @Override
            protected void after(HookParam p) {
                if (!p.hasThrowable() && p.thisObject instanceof View view) apply(view);
            }
        };
        int hooked = 0;
        for (String name : new String[]{"onOutlineUpdate", "onDrawableUpdate", "onAttachedToWindow", "onMeasure"}) {
            hooked += Xp.hookAllMethods(card, name, update);
        }
        return hooked;
    }

    /** ON-DEVICE CHECK: live 2x1 card-outline restore is not yet verified on a ColorOS 17 device. */
    private static void refresh() {
        ArrayList<View> cards;
        synchronized (CARDS) {
            cards = new ArrayList<>(CARDS.keySet());
        }
        for (View card : cards) apply(card);
    }

    private static void apply(View card) {
        try {
            if (UiContext.app() == null) {
                Context context = card.getContext();
                if (context != null) {
                    UiContext.attach(context);
                    Prefs.ensureStarted();
                    Prefs.refreshNow();
                }
            }
            Object drawable = Xp.callMethod(card, "getTransitionDrawable");
            if (drawable == null) return;
            Object current = Xp.callMethod(drawable, "getPathProvider");
            CardState state = CARDS.get(card);
            if (state == null) {
                state = new CardState(drawable, current);
                CARDS.put(card, state);
            } else if (state.drawable.get() != drawable || current != state.appliedOutline) {
                // A new drawable or a native repaint arrived: remember the current provider.
                state.drawable = new WeakReference<>(drawable);
                state.nativeOutline = current;
                state.appliedOutline = null;
            }

            if (!Prefs.on(SettingsKeys.CC_RADIUS)) {
                if (state.appliedOutline != null) {
                    if (state.nativeOutline != null) {
                        Xp.callMethod(drawable, "setPathProvider", state.nativeOutline);
                    }
                    state.appliedOutline = null;
                    card.invalidate();
                }
                return;
            }
            if (state.appliedOutline != null) return;
            Object outline = Xp.callStaticMethod(sConstant, "getSmoothRoundRectOutlineProvider",
                    card.getContext(), ControlCenterRadiusHook.radiusPx());
            if (outline == null) return;
            Xp.callMethod(drawable, "setPathProvider", outline);
            state.appliedOutline = outline;
            card.invalidate();
        } catch (Throwable ignored) {
            // Optional path; standard tiles still work through the interactor hook.
        }
    }
}
