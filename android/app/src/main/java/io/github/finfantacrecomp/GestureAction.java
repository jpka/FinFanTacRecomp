package io.github.finfantacrecomp;

/**
 * What a gesture presses. {@link #id} is the stable key stored in the
 * settings; never rename one. The Android key each action sends is chosen in
 * {@link GestureControlsView#keyFor(GestureAction)} and follows the shipped
 * keybinds.ini player-1 layout.
 */
enum GestureAction {
    NONE("none", "Nothing"),
    CIRCLE("circle", "Circle (confirm)"),
    CROSS("cross", "Cross (cancel)"),
    SQUARE("square", "Square"),
    TRIANGLE("triangle", "Triangle"),
    L1("l1", "L1"),
    R1("r1", "R1"),
    L2("l2", "L2"),
    R2("r2", "R2"),
    START("start", "Start"),
    SELECT("select", "Select"),
    UP("up", "D-pad up"),
    DOWN("down", "D-pad down"),
    LEFT("left", "D-pad left"),
    RIGHT("right", "D-pad right"),
    GAME_SPEED("game_speed", "Cycle game speed (60/90/120 FPS)");

    final String id;
    final String label;

    GestureAction(String id, String label) {
        this.id = id;
        this.label = label;
    }

    static GestureAction fromId(String id) {
        for (GestureAction a : values()) if (a.id.equals(id)) return a;
        return null;
    }
}
