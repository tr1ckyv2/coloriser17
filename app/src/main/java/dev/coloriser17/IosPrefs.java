package dev.coloriser17;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Read-only view of the module app's "icons" SharedPreferences, served by PrefsProvider.
 * Coloriser 17 expects getRemotePreferences("icons"); this adapter gives it the same data inside
 * SystemUI through the module content provider and notifies on changes by polling.
 */
class IosPrefs implements SharedPreferences {
    private static final Uri ICONS_URI = Uri.parse("content://dev.coloriser17.prefs/icons");
    private static final long POLL_MS = 800L;

    private final Context app;
    private final List<OnSharedPreferenceChangeListener> listeners = new CopyOnWriteArrayList<>();
    private final Set<OnSharedPreferenceChangeListener> weak = new HashSet<>();
    private volatile Map<String, Object> cache = new HashMap<>();
    private volatile boolean loaded;
    private Thread poller;

    private IosPrefs(Context context) {
        Context resolved = context;
        if (resolved == null) {
            try {
                Object value = Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
                if (value instanceof Context c) resolved = c;
            } catch (Throwable ignored) {
                // Resolved lazily on the first query.
            }
        }
        app = resolved != null ? resolved.getApplicationContext() : null;
        reload(false);
        startPolling();
    }

    static SharedPreferences open(Context context) {
        return new IosPrefs(context);
    }

    /** No-op preferences for the optional diagnostic channel. */
    static SharedPreferences empty() {
        return new IosPrefs(null) {
            @Override public boolean getBoolean(String key, boolean def) { return def; }
            @Override public int getInt(String key, int def) { return def; }
            @Override public String getString(String key, String def) { return def; }
        };
    }

    private static Context currentContext() {
        try {
            Object value = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (value instanceof Context c) return c.getApplicationContext();
        } catch (Throwable ignored) {
            // Context not available yet.
        }
        return null;
    }

    private void startPolling() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(POLL_MS);
                } catch (InterruptedException ignored) {
                    return;
                }
                reload(true);
            }
        }, "ColoriserIosPrefs");
        thread.setDaemon(true);
        poller = thread;
        thread.start();
    }

    private void reload(boolean notify) {
        Context ctx = app != null ? app : currentContext();
        if (ctx == null) return;
        Map<String, Object> fresh = new HashMap<>();
        try (Cursor cursor = ctx.getContentResolver().query(ICONS_URI, null, null, null, null)) {
            if (cursor == null) return;
            int keyColumn = cursor.getColumnIndex("key");
            int typeColumn = cursor.getColumnIndex("type");
            int valueColumn = cursor.getColumnIndex("value");
            if (keyColumn < 0 || typeColumn < 0 || valueColumn < 0) return;
            while (cursor.moveToNext()) {
                String key = cursor.getString(keyColumn);
                String type = cursor.getString(typeColumn);
                String value = cursor.getString(valueColumn);
                if (key == null) continue;
                if ("boolean".equals(type)) {
                    fresh.put(key, "1".equals(value));
                } else if ("int".equals(type)) {
                    try {
                        fresh.put(key, Integer.parseInt(value));
                    } catch (NumberFormatException ignored) {
                        // Skip malformed value.
                    }
                } else {
                    fresh.put(key, value == null ? "" : value);
                }
            }
        } catch (Throwable ignored) {
            return;
        }
        boolean first = !loaded;
        boolean changed = first || !fresh.equals(cache);
        loaded = true;
        if (changed) cache = fresh;
        if (notify && changed && !listeners.isEmpty()) {
            for (OnSharedPreferenceChangeListener listener : listeners) {
                try {
                    listener.onSharedPreferenceChanged(this, null);
                } catch (Throwable ignored) {
                    // One bad listener must not stop the others.
                }
            }
        }
    }

    @Override public Map<String, ?> getAll() { return new HashMap<>(cache); }
    @Override public String getString(String key, String def) {
        Object v = cache.get(key);
        return v instanceof String s ? s : def;
    }
    @SuppressWarnings("unchecked")
    @Override public Set<String> getStringSet(String key, Set<String> def) {
        Object v = cache.get(key);
        return v instanceof Set<?> s ? (Set<String>) s : def;
    }
    @Override public int getInt(String key, int def) {
        Object v = cache.get(key);
        return v instanceof Integer i ? i : def;
    }
    @Override public long getLong(String key, long def) {
        Object v = cache.get(key);
        return v instanceof Long l ? l : def;
    }
    @Override public float getFloat(String key, float def) {
        Object v = cache.get(key);
        return v instanceof Float f ? f : def;
    }
    @Override public boolean getBoolean(String key, boolean def) {
        Object v = cache.get(key);
        return v instanceof Boolean b ? b : def;
    }
    @Override public boolean contains(String key) { return cache.containsKey(key); }
    @Override public Editor edit() { return new UnsupportedEditor(); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        if (l != null) listeners.add(l);
    }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        listeners.remove(l);
    }

    private static final class UnsupportedEditor implements Editor {
        @Override public Editor putString(String key, String value) { return this; }
        @Override public Editor putStringSet(String key, Set<String> values) { return this; }
        @Override public Editor putInt(String key, int value) { return this; }
        @Override public Editor putLong(String key, long value) { return this; }
        @Override public Editor putFloat(String key, float value) { return this; }
        @Override public Editor putBoolean(String key, boolean value) { return this; }
        @Override public Editor remove(String key) { return this; }
        @Override public Editor clear() { return this; }
        @Override public boolean commit() { return false; }
        @Override public void apply() {}
    }
}
