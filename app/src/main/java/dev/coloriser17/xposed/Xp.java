package dev.coloriser17.xposed;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;

/** Thin reflection and hooking helpers over the libxposed API 101. */
public final class Xp {
    private static final String TAG = "Coloriser17";
    private static volatile XposedInterface sFramework;
    private static volatile android.content.pm.ApplicationInfo sModuleInfo;

    private Xp() {}

    public static void attach(XposedInterface framework) {
        sFramework = framework;
        try {
            sModuleInfo = framework.getModuleApplicationInfo();
        } catch (Throwable ignored) {
            // Resolved lazily when needed.
        }
    }

    /** ApplicationInfo of the module APK; used to read module resources inside SystemUI. */
    public static android.content.pm.ApplicationInfo moduleAppInfo() {
        android.content.pm.ApplicationInfo info = sModuleInfo;
        if (info != null) return info;
        XposedInterface fx = sFramework;
        if (fx != null) {
            try {
                info = fx.getModuleApplicationInfo();
                sModuleInfo = info;
            } catch (Throwable ignored) {
                // Caller falls back to the package name.
            }
        }
        return info;
    }

    /** Hooks a method with a raw libxposed hooker (chain style). */
    public static boolean hookMethod(Method method, XposedInterface.Hooker hooker) {
        return hook(method, hooker);
    }

    public static void log(String message) {
        XposedInterface fx = sFramework;
        if (fx != null) {
            try {
                fx.log(Log.WARN, TAG, message);
                return;
            } catch (Throwable ignored) {
                // Fall back to logcat directly.
            }
        }
        Log.w(TAG, message);
    }

    public static void log(String message, Throwable error) {
        String detail = error == null ? "unknown error" : error.toString();
        XposedInterface fx = sFramework;
        if (fx != null) {
            try {
                fx.log(Log.ERROR, TAG, message + ": " + detail, error);
                return;
            } catch (Throwable ignored) {
                // Fall back to logcat directly.
            }
        }
        Log.e(TAG, message, error);
    }

    // ------------------------------------------------------------------ classes and members

    public static Class<?> findClass(String name, ClassLoader loader) throws ClassNotFoundException {
        return Class.forName(name, false, loader != null ? loader : ClassLoader.getSystemClassLoader());
    }

    public static Class<?> findClassIfExists(String name, ClassLoader loader) {
        try {
            return findClass(name, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Field findField(Class<?> cls, String name) {
        for (Class<?> type = cls; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Keep walking up.
            }
        }
        throw new NoSuchFieldError(cls.getName() + "#" + name);
    }

    // ------------------------------------------------------------------ hooking

    private static boolean hook(Executable executable, XposedInterface.Hooker hooker) {
        XposedInterface fx = sFramework;
        if (fx == null || executable == null || hooker == null) return false;
        try {
            executable.setAccessible(true);
            try {
                fx.deoptimize(executable);
            } catch (Throwable ignored) {
                // Deoptimization is optional; hooking may still work.
            }
            fx.hook(executable)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(hooker);
            return true;
        } catch (Throwable t) {
            log("Hook failed: " + executable, t);
            return false;
        }
    }

    /**
     * Hooks a method that {@code cls} declares with a raw chain hooker. Use this for hot
     * methods: the hooker runs without the per-call HookParam and argument array copy.
     */
    public static boolean hookDeclaredMethod(Class<?> cls, String name, Class<?>[] params,
                                             XposedInterface.Hooker hooker) {
        try {
            return hook(cls.getDeclaredMethod(name, params), hooker);
        } catch (Throwable t) {
            log("Hook skipped: " + cls.getName() + "#" + name + " (" + t.getMessage() + ")");
            return false;
        }
    }

    /** Types are the leading arguments; the final argument must be a {@link HookCallback}. */
    private static boolean hookClass(Class<?> cls, String name, boolean declaredOnly,
                                     Object... typesAndCallback) {
        if (typesAndCallback.length == 0
                || !(typesAndCallback[typesAndCallback.length - 1] instanceof HookCallback callback)) {
            throw new IllegalArgumentException("Missing HookCallback");
        }
        Class<?>[] params = new Class<?>[typesAndCallback.length - 1];
        for (int i = 0; i < params.length; i++) {
            params[i] = (Class<?>) typesAndCallback[i];
        }
        try {
            Executable target = declaredOnly
                    ? cls.getDeclaredMethod(name, params)
                    : findMethod(cls, name, params);
            return hook(target, callback);
        } catch (Throwable t) {
            log("Hook skipped: " + cls.getName() + "#" + name + " (" + t.getMessage() + ")");
            return false;
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> type = cls; type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(name, params);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Keep walking up.
            }
        }
        throw new NoSuchMethodError(cls.getName() + "#" + name);
    }

    public static boolean findAndHookMethod(Class<?> cls, String name, Object... typesAndCallback) {
        return hookClass(cls, name, false, typesAndCallback);
    }

    /** Hooks only a method declared by {@code cls}; never falls through to a View or framework method. */
    public static boolean findAndHookDeclaredMethod(Class<?> cls, String name, Object... typesAndCallback) {
        return hookClass(cls, name, true, typesAndCallback);
    }

    public static boolean findAndHookMethod(String className, ClassLoader loader, String name,
                                            Object... typesAndCallback) {
        Class<?> cls = findClassIfExists(className, loader);
        if (cls == null) {
            log("Hook skipped: " + className + "#" + name + " (class not found)");
            return false;
        }
        return hookClass(cls, name, false, typesAndCallback);
    }

    public static boolean findAndHookDeclaredMethod(String className, ClassLoader loader, String name,
                                                    Object... typesAndCallback) {
        Class<?> cls = findClassIfExists(className, loader);
        if (cls == null) {
            log("Hook skipped: " + className + "#" + name + " (class not found)");
            return false;
        }
        return hookClass(cls, name, true, typesAndCallback);
    }

    /** Types are the constructor parameters; the final argument must be a {@link HookCallback}. */
    public static boolean findAndHookConstructor(Class<?> cls, Object... typesAndCallback) {
        if (typesAndCallback.length == 0
                || !(typesAndCallback[typesAndCallback.length - 1] instanceof HookCallback callback)) {
            throw new IllegalArgumentException("Missing HookCallback");
        }
        Class<?>[] params = new Class<?>[typesAndCallback.length - 1];
        for (int i = 0; i < params.length; i++) {
            params[i] = (Class<?>) typesAndCallback[i];
        }
        try {
            Constructor<?> constructor = cls.getDeclaredConstructor(params);
            return hook(constructor, callback);
        } catch (Throwable t) {
            log("Hook skipped: " + cls.getName() + "#<init> (" + t.getMessage() + ")");
            return false;
        }
    }

    /** Hooks every declared overload of {@code name}; returns how many methods were hooked. */
    public static int hookAllMethods(Class<?> cls, String name, HookCallback callback) {
        int count = 0;
        for (Method method : cls.getDeclaredMethods()) {
            if (!method.getName().equals(name) || method.isSynthetic() || method.isBridge()) continue;
            if (hook(method, callback)) count++;
        }
        return count;
    }

    // ------------------------------------------------------------------ reflection calls

    public static Object callMethod(Object target, String name, Object... args) {
        if (target == null) throw new NullPointerException("target == null");
        return invoke(target, target.getClass(), name, args);
    }

    public static Object callStaticMethod(Class<?> cls, String name, Object... args) {
        return invoke(null, cls, name, args);
    }

    private static Object invoke(Object target, Class<?> cls, String name, Object[] args) {
        for (Class<?> type = cls; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
                if (!accepts(method.getParameterTypes(), args)) continue;
                try {
                    method.setAccessible(true);
                    return method.invoke(target, args);
                } catch (InvocationTargetException e) {
                    throw asRuntime(e.getCause());
                } catch (Throwable t) {
                    throw asRuntime(t);
                }
            }
        }
        throw new NoSuchMethodError(cls.getName() + "#" + name + "/" + args.length);
    }

    private static boolean accepts(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            Class<?> param = wrap(params[i]);
            Object arg = args[i];
            if (arg == null) {
                if (params[i].isPrimitive()) return false;
            } else if (!param.isInstance(arg)) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == int.class) return Integer.class;
        if (type == float.class) return Float.class;
        if (type == boolean.class) return Boolean.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }

    public static Object getObjectField(Object target, String name) {
        try {
            return findField(target.getClass(), name).get(target);
        } catch (Throwable t) {
            throw asRuntime(t);
        }
    }

    public static void setObjectField(Object target, String name, Object value) {
        try {
            findField(target.getClass(), name).set(target, value);
        } catch (Throwable t) {
            throw asRuntime(t);
        }
    }

    public static int getIntField(Object target, String name) {
        try {
            return findField(target.getClass(), name).getInt(target);
        } catch (Throwable t) {
            throw asRuntime(t);
        }
    }

    public static void setIntField(Object target, String name, int value) {
        try {
            findField(target.getClass(), name).setInt(target, value);
        } catch (Throwable t) {
            throw asRuntime(t);
        }
    }

    private static RuntimeException asRuntime(Throwable t) {
        if (t instanceof RuntimeException re) return re;
        return new RuntimeException(t);
    }
}
