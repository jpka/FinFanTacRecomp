package io.github.finfantacrecomp;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Touch control settings, kept in the launcher process. The game process
 * receives them in its start intent (see {@link GameActivity}).
 */
final class ControlPrefs {
    /** Touch control schemes. The ids are stored; never rename one. */
    static final String MODE_GESTURES = "gestures";
    static final String MODE_PAD = "pad";
    static final String MODE_OFF = "off";

    private static final String PREFS = "launcher";
    private static final String KEY_MODE = "touch_mode";
    /** Pre-gesture setting: on-screen pad on (true) or off. */
    private static final String KEY_LEGACY_TOUCH = "touch_controls";
    private static final String KEY_GESTURES = "gesture_config";

    private ControlPrefs() {}

    static String mode(Context context) {
        SharedPreferences p = prefs(context);
        String mode = p.getString(KEY_MODE, null);
        if (MODE_GESTURES.equals(mode) || MODE_PAD.equals(mode) || MODE_OFF.equals(mode)) return mode;
        // Someone who turned the old on-screen pad off keeps no touch controls.
        if (p.contains(KEY_LEGACY_TOUCH) && !p.getBoolean(KEY_LEGACY_TOUCH, true)) return MODE_OFF;
        return MODE_GESTURES;
    }

    static void setMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_MODE, mode).commit();
    }

    static GestureConfig gestures(Context context) {
        return GestureConfig.parse(prefs(context).getString(KEY_GESTURES, null));
    }

    static void setGestures(Context context, GestureConfig config) {
        prefs(context).edit().putString(KEY_GESTURES, config.serialize()).commit();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
