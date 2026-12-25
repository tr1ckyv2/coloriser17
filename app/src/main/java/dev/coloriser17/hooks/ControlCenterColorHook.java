package dev.coloriser17.hooks;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloriser17.Prefs;
import dev.coloriser17.SettingsKeys;
import dev.coloriser17.xposed.HookCallback;
import dev.coloriser17.xposed.Xp;

/** Paints active control-center tiles in iOS system blue instead of the OEM accent. */
public final class ControlCenterColorHook {
    private static final Paint TILE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Map<Drawable, int[]> STATES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static int sActiveAttr = Integer.MIN_VALUE;
    private static int sInoperableAttr = Integer.MIN_VALUE;
    private static boolean sAttrsReady;

    private static final class SavedTint {
        final Drawable target;
        final Object nativeTint;

        SavedTint(Drawable target, Object nativeTint) {
            this.target = target;
            this.nativeTint = nativeTint;
        }
    }

    private ControlCenterColorHook() {}

    public static void install(ClassLoader loader) {
        try {
            Class<?> flags = Xp.findClass(
                    "com.oplus.systemui.qs.base.res.model.TileViewFlag", loader);
            sActiveAttr = (Integer) Xp.callMethod(Xp.findField(flags, "Active").get(null), "getAttr");
            sInoperableAttr = (Integer) Xp.callMethod(
                    Xp.findField(flags, "Inoperable").get(null), "getAttr");
            sAttrsReady = true;
        } catch (Throwable t) {
            Xp.log("Tile active flags unavailable: " + t.getMessage());
        }

        boolean mix = false;
        boolean gradient = false;
        boolean states = false;
        boolean stateList = false;
        if (sAttrsReady) {
            states = hookStateCapture(
                    "com.oplus.systemui.qs.base.res.drawable.MixColorTileDrawable", loader);
            states |= hookStateCapture(
                    "com.oplus.systemui.qs.base.res.drawable.GradientTileDrawable", loader);
            mix = hookBlurTile(loader);
            gradient = hookGradientTile(loader);
            stateList = hookStateListTile(loader);
        }
        Xp.log("Control center active color hooks: blue=" + Prefs.on(SettingsKeys.CC_BLUE)
                + " flags=" + sAttrsReady + " mix=" + mix + " gradient=" + gradient
                + " states=" + states + " stateList=" + stateList
                + " attrs=" + sActiveAttr + "/" + sInoperableAttr);
    }

    private static boolean hookStateCapture(String className, ClassLoader loader) {
        return Xp.findAndHookMethod(className, loader, "onStateChange", int[].class,
                new HookCallback() {
                    @Override
                    protected void after(HookParam p) {
                        if (p.thisObject instanceof Drawable drawable
                                && p.args.length > 0 && p.args[0] instanceof int[] state) {
                            STATES.put(drawable, state.clone());
                        }
                    }
                });
    }

    /** Frosted tiles use MixColorTileDrawable; only the active mask colour is swapped. */
    private static boolean hookBlurTile(ClassLoader loader) {
        return Xp.findAndHookDeclaredMethod("com.oplus.systemui.qs.base.res.drawable.MixColorTileDrawable",
                loader, "draw", Canvas.class, new HookCallback() {
                    @Override
                    protected void before(HookParam p) {
                        if (!(p.thisObject instanceof Drawable drawable)
                                || !Prefs.on(SettingsKeys.CC_BLUE)
                                || !isActive(drawable)) return;
                        try {
                            int original = Xp.getIntField(drawable, "maskColor");
                            p.setExtra(original);
                            Xp.setIntField(drawable, "maskColor", SettingsKeys.IOS_BLUE);
                        } catch (Throwable ignored) {
                            p.setExtra(null);
                        }
                    }

                    @Override
                    protected void after(HookParam p) {
                        if (p.getExtra() instanceof Integer color) {
                            try {
                                Xp.setIntField(p.thisObject, "maskColor", color);
                            } catch (Throwable ignored) {
                                // The drawable was detached.
                            }
                        }
                        if (!Prefs.on(SettingsKeys.CC_BLUE)
                                || !(p.thisObject instanceof Drawable drawable)
                                || !(p.args[0] instanceof Canvas canvas)
                                || !isActive(drawable)) return;
                        try {
                            Path path = (Path) Xp.callMethod(drawable, "getPath");
                            if (path == null || path.isEmpty()) return;
                            int alpha = drawable.getAlpha();
                            if (alpha <= 0) alpha = 255;
                            TILE_PAINT.setColor(SettingsKeys.IOS_BLUE);
                            TILE_PAINT.setAlpha((SettingsKeys.IOS_BLUE >>> 24) * alpha / 255);
                            TILE_PAINT.setColorFilter(null);
                            canvas.drawPath(path, TILE_PAINT);
                        } catch (Throwable ignored) {
                            // Keep the native draw if the path is unavailable.
                        }
                    }
                });
    }

    /** Non-blur cards use GradientTileDrawable; draw the tile path in blue and skip the original. */
    private static boolean hookGradientTile(ClassLoader loader) {
        return Xp.findAndHookDeclaredMethod("com.oplus.systemui.qs.base.res.drawable.GradientTileDrawable",
                loader, "draw", Canvas.class, new HookCallback() {
                    @Override
                    protected void before(HookParam p) {
                        if (!(p.thisObject instanceof Drawable drawable)
                                || !Prefs.on(SettingsKeys.CC_BLUE)
                                || !isActive(drawable)) return;
                        Path path;
                        Drawable colorDrawable;
                        try {
                            path = (Path) Xp.callMethod(drawable, "getPath");
                            colorDrawable = (Drawable) Xp.getObjectField(drawable, "colorDrawable");
                        } catch (Throwable ignored) {
                            return;
                        }
                        if (path == null || path.isEmpty()
                                || !(p.args[0] instanceof Canvas canvas)) return;
                        int alpha = drawable.getAlpha();
                        if (alpha <= 0) alpha = 255;
                        TILE_PAINT.setColor(SettingsKeys.IOS_BLUE);
                        TILE_PAINT.setAlpha((SettingsKeys.IOS_BLUE >>> 24) * alpha / 255);
                        TILE_PAINT.setColorFilter(colorDrawable != null
                                ? colorDrawable.getColorFilter() : null);
                        canvas.drawPath(path, TILE_PAINT);
                        p.setResult(null);
                    }
                });
    }

    /** StateList-backed active tiles load a themed drawable; tint only that layer during draw. */
    private static boolean hookStateListTile(ClassLoader loader) {
        return Xp.findAndHookDeclaredMethod(
                "com.oplus.systemui.qs.base.res.drawable.StateListTileDrawable",
                loader, "draw", Canvas.class, new HookCallback() {
                    @Override
                    protected void before(HookParam p) {
                        if (!Prefs.on(SettingsKeys.CC_BLUE)
                                || !(p.thisObject instanceof Drawable outer)) return;
                        try {
                            Object inner = Xp.callMethod(outer, "getDrawable");
                            if (!(inner instanceof StateListDrawable list)) return;
                            Drawable current = (Drawable) Xp.callMethod(list, "getCurrent");
                            if (current == null) return;
                            if (!isActive(outer) && !isActive(current)) return;
                            Object nativeTint = Xp.callMethod(current, "getTintList");
                            Xp.callMethod(current, "setTintList",
                                    ColorStateList.valueOf(SettingsKeys.IOS_BLUE));
                            p.setExtra(new SavedTint(current, nativeTint));
                        } catch (Throwable ignored) {
                            p.setExtra(null);
                        }
                    }

                    @Override
                    protected void after(HookParam p) {
                        if (!(p.getExtra() instanceof SavedTint saved)) return;
                        try {
                            Xp.callMethod(saved.target, "setTintList", new Object[]{saved.nativeTint});
                        } catch (Throwable ignored) {
                            // The tile drawable was detached.
                        }
                    }
                });
    }

    private static int[] stateOf(Drawable drawable) {
        int[] captured = STATES.get(drawable);
        return captured != null ? captured : drawable.getState();
    }

    private static boolean isActive(Drawable drawable) {
        if (!sAttrsReady) return false;
        int[] state = stateOf(drawable);
        if (state == null) return false;
        for (int value : state) {
            if (value == sActiveAttr || value == sInoperableAttr) return true;
        }
        return false;
    }
}
