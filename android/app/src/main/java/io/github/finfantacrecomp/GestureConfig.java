package io.github.finfantacrecomp;

import java.util.EnumMap;
import java.util.Map;

/**
 * Gesture control settings: the button each gesture presses and the tuning
 * of the recognizer. Plain Java (no Android types) so the recognizer can be
 * tested on a desktop JVM.
 *
 * Stored as one "key=value" line per setting. The launcher hands the
 * serialized text to the game process in the start intent, because the game
 * runs in its own process and must not depend on another process's
 * SharedPreferences cache.
 */
final class GestureConfig {
    static final int DEADZONE_MIN = 4, DEADZONE_MAX = 40, DEADZONE_DEFAULT = 12;
    static final int RADIUS_MIN = 24, RADIUS_MAX = 160, RADIUS_DEFAULT = 48;
    static final int SWIPE_MIN = 24, SWIPE_MAX = 160, SWIPE_DEFAULT = 56;
    static final int LONG_PRESS_MIN = 250, LONG_PRESS_MAX = 1200, LONG_PRESS_DEFAULT = 450;
    static final int TAP_MIN = 120, TAP_MAX = 600, TAP_DEFAULT = 300;

    final EnumMap<Gesture, GestureAction> actions = new EnumMap<>(Gesture.class);
    /** Drag distance, in dp, before the stick leaves centre (and a touch stops being a tap). */
    int deadzoneDp = DEADZONE_DEFAULT;
    /** Full stick travel in dp; dragging further pulls the stick's centre along. */
    int radiusDp = RADIUS_DEFAULT;
    /** Distance, in dp, that multi-finger swipes and pinches must travel. */
    int swipeDp = SWIPE_DEFAULT;
    int longPressMs = LONG_PRESS_DEFAULT;
    /** A touch held longer than this is not a tap. */
    int tapMs = TAP_DEFAULT;
    /** 8-way stick (diagonals) or 4-way (one direction at a time). */
    boolean eightWay = true;
    boolean haptics = true;
    /** Draw a faint stick ring and the name of each button pressed. */
    boolean feedback = false;

    GestureConfig() {
        for (Gesture g : Gesture.values()) actions.put(g, g.defaultAction);
    }

    GestureAction action(Gesture g) {
        GestureAction a = actions.get(g);
        return a != null ? a : GestureAction.NONE;
    }

    String serialize() {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Gesture, GestureAction> e : actions.entrySet()) {
            out.append("gesture.").append(e.getKey().id).append('=').append(e.getValue().id).append('\n');
        }
        out.append("deadzone_dp=").append(deadzoneDp).append('\n');
        out.append("radius_dp=").append(radiusDp).append('\n');
        out.append("swipe_dp=").append(swipeDp).append('\n');
        out.append("long_press_ms=").append(longPressMs).append('\n');
        out.append("tap_ms=").append(tapMs).append('\n');
        out.append("eight_way=").append(eightWay).append('\n');
        out.append("haptics=").append(haptics).append('\n');
        out.append("feedback=").append(feedback).append('\n');
        return out.toString();
    }

    /** Lenient: unknown keys are ignored and bad values keep their defaults. */
    static GestureConfig parse(String text) {
        GestureConfig c = new GestureConfig();
        if (text == null) return c;
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            if (key.startsWith("gesture.")) {
                Gesture g = Gesture.fromId(key.substring("gesture.".length()));
                GestureAction a = GestureAction.fromId(value);
                if (g != null && a != null) c.actions.put(g, a);
                continue;
            }
            switch (key) {
                case "deadzone_dp": c.deadzoneDp = clamp(value, DEADZONE_MIN, DEADZONE_MAX, c.deadzoneDp); break;
                case "radius_dp": c.radiusDp = clamp(value, RADIUS_MIN, RADIUS_MAX, c.radiusDp); break;
                case "swipe_dp": c.swipeDp = clamp(value, SWIPE_MIN, SWIPE_MAX, c.swipeDp); break;
                case "long_press_ms": c.longPressMs = clamp(value, LONG_PRESS_MIN, LONG_PRESS_MAX, c.longPressMs); break;
                case "tap_ms": c.tapMs = clamp(value, TAP_MIN, TAP_MAX, c.tapMs); break;
                case "eight_way": c.eightWay = Boolean.parseBoolean(value); break;
                case "haptics": c.haptics = Boolean.parseBoolean(value); break;
                case "feedback": c.feedback = Boolean.parseBoolean(value); break;
                default: break;
            }
        }
        return c;
    }

    /** Recognizer tuning in pixels for a screen density (px per dp). */
    GestureRecognizer.Params params(float density) {
        GestureRecognizer.Params p = new GestureRecognizer.Params();
        p.deadzone = deadzoneDp * density;
        // Travel must exceed the deadzone, or the stick could never engage.
        p.radius = Math.max(radiusDp, deadzoneDp + 8) * density;
        p.swipe = swipeDp * density;
        p.longPressMs = longPressMs;
        p.tapMs = tapMs;
        p.eightWay = eightWay;
        return p;
    }

    private static int clamp(String value, int min, int max, int fallback) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(value)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
