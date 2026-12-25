package io.github.tr1ckyv2.coloriser17;

import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Single-canvas iOS-style Control Center panel hosted inside the ColorOS QS root view.
 * Touch events on controls are consumed here; empty areas return false so the native root view
 * keeps its swipe-to-close gesture.
 */
final class IosControlCenterView extends View {
    private static final int ID_ADD = 1, ID_POWER = 2, ID_AIRPLANE = 3, ID_CELL = 4, ID_WIFI = 5,
            ID_BT = 6, ID_PREV = 7, ID_PLAY = 8, ID_NEXT = 9, ID_ROTATE = 10, ID_SILENT = 11,
            ID_FOCUS = 12, ID_BRIGHT = 13, ID_VOL = 14, ID_FLASH = 15, ID_SAVER = 16,
            ID_SETTINGS = 17, ID_MODULE = 18, ID_INTERNET = 19, ID_BT_SETTINGS = 20,
            ID_DISPLAY = 21, ID_SOUND = 22, ID_CHEVRON = 23;

    private static final int BLUE = 0xFF0A84FF;
    private static final int GREEN = 0xFF30D158;
    private static final int ORANGE = 0xFFFF9F0A;
    private static final int RED = 0xFFFF453A;
    private static final int YELLOW = 0xFFFFD60A;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int INK = 0xFF1C1C1E;

    private static final class Hit {
        final int id;
        final float cx, cy, r;
        final RectF rect;
        final boolean slider;
        Hit(int id, float cx, float cy, float r) {
            this.id = id; this.cx = cx; this.cy = cy; this.r = r; this.rect = null; this.slider = false;
        }
        Hit(int id, RectF rect) {
            this.id = id; this.cx = rect.centerX(); this.cy = rect.centerY(); this.r = 0;
            this.rect = new RectF(rect); this.slider = true;
        }
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clip = new Path();
    private final Map<Integer, Hit> hits = new HashMap<>();
    private final List<Integer> bottomItems = new ArrayList<>();

    private float u = 3f, pad, gap, topInset, topY, statusY, gridY, colW, hA, hB;
    private int lastW, lastH;
    private boolean night;
    private int primaryColor = WHITE;
    private int secondaryColor = 0xB3FFFFFF;
    private int glassColor = 0x661C1C1E;
    private int buttonOff = 0x9948484A;

    // Live state.
    private boolean torch, wifiOn, btOn, airplaneOn, mobileDataOn, dndOn, silent, rotationLocked,
            lowPower;
    private int battery = 100, signalLevel = 4, volume, volumeMax = 15;
    private boolean charging;
    private float brightness = 0.5f;
    private String carrier = "";
    private float panelFraction = 1f;

    private int activeId;
    private boolean controlling;
    private float downX, downY;
    private boolean moved;
    private int touchSlop;
    private boolean receiverRegistered, torchRegistered;
    private String torchCameraId;
    private boolean released;

    private final Handler main = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshState();
            invalidate();
        }
    };

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (cameraId != null && cameraId.equals(torchCameraId)) {
                torch = enabled;
                invalidate();
            }
        }
        @Override public void onTorchModeUnavailable(String cameraId) {
            if (cameraId != null && cameraId.equals(torchCameraId)) {
                torch = false;
                invalidate();
            }
        }
    };

    IosControlCenterView(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        setClickable(false);
        setFocusable(false);
        night = (context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        applyPalette();
    }

    private void applyPalette() {
        primaryColor = night ? WHITE : INK;
        secondaryColor = night ? 0xB3FFFFFF : 0x99000000;
        glassColor = night ? 0x661C1C1E : 0x8CFFFFFF;
        buttonOff = night ? 0x9948484A : 0x99D1D1D6;
    }

    void setPanelFraction(float fraction) {
        panelFraction = fraction;
    }

    /** True while a control in this panel owns the current touch gesture. */
    boolean isControlling() {
        return controlling;
    }

    private void setControlling(boolean value) {
        controlling = value;
        try {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(value);
        } catch (Throwable ignored) {
            // Parent detached.
        }
    }

    void release() {
        released = true;
        unregister();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        released = false;
        register();
        refreshState();
    }

    @Override protected void onDetachedFromWindow() {
        unregister();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            refreshState();
            invalidate();
        }
    }

    private void register() {
        Context context = getContext();
        if (context == null) return;
        if (!receiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_BATTERY_CHANGED);
                filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
                filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
                filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
                filter.addAction("android.app.action.INTERRUPTION_FILTER_CHANGED");
                filter.addAction("android.media.VOLUME_CHANGED_ACTION");
                filter.addAction("android.media.RINGER_MODE_CHANGED");
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(receiver, filter);
                }
                receiverRegistered = true;
            } catch (Throwable ignored) {
                // State still refreshes when the panel is shown.
            }
        }
        if (!torchRegistered) {
            try {
                CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                if (cm != null) {
                    cm.registerTorchCallback(context.getMainExecutor(), torchCallback);
                    torchRegistered = true;
                }
            } catch (Throwable ignored) {
                // Torch state refreshes on demand.
            }
        }
    }

    private void unregister() {
        Context context = getContext();
        if (context == null) return;
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(receiver);
            } catch (Throwable ignored) {
                // Already unregistered.
            }
            receiverRegistered = false;
        }
        if (torchRegistered) {
            try {
                CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                if (cm != null) cm.unregisterTorchCallback(torchCallback);
            } catch (Throwable ignored) {
                // Already unregistered.
            }
            torchRegistered = false;
        }
    }

    // ------------------------------------------------------------------ state

    void refreshState() {
        Context context = getContext();
        if (context == null) return;
        night = (context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        applyPalette();
        try {
            Intent batteryIntent = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent != null) {
                int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) battery = Math.round(level * 100f / scale);
                int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL || plugged != 0;
            }
        } catch (Throwable ignored) {
            // Keep last battery value.
        }
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null) wifiOn = wm.isWifiEnabled();
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter != null && adapter.getState() != BluetoothAdapter.ERROR) {
                btOn = adapter.getState() == BluetoothAdapter.STATE_ON
                        || adapter.getState() == BluetoothAdapter.STATE_TURNING_ON;
            }
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            airplaneOn = Settings.Global.getInt(context.getContentResolver(),
                    Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                try {
                    mobileDataOn = tm.isDataEnabled();
                } catch (Throwable ignored) {
                    // Data state unavailable.
                }
                String name = tm.getNetworkOperatorName();
                carrier = name == null ? "" : name.trim();
                try {
                    android.telephony.SignalStrength ss = tm.getSignalStrength();
                    if (ss != null) signalLevel = Math.max(0, Math.min(4, ss.getLevel()));
                } catch (Throwable ignored) {
                    // Keep last level.
                }
            }
        } catch (Throwable ignored) {
            // Telephony unavailable.
        }
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                dndOn = nm.getCurrentInterruptionFilter()
                        != NotificationManager.INTERRUPTION_FILTER_ALL;
            }
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                volumeMax = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                volume = Math.max(0, Math.min(volumeMax,
                        am.getStreamVolume(AudioManager.STREAM_MUSIC)));
                silent = am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
            }
        } catch (Throwable ignored) {
            // Keep last volume.
        }
        try {
            rotationLocked = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) lowPower = pm.isPowerSaveMode();
        } catch (Throwable ignored) {
            // Keep last state.
        }
        try {
            brightness = Math.max(0.04f, Math.min(1f,
                    Settings.System.getInt(context.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS, 128) / 255f));
        } catch (Throwable ignored) {
            // Keep last value.
        }
    }

    // ------------------------------------------------------------------ geometry

    private void buildGeometry() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        lastW = w;
        lastH = h;
        hits.clear();
        bottomItems.clear();
        u = w / 360f;
        pad = 16f * u;
        gap = 11f * u;
        topInset = dimension("status_bar_height", 30f * u);
        float bottomInset = dimension("navigation_bar_height", 22f * u);
        topY = topInset + 6f * u;

        add(new Hit(ID_ADD, pad + 19f * u, topY + 19f * u, 22f * u));
        add(new Hit(ID_POWER, w - pad - 19f * u, topY + 19f * u, 22f * u));

        statusY = topY + 38f * u + 24f * u;
        gridY = statusY + 16f * u;
        colW = (w - 2f * pad - gap) / 2f;
        hA = 148f * u;
        hB = 152f * u;

        // Connectivity card (left) with four round buttons.
        float connLeft = pad;
        float connTop = gridY;
        float inner = 12f * u;
        float cellW = (colW - 2f * inner) / 2f;
        float cellH = (hA - 2f * inner) / 2f;
        float btnR = Math.min(cellW, cellH) / 2f - 2f * u;
        float cx0 = connLeft + inner + cellW / 2f;
        float cy0 = connTop + inner + cellH / 2f;
        add(new Hit(ID_AIRPLANE, cx0, cy0, btnR + 6f * u));
        add(new Hit(ID_CELL, cx0 + cellW, cy0, btnR + 6f * u));
        add(new Hit(ID_WIFI, cx0, cy0 + cellH, btnR + 6f * u));
        add(new Hit(ID_BT, cx0 + cellW, cy0 + cellH, btnR + 6f * u));

        // Media card (right).
        float mediaLeft = pad + colW + gap;
        float mediaTop = gridY;
        float mediaCy = mediaTop + hA - 34f * u;
        float mediaCx = mediaLeft + colW / 2f;
        add(new Hit(ID_PREV, mediaCx - 48f * u, mediaCy, 22f * u));
        add(new Hit(ID_PLAY, mediaCx, mediaCy, 24f * u));
        add(new Hit(ID_NEXT, mediaCx + 48f * u, mediaCy, 22f * u));

        // Row B: two round toggles + focus pill on the left; two sliders on the right.
        float rowB = gridY + hA + gap;
        float toggleR = 28f * u;
        float toggleCy = rowB + 10f * u + toggleR;
        add(new Hit(ID_ROTATE, pad + toggleR + 4f * u, toggleCy, toggleR + 6f * u));
        add(new Hit(ID_SILENT, pad + toggleR + 4f * u + 70f * u, toggleCy, toggleR + 6f * u));
        RectF focusRect = new RectF(pad, rowB + 82f * u, pad + colW, rowB + 138f * u);
        add(new Hit(ID_FOCUS, focusRect));

        float sx = pad + colW + gap;
        float sliderW = (colW - gap) / 2f;
        RectF brightRect = new RectF(sx, rowB, sx + sliderW, rowB + hB);
        RectF volumeRect = new RectF(sx + sliderW + gap, rowB, w - pad, rowB + hB);
        add(new Hit(ID_BRIGHT, brightRect));
        add(new Hit(ID_VOL, volumeRect));

        // Bottom buttons: four (or eight) round shortcuts centered in the leftover space.
        float start = rowB + hB + gap;
        float end = h - bottomInset - 16f * u;
        float avail = end - start;
        float circleD = 56f * u;
        float rowH = circleD + 20f * u;
        int rows = avail >= 2f * rowH ? 2 : 1;
        float blockH = rows * rowH;
        float blockTop = start + Math.max(0f, (avail - blockH) / 2f);
        float cell = (w - 2f * pad) / 4f;
        int[] ids = rows == 2
                ? new int[]{ID_FLASH, ID_SAVER, ID_SETTINGS, ID_MODULE,
                            ID_INTERNET, ID_BT_SETTINGS, ID_DISPLAY, ID_SOUND}
                : new int[]{ID_FLASH, ID_SAVER, ID_SETTINGS, ID_MODULE};
        for (int i = 0; i < ids.length; i++) {
            int row = i / 4;
            int col = i % 4;
            float cx = pad + cell * (col + 0.5f);
            float cy = blockTop + row * rowH + circleD / 2f;
            bottomItems.add(ids[i]);
            add(new Hit(ids[i], cx, cy, circleD / 2f + 6f * u));
        }
    }

    private void add(Hit hit) {
        hits.put(hit.id, hit);
    }

    private Hit hit(int id) {
        return hits.get(id);
    }

    private float dimension(String name, float fallback) {
        try {
            Resources res = getResources();
            int id = res.getIdentifier(name, "dimen", "android");
            if (id != 0) {
                float value = res.getDimension(id);
                if (value > 0) return value;
            }
        } catch (Throwable ignored) {
            // Use fallback.
        }
        return fallback;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        buildGeometry();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (lastW != getWidth() || lastH != getHeight() || hits.isEmpty()) buildGeometry();
        if (hits.isEmpty()) return;
        float w = getWidth();
        float alpha = Math.max(0f, Math.min(1f, 0.35f + 0.65f * panelFraction));
        int save = canvas.saveLayerAlpha(0, 0, w, getHeight(), Math.round(alpha * 255f));
        drawTopRow(canvas, w);
        drawStatusRow(canvas, w);
        drawConnectivityCard(canvas);
        drawMediaCard(canvas);
        drawTogglesAndFocus(canvas);
        drawSliders(canvas);
        drawBottom(canvas);
        canvas.restoreToCount(save);
    }

    // ------------------------------------------------------------------ drawing

    private void drawTopRow(Canvas canvas, float w) {
        Hit addHit = hit(ID_ADD);
        Hit powerHit = hit(ID_POWER);
        if (addHit == null || powerHit == null) return;
        float r = 19f * u;
        circle(canvas, addHit.cx, addHit.cy, r, glassColor);
        icon(canvas, ID_ADD, addHit.cx, addHit.cy, 9f * u, primaryColor);
        circle(canvas, powerHit.cx, powerHit.cy, r, glassColor);
        icon(canvas, ID_POWER, powerHit.cx, powerHit.cy, 10f * u, primaryColor);
    }

    private void drawStatusRow(Canvas canvas, float w) {
        float cy = statusY;
        // Signal bars.
        int level = Math.max(1, Math.min(4, signalLevel));
        float barW = 3.6f * u;
        float barGap = 2.2f * u;
        float base = cy + 7f * u;
        for (int i = 0; i < 4; i++) {
            float bh = (5f + i * 3.4f) * u;
            RectF bar = new RectF(pad + i * (barW + barGap), base - bh,
                    pad + i * (barW + barGap) + barW, base);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(i < level ? primaryColor : (night ? 0x4DFFFFFF : 0x4D000000));
            canvas.drawRoundRect(bar, barW / 2f, barW / 2f, fill);
        }
        // Carrier name.
        float textX = pad + 4f * (barW + barGap) + 6f * u;
        if (!carrier.isEmpty()) {
            textPaint.setTextSize(12.5f * u);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setColor(primaryColor);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(carrier, textX, cy + 4.2f * u, textPaint);
        }
        // Battery (right), percent, then Wi-Fi icon.
        float batRight = w - pad;
        float batW = 25f * u;
        float batH = 12.5f * u;
        RectF bat = new RectF(batRight - batW, cy - batH / 2f, batRight, cy + batH / 2f);
        String pct = battery + "%";
        textPaint.setTextSize(12.5f * u);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setColor(primaryColor);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        float pctX = bat.left - 7f * u;
        canvas.drawText(pct, pctX, cy + 4.2f * u, textPaint);
        float pctW = textPaint.measureText(pct);
        float wifiCx = pctX - pctW - 13f * u;
        icon(canvas, ID_WIFI, wifiCx, cy, 7.5f * u, primaryColor);
        drawSmallBattery(canvas, bat, battery, charging);
    }

    private void drawSmallBattery(Canvas canvas, RectF bat, int level, boolean chargingNow) {
        float r = 3.2f * u;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.3f * u);
        stroke.setColor(night ? 0x99FFFFFF : 0x99000000);
        canvas.drawRoundRect(bat, r, r, stroke);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(night ? 0x99FFFFFF : 0x99000000);
        RectF nub = new RectF(bat.right + 1.3f * u, bat.centerY() - 2.2f * u,
                bat.right + 3.4f * u, bat.centerY() + 2.2f * u);
        canvas.drawRoundRect(nub, 1.2f * u, 1.2f * u, fill);
        float inset = 2.2f * u;
        float innerW = (bat.width() - 2f * inset) * Math.max(0.06f, Math.min(1f, level / 100f));
        RectF inner = new RectF(bat.left + inset, bat.top + inset, bat.left + inset + innerW,
                bat.bottom - inset);
        fill.setColor(chargingNow ? GREEN : primaryColor);
        canvas.drawRoundRect(inner, 1.5f * u, 1.5f * u, fill);
        if (chargingNow) icon(canvas, ID_FLASH, bat.centerX(), bat.centerY(), 3.4f * u, INK);
    }

    private RectF connectivityCard() {
        return new RectF(pad, gridY, pad + colW, gridY + hA);
    }

    private RectF mediaCard() {
        return new RectF(pad + colW + gap, gridY, getWidth() - pad, gridY + hA);
    }

    private void drawConnectivityCard(Canvas canvas) {
        RectF card = connectivityCard();
        roundRect(canvas, card, 30f * u, glassColor);
        drawConnectivityButton(canvas, ID_AIRPLANE, airplaneOn, ORANGE);
        drawConnectivityButton(canvas, ID_CELL, mobileDataOn, GREEN);
        drawConnectivityButton(canvas, ID_WIFI, wifiOn, BLUE);
        drawConnectivityButton(canvas, ID_BT, btOn, BLUE);
    }

    private void drawConnectivityButton(Canvas canvas, int id, boolean active, int activeColor) {
        Hit h = hit(id);
        if (h == null) return;
        float r = Math.min(colW, hA) / 4f - 14f * u;
        r = Math.max(r, 18f * u);
        if (active) {
            circle(canvas, h.cx, h.cy, r, activeColor);
            icon(canvas, id, h.cx, h.cy, r * 0.46f, WHITE);
        } else {
            circle(canvas, h.cx, h.cy, r, buttonOff);
            icon(canvas, id, h.cx, h.cy, r * 0.46f, night ? WHITE : INK);
        }
    }

    private void drawMediaCard(Canvas canvas) {
        RectF card = mediaCard();
        roundRect(canvas, card, 30f * u, glassColor);
        textPaint.setColor(primaryColor);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(12.5f * u);
        canvas.drawText(t("Medya", "Media", "媒体", "Медиа"),
                card.left + 16f * u, card.top + 26f * u, textPaint);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textPaint.setTextSize(17f * u);
        canvas.drawText(t("Oynatma yok", "Not Playing", "未在播放", "Нет воспроизведения"),
                card.left + 16f * u, card.top + 52f * u, textPaint);
        // Small output indicator in the top-right corner.
        Hit prev = hit(ID_PREV), play = hit(ID_PLAY), next = hit(ID_NEXT);
        if (prev != null && play != null && next != null) {
            icon(canvas, ID_PREV, prev.cx, prev.cy, 8f * u, primaryColor);
            icon(canvas, ID_PLAY, play.cx, play.cy, 11f * u, primaryColor);
            icon(canvas, ID_NEXT, next.cx, next.cy, 8f * u, primaryColor);
        }
    }

    private void drawTogglesAndFocus(Canvas canvas) {
        Hit rotate = hit(ID_ROTATE), silentHit = hit(ID_SILENT);
        float r = 28f * u;
        if (rotate != null) {
            if (rotationLocked) {
                circle(canvas, rotate.cx, rotate.cy, r, 0xFFF2F2F7);
                icon(canvas, ID_ROTATE, rotate.cx, rotate.cy, 12f * u, RED);
            } else {
                circle(canvas, rotate.cx, rotate.cy, r, buttonOff);
                icon(canvas, ID_ROTATE, rotate.cx, rotate.cy, 12f * u, night ? WHITE : INK);
            }
        }
        if (silentHit != null) {
            if (silent) {
                circle(canvas, silentHit.cx, silentHit.cy, r, 0xFFF2F2F7);
                icon(canvas, ID_SILENT, silentHit.cx, silentHit.cy, 12f * u, RED);
            } else {
                circle(canvas, silentHit.cx, silentHit.cy, r, buttonOff);
                icon(canvas, ID_SILENT, silentHit.cx, silentHit.cy, 12f * u, night ? WHITE : INK);
            }
        }
        Hit focus = hit(ID_FOCUS);
        if (focus == null || focus.rect == null) return;
        RectF pill = focus.rect;
        roundRect(canvas, pill, pill.height() / 2f, dndOn ? BLUE : glassColor);
        int iconColor = dndOn ? WHITE : (night ? WHITE : INK);
        icon(canvas, ID_FOCUS, pill.left + 27f * u, pill.centerY(), 10f * u, iconColor);
        textPaint.setColor(iconColor);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(14f * u);
        canvas.drawText(t("Odak", "Focus", "专注", "Фокус"),
                pill.left + 48f * u, pill.centerY() + 4.8f * u, textPaint);
        icon(canvas, ID_CHEVRON, pill.right - 22f * u, pill.centerY(), 6f * u,
                dndOn ? 0xCCFFFFFF : secondaryColor);
    }

    private void drawSliders(Canvas canvas) {
        Hit bright = hit(ID_BRIGHT), vol = hit(ID_VOL);
        if (bright != null && bright.rect != null) {
            drawVerticalSlider(canvas, bright.rect, brightness, ID_BRIGHT, YELLOW);
        }
        if (vol != null && vol.rect != null) {
            float fraction = volumeMax > 0 ? volume / (float) volumeMax : 0f;
            drawVerticalSlider(canvas, vol.rect, fraction, ID_VOL, BLUE);
        }
    }

    private void drawVerticalSlider(Canvas canvas, RectF rect, float fraction, int iconId,
                                    int iconColor) {
        float radius = rect.width() / 2f;
        roundRect(canvas, rect, radius, buttonOff);
        float f = Math.max(0.07f, Math.min(1f, fraction));
        float fillH = Math.max(rect.width(), rect.height() * f);
        RectF fillRect = new RectF(rect.left, rect.bottom - fillH, rect.right, rect.bottom);
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(night ? 0xFFF2F2F7 : WHITE);
        canvas.drawRect(fillRect, fill);
        canvas.restoreToCount(save);
        float iconCy = rect.bottom - radius - 2f * u;
        icon(canvas, iconId, rect.centerX(), iconCy, 10f * u, iconColor);
    }

    private void drawBottom(Canvas canvas) {
        for (int id : bottomItems) {
            Hit h = hit(id);
            if (h == null) continue;
            float r = 28f * u;
            boolean active = (id == ID_FLASH && torch) || (id == ID_SAVER && lowPower);
            int bg;
            int glyphColor;
            if (active) {
                bg = 0xFFF2F2F7;
                glyphColor = id == ID_FLASH ? YELLOW : GREEN;
            } else {
                bg = buttonOff;
                glyphColor = night ? WHITE : INK;
            }
            circle(canvas, h.cx, h.cy, r, bg);
            icon(canvas, id, h.cx, h.cy, 12f * u, glyphColor);
        }
    }

    private void roundRect(Canvas canvas, RectF rect, float radius, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        canvas.drawRoundRect(rect, radius, radius, fill);
    }

    private void circle(Canvas canvas, float cx, float cy, float radius, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        canvas.drawCircle(cx, cy, radius, fill);
    }

    private void icon(Canvas canvas, int id, float cx, float cy, float s, int color) {
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        float w = Math.max(1.4f * u, s * 0.17f);
        switch (id) {
            case ID_ADD:
                stroke.setStrokeWidth(w * 1.15f);
                canvas.drawLine(cx - s * 0.62f, cy, cx + s * 0.62f, cy, stroke);
                canvas.drawLine(cx, cy - s * 0.62f, cx, cy + s * 0.62f, stroke);
                break;
            case ID_POWER:
                stroke.setStrokeWidth(w * 1.1f);
                canvas.drawArc(cx - s * 0.62f, cy - s * 0.5f, cx + s * 0.62f, cy + s * 0.74f,
                        -55f, 290f, false, stroke);
                canvas.drawLine(cx, cy - s * 0.78f, cx, cy - s * 0.12f, stroke);
                break;
            case ID_AIRPLANE: {
                path.reset();
                path.moveTo(cx, cy - s * 0.86f);
                path.quadTo(cx + s * 0.16f, cy - s * 0.6f, cx + s * 0.14f, cy - s * 0.1f);
                path.lineTo(cx + s * 0.8f, cy + s * 0.28f);
                path.lineTo(cx + s * 0.8f, cy + s * 0.46f);
                path.lineTo(cx + s * 0.14f, cy + s * 0.3f);
                path.lineTo(cx + s * 0.14f, cy + s * 0.64f);
                path.lineTo(cx + s * 0.34f, cy + s * 0.82f);
                path.lineTo(cx + s * 0.34f, cy + s * 0.94f);
                path.lineTo(cx, cy + s * 0.82f);
                path.lineTo(cx - s * 0.34f, cy + s * 0.94f);
                path.lineTo(cx - s * 0.34f, cy + s * 0.82f);
                path.lineTo(cx - s * 0.14f, cy + s * 0.64f);
                path.lineTo(cx - s * 0.14f, cy + s * 0.3f);
                path.lineTo(cx - s * 0.8f, cy + s * 0.46f);
                path.lineTo(cx - s * 0.8f, cy + s * 0.28f);
                path.lineTo(cx - s * 0.14f, cy - s * 0.1f);
                path.quadTo(cx - s * 0.16f, cy - s * 0.6f, cx, cy - s * 0.86f);
                path.close();
                canvas.drawPath(path, fill);
                break;
            }
            case ID_CELL: {
                float dotY = cy + s * 0.42f;
                circle(canvas, cx, dotY, s * 0.17f, color);
                stroke.setStrokeWidth(w * 0.85f);
                for (int i = 1; i <= 3; i++) {
                    float rr = s * (0.34f + i * 0.27f);
                    canvas.drawArc(cx - rr, dotY - rr, cx + rr, dotY + rr, 215f, 110f,
                            false, stroke);
                }
                break;
            }
            case ID_WIFI:
            case ID_INTERNET: {
                float dotY = cy + s * 0.55f;
                circle(canvas, cx, dotY, s * 0.16f, color);
                stroke.setStrokeWidth(w * 0.85f);
                for (int i = 1; i <= 3; i++) {
                    float rr = s * (0.28f + i * 0.29f);
                    canvas.drawArc(cx - rr, dotY - rr, cx + rr, dotY + rr, 215f, 110f,
                            false, stroke);
                }
                break;
            }
            case ID_BT:
            case ID_BT_SETTINGS: {
                stroke.setStrokeWidth(w);
                float h = s * 0.8f;
                canvas.drawLine(cx, cy - h, cx, cy + h, stroke);
                canvas.drawLine(cx, cy - h, cx + s * 0.46f, cy - h * 0.45f, stroke);
                canvas.drawLine(cx + s * 0.46f, cy - h * 0.45f, cx - s * 0.42f, cy + h * 0.38f,
                        stroke);
                canvas.drawLine(cx, cy + h, cx + s * 0.46f, cy + h * 0.45f, stroke);
                canvas.drawLine(cx + s * 0.46f, cy + h * 0.45f, cx - s * 0.42f, cy - h * 0.38f,
                        stroke);
                break;
            }
            case ID_ROTATE: {
                RectF body = new RectF(cx - s * 0.52f, cy - s * 0.05f, cx + s * 0.52f,
                        cy + s * 0.82f);
                fill.setColor(color);
                canvas.drawRoundRect(body, s * 0.17f, s * 0.17f, fill);
                stroke.setColor(color);
                stroke.setStrokeWidth(w * 0.95f);
                canvas.drawArc(cx - s * 0.32f, cy - s * 0.76f, cx + s * 0.32f, cy + s * 0.16f,
                        180f, 180f, false, stroke);
                break;
            }
            case ID_FOCUS: {
                // Crescent moon: outer disc minus an offset disc.
                path.reset();
                path.addOval(new RectF(cx - s * 0.78f, cy - s * 0.78f, cx + s * 0.78f,
                        cy + s * 0.78f), Path.Direction.CW);
                Path cut = new Path();
                cut.addOval(new RectF(cx - s * 0.24f, cy - s * 0.95f, cx + s * 1.12f,
                        cy + s * 0.42f), Path.Direction.CW);
                path.op(cut, Path.Op.DIFFERENCE);
                fill.setColor(color);
                canvas.drawPath(path, fill);
                break;
            }
            case ID_SILENT: {
                fill.setColor(color);
                canvas.drawCircle(cx, cy - s * 0.22f, s * 0.4f, fill);
                RectF body = new RectF(cx - s * 0.48f, cy - s * 0.3f, cx + s * 0.48f,
                        cy + s * 0.5f);
                canvas.drawRoundRect(body, s * 0.12f, s * 0.12f, fill);
                RectF lip = new RectF(cx - s * 0.62f, cy + s * 0.4f, cx + s * 0.62f,
                        cy + s * 0.62f);
                canvas.drawRoundRect(lip, s * 0.1f, s * 0.1f, fill);
                circle(canvas, cx, cy + s * 0.78f, s * 0.15f, color);
                stroke.setColor(color);
                stroke.setStrokeWidth(w * 0.8f);
                canvas.drawLine(cx - s * 0.72f, cy - s * 0.62f, cx + s * 0.72f,
                        cy + s * 0.72f, stroke);
                break;
            }
            case ID_DISPLAY: {
                stroke.setColor(color);
                stroke.setStrokeWidth(w);
                RectF screen = new RectF(cx - s * 0.62f, cy - s * 0.52f, cx + s * 0.62f,
                        cy + s * 0.34f);
                canvas.drawRoundRect(screen, s * 0.16f, s * 0.16f, stroke);
                canvas.drawLine(cx, cy + s * 0.38f, cx, cy + s * 0.66f, stroke);
                canvas.drawLine(cx - s * 0.34f, cy + s * 0.68f, cx + s * 0.34f, cy + s * 0.68f,
                        stroke);
                break;
            }
            case ID_CHEVRON: {
                stroke.setColor(color);
                stroke.setStrokeWidth(w * 1.1f);
                canvas.drawLine(cx - s * 0.35f, cy - s * 0.72f, cx + s * 0.4f, cy, stroke);
                canvas.drawLine(cx + s * 0.4f, cy, cx - s * 0.35f, cy + s * 0.72f, stroke);
                break;
            }
            case ID_BRIGHT: {
                circle(canvas, cx, cy, s * 0.34f, color);
                stroke.setStrokeWidth(w * 0.9f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                    canvas.drawLine(cx + cos * s * 0.56f, cy + sin * s * 0.56f,
                            cx + cos * s * 0.86f, cy + sin * s * 0.86f, stroke);
                }
                break;
            }
            case ID_VOL:
            case ID_SOUND: {
                RectF base = new RectF(cx - s * 0.86f, cy - s * 0.24f, cx - s * 0.36f,
                        cy + s * 0.24f);
                canvas.drawRoundRect(base, s * 0.08f, s * 0.08f, fill);
                path.reset();
                path.moveTo(cx - s * 0.42f, cy - s * 0.22f);
                path.lineTo(cx + s * 0.04f, cy - s * 0.62f);
                path.lineTo(cx + s * 0.04f, cy + s * 0.62f);
                path.lineTo(cx - s * 0.42f, cy + s * 0.22f);
                path.close();
                canvas.drawPath(path, fill);
                stroke.setStrokeWidth(w * 0.85f);
                canvas.drawArc(cx - s * 0.25f, cy - s * 0.42f, cx + s * 0.6f, cy + s * 0.42f,
                        -50f, 100f, false, stroke);
                canvas.drawArc(cx - s * 0.25f, cy - s * 0.7f, cx + s * 0.9f, cy + s * 0.7f,
                        -50f, 100f, false, stroke);
                break;
            }
            case ID_PLAY: {
                path.reset();
                path.moveTo(cx - s * 0.45f, cy - s * 0.68f);
                path.lineTo(cx + s * 0.68f, cy);
                path.lineTo(cx - s * 0.45f, cy + s * 0.68f);
                path.close();
                canvas.drawPath(path, fill);
                break;
            }
            case ID_PREV:
            case ID_NEXT: {
                float dir = id == ID_NEXT ? 1f : -1f;
                path.reset();
                path.moveTo(cx - dir * s * 0.55f, cy - s * 0.62f);
                path.lineTo(cx + dir * s * 0.5f, cy);
                path.lineTo(cx - dir * s * 0.55f, cy + s * 0.62f);
                path.close();
                canvas.drawPath(path, fill);
                RectF bar = new RectF(cx + dir * s * 0.48f - s * 0.12f, cy - s * 0.62f,
                        cx + dir * s * 0.48f + s * 0.12f, cy + s * 0.62f);
                canvas.drawRoundRect(bar, s * 0.08f, s * 0.08f, fill);
                break;
            }
            case ID_FLASH: {
                path.reset();
                path.moveTo(cx - s * 0.46f, cy - s * 0.72f);
                path.lineTo(cx + s * 0.46f, cy - s * 0.72f);
                path.lineTo(cx + s * 0.32f, cy - s * 0.3f);
                path.lineTo(cx + s * 0.24f, cy + s * 0.74f);
                path.lineTo(cx - s * 0.24f, cy + s * 0.74f);
                path.lineTo(cx - s * 0.32f, cy - s * 0.3f);
                path.close();
                canvas.drawPath(path, fill);
                fill.setColor(0x55000000);
                canvas.drawRect(cx - s * 0.2f, cy - s * 0.58f, cx + s * 0.2f,
                        cy - s * 0.48f, fill);
                break;
            }
            case ID_SAVER: {
                stroke.setColor(color);
                stroke.setStrokeWidth(w);
                RectF bat = new RectF(cx - s * 0.62f, cy - s * 0.42f, cx + s * 0.5f,
                        cy + s * 0.42f);
                canvas.drawRoundRect(bat, s * 0.16f, s * 0.16f, stroke);
                RectF nub = new RectF(cx + s * 0.54f, cy - s * 0.18f, cx + s * 0.74f,
                        cy + s * 0.18f);
                fill.setColor(color);
                canvas.drawRoundRect(nub, s * 0.08f, s * 0.08f, fill);
                fill.setColor(color);
                canvas.drawRect(cx - s * 0.22f, cy - s * 0.2f, cx + s * 0.06f, cy + s * 0.2f,
                        fill);
                break;
            }
            case ID_SETTINGS: {
                stroke.setColor(color);
                stroke.setStrokeWidth(w * 1.25f);
                canvas.drawCircle(cx, cy, s * 0.3f, stroke);
                stroke.setStrokeWidth(w * 2.1f);
                canvas.drawCircle(cx, cy, s * 0.56f, stroke);
                canvas.drawCircle(cx, cy, s * 0.56f, stroke);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45 + 22.5);
                    float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                    canvas.drawLine(cx + cos * s * 0.52f, cy + sin * s * 0.52f,
                            cx + cos * s * 0.78f, cy + sin * s * 0.78f, stroke);
                }
                break;
            }
            case ID_MODULE: {
                textPaint.setColor(color);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                textPaint.setTextSize(s * 1.35f);
                canvas.drawText("17", cx, cy + s * 0.48f, textPaint);
                break;
            }
            default:
                circle(canvas, cx, cy, s * 0.4f, color);
                break;
        }
    }

    // ------------------------------------------------------------------ touch

    private Hit hitAt(float x, float y) {
        Hit best = null;
        float bestArea = Float.MAX_VALUE;
        for (Hit h : hits.values()) {
            if (h.slider && h.rect != null) {
                if (h.rect.contains(x, y)) {
                    float area = h.rect.width() * h.rect.height();
                    if (area < bestArea) {
                        bestArea = area;
                        best = h;
                    }
                }
            } else {
                float dx = x - h.cx, dy = y - h.cy;
                if (dx * dx + dy * dy <= h.r * h.r) {
                    float area = (float) Math.PI * h.r * h.r;
                    if (area < bestArea) {
                        bestArea = area;
                        best = h;
                    }
                }
            }
        }
        return best;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (lastW != getWidth() || lastH != getHeight() || hits.isEmpty()) buildGeometry();
        if (hits.isEmpty()) return false;
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                Hit h = hitAt(x, y);
                if (h == null) {
                    activeId = 0;
                    setControlling(false);
                    return false;
                }
                activeId = h.id;
                downX = x;
                downY = y;
                moved = false;
                setControlling(true);
                if (h.slider) updateSlider(h.id, y);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (activeId == 0) return false;
                if (Math.abs(x - downX) > touchSlop || Math.abs(y - downY) > touchSlop) {
                    moved = true;
                }
                Hit h = hit(activeId);
                if (h != null && h.slider) updateSlider(activeId, y);
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (activeId == 0) return false;
                Hit h = hit(activeId);
                if (h != null && h.slider) {
                    updateSlider(activeId, y);
                } else if (!moved) {
                    Hit up = hitAt(x, y);
                    if (up != null && up.id == activeId) perform(activeId);
                }
                activeId = 0;
                setControlling(false);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                activeId = 0;
                setControlling(false);
                invalidate();
                return false;
            }
            default:
                return activeId != 0;
        }
    }

    private void updateSlider(int id, float y) {
        Hit h = hit(id);
        if (h == null || h.rect == null) return;
        float fraction = (h.rect.bottom - y) / h.rect.height();
        fraction = Math.max(0.04f, Math.min(1f, fraction));
        Context context = getContext();
        if (context == null) return;
        if (id == ID_BRIGHT) {
            brightness = fraction;
            try {
                int value = Math.max(8, Math.round(fraction * 255f));
                Settings.System.putInt(context.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS, value);
                Settings.System.putInt(context.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            } catch (Throwable ignored) {
                // Brightness permission unavailable.
            }
        } else if (id == ID_VOL) {
            int value = Math.round(fraction * volumeMax);
            volume = value;
            try {
                AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) am.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
            } catch (Throwable ignored) {
                // Volume permission unavailable.
            }
        }
    }

    private void perform(int id) {
        Context context = getContext();
        if (context == null) return;
        try {
            switch (id) {
                case ID_ADD:
                    // iOS "+" opens edit mode; the native ColorOS editor cannot host our overlay,
                    // so this stays a visual affordance.
                    break;
                case ID_POWER:
                    collapseShade(context);
                    break;
                case ID_AIRPLANE:
                    toggleAirplane(context);
                    break;
                case ID_CELL:
                    toggleMobileData(context);
                    break;
                case ID_WIFI:
                    toggleWifi(context);
                    break;
                case ID_BT:
                    toggleBluetooth(context);
                    break;
                case ID_PREV:
                    mediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                    break;
                case ID_PLAY:
                    mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                    break;
                case ID_NEXT:
                    mediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT);
                    break;
                case ID_ROTATE:
                    toggleRotation(context);
                    break;
                case ID_SILENT:
                    toggleSilent(context);
                    break;
                case ID_FOCUS:
                    toggleDnd(context);
                    break;
                case ID_FLASH:
                    toggleTorch(context);
                    break;
                case ID_SAVER:
                    togglePowerSave(context);
                    break;
                case ID_SETTINGS:
                    openSettings(context, new Intent(Settings.ACTION_SETTINGS));
                    break;
                case ID_MODULE:
                    openSettings(context, new Intent().setComponent(new ComponentName(
                            "dev.coloriser17", "io.github.tr1ckyv2.coloriser17.Panel")));
                    break;
                case ID_INTERNET:
                    openSettings(context, new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"));
                    break;
                case ID_BT_SETTINGS:
                    openSettings(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                    break;
                case ID_DISPLAY:
                    openSettings(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS));
                    break;
                case ID_SOUND:
                    openSettings(context, new Intent(Settings.ACTION_SOUND_SETTINGS));
                    break;
                default:
                    break;
            }
        } catch (Throwable ignored) {
            // Never let a control action break the panel.
        }
        refreshState();
        invalidate();
        main.postDelayed(() -> {
            if (!released) {
                refreshState();
                invalidate();
            }
        }, 350L);
    }

    private void collapseShade(Context context) {
        try {
            Object service = context.getSystemService(Context.STATUS_BAR_SERVICE);
            if (service == null) return;
            service.getClass().getMethod("collapsePanels").invoke(service);
        } catch (Throwable ignored) {
            // Shade collapse unavailable.
        }
    }

    private void openSettings(Context context, Intent intent) {
        collapseShade(context);
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(intent);
        } catch (Throwable ignored) {
            // Target not available.
        }
    }

    private void toggleAirplane(Context context) {
        boolean next = !airplaneOn;
        Settings.Global.putInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON,
                next ? 1 : 0);
        Intent intent = new Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        intent.putExtra("state", next);
        context.sendBroadcast(intent);
        airplaneOn = next;
    }

    private void toggleMobileData(Context context) {
        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        if (tm == null) return;
        boolean next = !mobileDataOn;
        try {
            tm.setDataEnabled(next);
            mobileDataOn = next;
        } catch (Throwable ignored) {
            openSettings(context, new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"));
        }
    }

    private void toggleWifi(Context context) {
        boolean next = !wifiOn;
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wm.setWifiEnabled(next)) {
                wifiOn = next;
                return;
            }
        } catch (Throwable ignored) {
            // Fall through to the internet panel.
        }
        openSettings(context, new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"));
    }

    private void toggleBluetooth(Context context) {
        boolean next = !btOn;
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter != null) {
                boolean ok = next ? adapter.enable() : adapter.disable();
                if (ok) {
                    btOn = next;
                    return;
                }
            }
        } catch (Throwable ignored) {
            // Fall through to Bluetooth settings.
        }
        openSettings(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void toggleRotation(Context context) {
        boolean next = !rotationLocked;
        try {
            Settings.System.putInt(context.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, next ? 0 : 1);
            rotationLocked = next;
        } catch (Throwable ignored) {
            // Setting unavailable.
        }
    }

    private void toggleSilent(Context context) {
        boolean next = !silent;
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.setRingerMode(next ? AudioManager.RINGER_MODE_SILENT
                        : AudioManager.RINGER_MODE_NORMAL);
                silent = next;
            }
        } catch (Throwable ignored) {
            // Ringer control unavailable.
        }
    }

    private void toggleDnd(Context context) {
        boolean next = !dndOn;
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.setInterruptionFilter(next
                        ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        : NotificationManager.INTERRUPTION_FILTER_ALL);
                dndOn = next;
            }
        } catch (Throwable ignored) {
            // DND control unavailable.
        }
    }

    private void togglePowerSave(Context context) {
        boolean next = !lowPower;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                // Writing the global flag is observed by PowerManagerService.
                Settings.Global.putInt(context.getContentResolver(), "low_power", next ? 1 : 0);
                lowPower = pm.isPowerSaveMode();
            }
        } catch (Throwable ignored) {
            // Battery saver control unavailable.
        }
    }

    private void toggleTorch(Context context) {
        try {
            CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            if (torchCameraId == null) {
                for (String id : cm.getCameraIdList()) {
                    Boolean flash = cm.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (Boolean.TRUE.equals(flash)) {
                        torchCameraId = id;
                        break;
                    }
                }
            }
            if (torchCameraId == null) return;
            cm.setTorchMode(torchCameraId, !torch);
            torch = !torch;
        } catch (Throwable ignored) {
            // Torch unavailable.
        }
    }

    private void mediaKey(Context context, int keyCode) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Throwable ignored) {
            // Media keys unavailable.
        }
    }

    private static String t(String tr, String en, String zh, String ru) {
        String language = Locale.getDefault().getLanguage();
        if ("tr".equals(language)) return tr;
        if ("zh".equals(language)) return zh;
        if ("ru".equals(language)) return ru;
        return en;
    }
}
