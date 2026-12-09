package io.github.finfantacrecomp;

/**
 * The touch gestures the gesture control scheme recognizes, other than the
 * one-finger drag, which is always the left analog stick.
 *
 * {@link #id} is the stable key stored in the settings; never rename one.
 * A hold gesture keeps its button pressed until the fingers lift; every other
 * gesture taps its button once.
 */
enum Gesture {
    TAP("tap", "Tap", 1, false, GestureAction.CIRCLE),
    LONG_PRESS("long_press", "Long press (held)", 1, true, GestureAction.SQUARE),
    TWO_FINGER_TAP("two_tap", "Two-finger tap", 2, false, GestureAction.CROSS),
    TWO_FINGER_LONG_PRESS("two_long_press", "Two-finger long press (held)", 2, true, GestureAction.SELECT),
    THREE_FINGER_TAP("three_tap", "Three-finger tap", 3, false, GestureAction.TRIANGLE),
    THREE_FINGER_LONG_PRESS("three_long_press", "Three-finger long press (held)", 3, true, GestureAction.START),
    TWO_FINGER_SWIPE_LEFT("two_swipe_left", "Two-finger swipe left", 2, false, GestureAction.L1),
    TWO_FINGER_SWIPE_RIGHT("two_swipe_right", "Two-finger swipe right", 2, false, GestureAction.R1),
    TWO_FINGER_SWIPE_UP("two_swipe_up", "Two-finger swipe up", 2, false, GestureAction.L2),
    TWO_FINGER_SWIPE_DOWN("two_swipe_down", "Two-finger swipe down", 2, false, GestureAction.R2),
    PINCH_IN("pinch_in", "Pinch in", 2, false, GestureAction.NONE),
    PINCH_OUT("pinch_out", "Pinch out (spread)", 2, false, GestureAction.NONE),
    THREE_FINGER_SWIPE_LEFT("three_swipe_left", "Three-finger swipe left", 3, false, GestureAction.NONE),
    THREE_FINGER_SWIPE_RIGHT("three_swipe_right", "Three-finger swipe right", 3, false, GestureAction.GAME_SPEED),
    THREE_FINGER_SWIPE_UP("three_swipe_up", "Three-finger swipe up", 3, false, GestureAction.NONE),
    THREE_FINGER_SWIPE_DOWN("three_swipe_down", "Three-finger swipe down", 3, false, GestureAction.NONE);

    final String id;
    final String label;
    final int fingers;
    final boolean hold;
    final GestureAction defaultAction;

    Gesture(String id, String label, int fingers, boolean hold, GestureAction defaultAction) {
        this.id = id;
        this.label = label;
        this.fingers = fingers;
        this.hold = hold;
        this.defaultAction = defaultAction;
    }

    static Gesture fromId(String id) {
        for (Gesture g : values()) if (g.id.equals(id)) return g;
        return null;
    }

    static Gesture tap(int fingers) {
        switch (fingers) {
            case 1: return TAP;
            case 2: return TWO_FINGER_TAP;
            case 3: return THREE_FINGER_TAP;
            default: return null;
        }
    }

    static Gesture longPress(int fingers) {
        switch (fingers) {
            case 1: return LONG_PRESS;
            case 2: return TWO_FINGER_LONG_PRESS;
            case 3: return THREE_FINGER_LONG_PRESS;
            default: return null;
        }
    }

    /** dir: one of GestureRecognizer.UP/DOWN/LEFT/RIGHT. */
    static Gesture swipe(int fingers, int dir) {
        if (fingers == 2) {
            switch (dir) {
                case GestureRecognizer.LEFT: return TWO_FINGER_SWIPE_LEFT;
                case GestureRecognizer.RIGHT: return TWO_FINGER_SWIPE_RIGHT;
                case GestureRecognizer.UP: return TWO_FINGER_SWIPE_UP;
                case GestureRecognizer.DOWN: return TWO_FINGER_SWIPE_DOWN;
                default: return null;
            }
        }
        if (fingers == 3) {
            switch (dir) {
                case GestureRecognizer.LEFT: return THREE_FINGER_SWIPE_LEFT;
                case GestureRecognizer.RIGHT: return THREE_FINGER_SWIPE_RIGHT;
                case GestureRecognizer.UP: return THREE_FINGER_SWIPE_UP;
                case GestureRecognizer.DOWN: return THREE_FINGER_SWIPE_DOWN;
                default: return null;
            }
        }
        return null;
    }
}
