package com.particlesdevs.photoncamera.settings;

import android.content.Context;

/** Per selected lens; the capture session freezes this setting before accepting frames. */
public final class Iris27008ExternalLensSettings {
    public static final String KEY = "pref_iris_27008_external_lens";
    private static final String STORE = "iris27008_external_lens";
    private Iris27008ExternalLensSettings() {}
    private static String key(String lens) {
        if (lens == null) return "";
        String value = lens.trim();
        // Camera2 and Spektra use different separators for the same physical lens.
        int split = Math.max(value.lastIndexOf('-'), value.lastIndexOf('/'));
        return value.substring(split + 1);
    }
    private static boolean valid(String lens) { return !key(lens).isEmpty(); }
    public static boolean read(Context context, String lens) {
        return context != null && valid(lens) && context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(key(lens), false);
    }
    public static boolean write(Context context, String lens, boolean enabled) {
        if (context == null || !valid(lens)) return false;
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putBoolean(key(lens), enabled).apply();
        return true;
    }
    /** Sensor samples and CFA remain in their native order. Only display/output coordinates change. */
    public static int orient(int sensorDegrees, boolean inverted) {
        return inverted ? Math.floorMod(sensorDegrees + 180, 360) : sensorDegrees;
    }
}
