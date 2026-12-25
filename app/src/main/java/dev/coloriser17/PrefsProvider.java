package dev.coloriser17;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** Read-only view of the module preferences for the SystemUI process. */
public final class PrefsProvider extends ContentProvider {
    public static final String AUTHORITY = "dev.coloriser17.prefs";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/values");

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        Context context = getContext();
        if (context == null) return null;
        if (uri != null && "icons".equals(uri.getLastPathSegment())) {
            return queryIcons(context);
        }
        SharedPreferences prefs = context.getSharedPreferences(
                SettingsKeys.PREFS, Context.MODE_PRIVATE);
        MatrixCursor cursor = new MatrixCursor(new String[]{"key", "value"});
        cursor.addRow(new Object[]{
                SettingsKeys.MASTER,
                prefs.getBoolean(SettingsKeys.MASTER, true) ? 1 : 0});
        for (String key : SettingsKeys.FEATURES) {
            cursor.addRow(new Object[]{
                    key,
                    prefs.getBoolean(key, SettingsKeys.defaultValue(key)) ? 1 : 0});
        }
        return cursor;
    }

    /** Exposes the Coloriser 17 preference file ("icons") to the SystemUI process. */
    private static Cursor queryIcons(Context context) {
        SharedPreferences icons = context.getSharedPreferences(
                SettingsKeys.IOS_PREFS, Context.MODE_PRIVATE);
        MatrixCursor cursor = new MatrixCursor(new String[]{"key", "type", "value"});
        for (java.util.Map.Entry<String, ?> entry : icons.getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean b) {
                cursor.addRow(new Object[]{entry.getKey(), "boolean", b ? "1" : "0"});
            } else if (value instanceof Integer i) {
                cursor.addRow(new Object[]{entry.getKey(), "int", Integer.toString(i)});
            } else if (value != null) {
                cursor.addRow(new Object[]{entry.getKey(), "string", value.toString()});
            }
        }
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
