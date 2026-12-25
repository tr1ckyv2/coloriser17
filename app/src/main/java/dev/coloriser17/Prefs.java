package dev.coloriser17;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.coloriser17.xposed.UiContext;
import dev.coloriser17.xposed.Xp;

/**
 * Hook-side settings cache. Features are ON by default except the experimental glass tint;
 * turning off the master switch pauses all features without losing the individual choices.
 */
public final class Prefs {
    private static final Map<String, Boolean> CACHE = new ConcurrentHashMap<>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long POLL_INTERVAL_MS = 800L;
    private static volatile SharedPreferences sPrefs;
    private static volatile boolean sMaster = true;
    private static volatile boolean sListening;
    private static volatile boolean sPolling;
    private static volatile long sPollPid;
    private static volatile Thread sPoller;
    private static volatile boolean sObserverRegistered;
    private static boolean sProviderErrorLogged;

    private Prefs() {}

    /** Called once when the module loads, with the LSPosed remote preferences group as fallback. */
    public static void attach(SharedPreferences prefs) {
        if (prefs != null) {
            sPrefs = prefs;
            reload(prefs);
        }
        ensureStarted();
    }

    /** Starts providers polling and remote fallback even if onModuleLoaded ran late. */
    public static void ensureStarted() {
        if (!sListening) {
            sListening = true;
            SharedPreferences prefs = sPrefs;
            if (prefs != null) {
                try {
                    prefs.registerOnSharedPreferenceChangeListener((sp, key) -> reload(sp));
                } catch (Throwable ignored) {
                    // The provider poll below still picks up changes.
                }
            }
        }
        startPolling();
    }

    /** Reads the current values right away once the SystemUI application context is ready. */
    public static void refreshNow() {
        Context app = resolveApp();
        if (app == null || !pollProvider(app)) pollRemote();
    }

    /** Finds the SystemUI application context even before onPackageReady receives one. */
    private static Context resolveApp() {
        Context app = UiContext.app();
        if (app != null) return app;
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object thread = null;
            Method current = findMethod(activityThread, "currentActivityThread");
            if (current != null) thread = current.invoke(null);
            if (thread != null) {
                Method getApplication = findMethod(activityThread, "getApplication");
                if (getApplication != null) {
                    Object value = getApplication.invoke(thread);
                    if (value instanceof Context context) {
                        UiContext.attach(context);
                        app = UiContext.app();
                        if (app != null) return app;
                    }
                }
            }
            Method currentApp = findMethod(activityThread, "currentApplication");
            if (currentApp != null) {
                Object value = currentApp.invoke(null);
                if (value instanceof Context context) {
                    UiContext.attach(context);
                    return UiContext.app() != null ? UiContext.app() : context;
                }
            }
        } catch (Throwable ignored) {
            // Context is not ready yet; the next poll retries.
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name) {
        try {
            Method method = cls.getMethod(name);
            method.setAccessible(true);
            return method;
        } catch (Throwable ignored) {
            // Hidden framework methods need getDeclaredMethod.
        }
        try {
            Method method = cls.getDeclaredMethod(name);
            method.setAccessible(true);
            return method;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** The module provider is authoritative; remote preferences are only a compatibility fallback. */
    private static void startPolling() {
        long pid = Process.myPid();
        Thread current = sPoller;
        if (sPolling && sPollPid == pid && current != null && current.isAlive()) return;
        sPolling = true;
        sPollPid = pid;
        Thread poller = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(POLL_INTERVAL_MS);
                } catch (InterruptedException ignored) {
                    return;
                }
                Context app = resolveApp();
                if (app != null) {
                    registerObserver(app);
                    if (!pollProvider(app)) pollRemote();
                } else {
                    pollRemote();
                }
            }
        }, "ColoriserPrefs");
        poller.setDaemon(true);
        sPoller = poller;
        poller.start();
    }

    private static void registerObserver(Context app) {
        if (sObserverRegistered) return;
        sObserverRegistered = true;
        try {
            app.getContentResolver().registerContentObserver(
                    PrefsProvider.CONTENT_URI, false, new ContentObserver(MAIN) {
                        @Override
                        public void onChange(boolean selfChange) {
                            Context current = resolveApp();
                            if (current != null) pollProvider(current);
                        }
                    });
        } catch (Throwable ignored) {
            // Polling still runs every interval.
        }
    }

    private static boolean pollProvider(Context app) {
        try (Cursor cursor = app.getContentResolver().query(
                PrefsProvider.CONTENT_URI, null, null, null, null)) {
            if (cursor == null) {
                if (!sProviderErrorLogged) {
                    sProviderErrorLogged = true;
                    Xp.log("Prefs provider returned null cursor");
                }
                return false;
            }
            int keyColumn = cursor.getColumnIndex("key");
            int valueColumn = cursor.getColumnIndex("value");
            if (keyColumn < 0 || valueColumn < 0) return false;
            boolean master = true;
            boolean[] values = new boolean[SettingsKeys.FEATURES.length];
            boolean seen = false;
            while (cursor.moveToNext()) {
                String key = cursor.getString(keyColumn);
                boolean value = cursor.getInt(valueColumn) != 0;
                if (SettingsKeys.MASTER.equals(key)) {
                    master = value;
                    seen = true;
                    continue;
                }
                for (int i = 0; i < SettingsKeys.FEATURES.length; i++) {
                    if (SettingsKeys.FEATURES[i].equals(key)) {
                        values[i] = value;
                        seen = true;
                        break;
                    }
                }
            }
            if (!seen) return false;
            apply(master, values, "provider");
            return true;
        } catch (Throwable t) {
            if (!sProviderErrorLogged) {
                sProviderErrorLogged = true;
                Xp.log("Prefs provider query failed: " + t);
            }
            return false;
        }
    }

    private static void pollRemote() {
        SharedPreferences prefs = sPrefs;
        if (prefs != null) reload(prefs);
    }

    private static void reload(SharedPreferences prefs) {
        boolean master;
        boolean[] values = new boolean[SettingsKeys.FEATURES.length];
        try {
            // Remote preferences may do IPC; read them before taking the lock.
            master = prefs.getBoolean(SettingsKeys.MASTER, true);
            for (int i = 0; i < values.length; i++) {
                String key = SettingsKeys.FEATURES[i];
                values[i] = prefs.getBoolean(key, SettingsKeys.defaultValue(key));
            }
        } catch (Throwable t) {
            Xp.log("Preference read failed", t);
            return;
        }
        apply(master, values, "remote");
    }

    private static void apply(boolean master, boolean[] values, String source) {
        List<Runnable> notify = null;
        StringBuilder changes = null;
        synchronized (Prefs.class) {
            boolean changed = sMaster != master;
            sMaster = master;
            for (int i = 0; i < values.length; i++) {
                Boolean previous = CACHE.put(SettingsKeys.FEATURES[i], values[i]);
                if (previous == null) {
                    changed = true;
                } else if (previous != values[i]) {
                    changed = true;
                    if (changes == null) changes = new StringBuilder();
                    changes.append(' ').append(SettingsKeys.FEATURES[i])
                            .append('=').append(values[i]);
                }
            }
            if (changed && !LISTENERS.isEmpty()) notify = new ArrayList<>(LISTENERS);
        }
        if (changes != null) {
            Xp.log("Prefs change (" + source + "):" + changes);
        }
        // Notify outside the lock: listeners may run native UI code.
        if (notify == null) return;
        for (Runnable listener : notify) {
            try {
                listener.run();
            } catch (Throwable t) {
                Xp.log("Preference listener failed", t);
            }
        }
    }

    /**
     * Runs the listener when preferences change, always on the main thread.
     * ON-DEVICE CHECK: live preference dispatch is verified through the module provider.
     */
    public static void addMainListener(Runnable listener) {
        if (listener == null) return;
        LISTENERS.add(() -> {
            if (Looper.myLooper() == Looper.getMainLooper()) listener.run();
            else MAIN.post(listener);
        });
    }

    /** Runs the listener on the main thread only when the effective value of {@code key} changes. */
    public static void addFeatureListener(String key, Runnable listener) {
        if (key == null || listener == null) return;
        final boolean[] last = {on(key)};
        addMainListener(() -> {
            boolean now = on(key);
            if (now == last[0]) return;
            last[0] = now;
            listener.run();
        });
    }

    public static boolean on(String key) {
        if (!sMaster) return false;
        Boolean value = CACHE.get(key);
        return value != null ? value : SettingsKeys.defaultValue(key);
    }
}
