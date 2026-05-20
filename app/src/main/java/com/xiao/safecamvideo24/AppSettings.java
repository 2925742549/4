package com.xiao.safecamvideo24;

import android.content.Context;
import android.content.SharedPreferences;

final class AppSettings {
    private static final String PREF = "safe_cam_video24_settings";

    static final String KEY_PIN = "pin";
    static final String KEY_PORT = "port";
    static final String KEY_VIDEO_RECORDING = "video_recording";
    static final String KEY_SEGMENT_MINUTES = "segment_minutes";
    static final String KEY_RETENTION_HOURS = "retention_hours";
    static final String KEY_MAX_STORAGE_MB = "max_storage_mb";
    static final String KEY_AUTO_START = "auto_start";
    static final String KEY_TORCH = "torch_enabled";
    static final String KEY_PREVIEW_NIGHT = "preview_night";
    static final String KEY_PREVIEW_GRAY = "preview_gray";
    static final String KEY_PREVIEW_BRIGHTNESS = "preview_brightness";
    static final String KEY_PREVIEW_CONTRAST = "preview_contrast";
    static final String KEY_VIDEO_QUALITY = "video_quality";

    private AppSettings() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static String pin(Context c) {
        String v = prefs(c).getString(KEY_PIN, "123456");
        if (v == null || v.trim().length() < 4) return "123456";
        return v.trim();
    }

    static int port(Context c) {
        return clamp(prefs(c).getInt(KEY_PORT, 8080), 1024, 65535);
    }

    static boolean videoRecording(Context c) {
        return prefs(c).getBoolean(KEY_VIDEO_RECORDING, true);
    }

    static int segmentMinutes(Context c) {
        return clamp(prefs(c).getInt(KEY_SEGMENT_MINUTES, 5), 1, 60);
    }

    static int retentionHours(Context c) {
        return clamp(prefs(c).getInt(KEY_RETENTION_HOURS, 72), 1, 24 * 30);
    }

    static int maxStorageMb(Context c) {
        return clamp(prefs(c).getInt(KEY_MAX_STORAGE_MB, 60000), 100, 102400);
    }

    static boolean autoStart(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_START, false);
    }

    static boolean torchEnabled(Context c) {
        return prefs(c).getBoolean(KEY_TORCH, false);
    }

    static boolean previewNight(Context c) {
        return prefs(c).getBoolean(KEY_PREVIEW_NIGHT, true);
    }

    static boolean previewGray(Context c) {
        return prefs(c).getBoolean(KEY_PREVIEW_GRAY, false);
    }

    static int previewBrightness(Context c) {
        return clamp(prefs(c).getInt(KEY_PREVIEW_BRIGHTNESS, 35), 0, 100);
    }

    static int previewContrast(Context c) {
        return clamp(prefs(c).getInt(KEY_PREVIEW_CONTRAST, 20), 0, 100);
    }

    static String videoQuality(Context c) {
        String v = prefs(c).getString(KEY_VIDEO_QUALITY, "HD");
        if (v == null) return "HD";
        if ("SD".equals(v) || "HD".equals(v) || "FHD".equals(v)) return v;
        return "HD";
    }

    static int clamp(int v, int min, int max) {
        if (v < min) return min;
        if (v > max) return max;
        return v;
    }
}
