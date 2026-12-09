package io.github.finfantacrecomp;

/**
 * Turns raw touch points into stick directions and {@link Gesture}s.
 *
 * Plain Java with no Android types, so it can be unit-tested on a desktop JVM
 * (android/tests/GestureRecognizerTest.java). {@link GestureControlsView}
 * feeds it MotionEvents and turns its output into key presses.
 *
 * One finger is a floating left analog stick: wherever the finger lands is
 * the stick's centre, and dragging away from it deflects the stick. Dragging
 * past full travel pulls the centre along, so reversing direction responds at
 * once. A touch that never leaves the deadzone is a tap, or a long press once
 * held long enough (the stick keeps working during a long press).
 *
 * A second finger turns the touch into a multi-finger gesture: the stick
 * returns to centre and nothing steers until every finger has lifted.
 * Multi-finger swipes and pinches fire as soon as they travel far enough;
 * taps fire when the last finger lifts.
 */
final class GestureRecognizer {
    static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8;

    interface Listener {
        /** Stick direction bitmask (UP/DOWN/LEFT/RIGHT); 0 = centred. */
        void onDirections(int mask);
        /** A gesture fired. A {@link Gesture#hold} gesture stays down until {@link #onGestureEnd}. */
        void onGesture(Gesture gesture);
        void onGestureEnd(Gesture gesture);
    }

    static final class Params {
        float deadzone = 36f;
        float radius = 144f;
        float swipe = 168f;
        long longPressMs = 450;
        long tapMs = 300;
        boolean eightWay = true;
    }

    private enum Phase { IDLE, SINGLE, MULTI }

    /** Hysteresis, in degrees, before the stick leaves its current direction. */
    private static final double SECTOR_STICKINESS = 8.0;
    /** The stick recentres once the finger is back within this share of the deadzone. */
    private static final float RELEASE_SHARE = 0.75f;
    private static final int MAX_POINTERS = 10;

    private final Listener listener;
    private Params params;

    // Active pointers, by slot.
    private final int[] ids = new int[MAX_POINTERS];
    private final boolean[] live = new boolean[MAX_POINTERS];
    private final float[] x = new float[MAX_POINTERS];
    private final float[] y = new float[MAX_POINTERS];
    // Multi-finger baseline per slot.
    private final boolean[] inBase = new boolean[MAX_POINTERS];
    private final float[] baseX = new float[MAX_POINTERS];
    private final float[] baseY = new float[MAX_POINTERS];
    private int count;

    private Phase phase = Phase.IDLE;
    private Gesture held;

    // One-finger stick.
    private float anchorX, anchorY;
    private long downTime;
    private boolean moved;
    private boolean longDone;
    private int sector = -1;
    private int dirs;

    // Multi-finger gesture.
    private long multiStart;
    private int maxFingers;
    private int baseFingers;
    private float baseCx, baseCy, baseSpan;
    private boolean multiMoved;
    private boolean consumed;
    private boolean lifting;

    GestureRecognizer(Listener listener, Params params) {
        this.listener = listener;
        this.params = params;
    }

    void setParams(Params params) {
        this.params = params;
    }

    // ── Input ────────────────────────────────────────────────────────────────

    void down(int id, float px, float py, long t) {
        int slot = slotFor(id, true);
        if (slot < 0) return;
        x[slot] = px;
        y[slot] = py;
        switch (phase) {
            case IDLE:
                phase = Phase.SINGLE;
                anchorX = px;
                anchorY = py;
                downTime = t;
                moved = false;
                longDone = false;
                sector = -1;
                setDirections(0);
                break;
            case SINGLE:
                // A second finger: the stick lets go and this becomes a multi-finger gesture.
                setDirections(0);
                endHeld();
                phase = Phase.MULTI;
                multiStart = t;
                maxFingers = count;
                multiMoved = false;
                consumed = false;
                lifting = false;
                rebase();
                break;
            case MULTI:
                if (!consumed && !lifting) {
                    maxFingers = Math.max(maxFingers, count);
                    rebase();
                }
                break;
        }
    }

    /** Update one pointer's position; call {@link #moved(long)} after updating all of them. */
    void move(int id, float px, float py) {
        int slot = slotFor(id, false);
        if (slot < 0) return;
        x[slot] = px;
        y[slot] = py;
    }

    void moved(long t) {
        if (phase == Phase.SINGLE) {
            trackStick();
        } else if (phase == Phase.MULTI) {
            trackMulti();
        }
        tick(t);
    }

    void up(int id, long t) {
        int slot = slotFor(id, false);
        if (slot < 0) return;
        live[slot] = false;
        inBase[slot] = false;
        count--;
        if (phase == Phase.SINGLE) {
            if (held != null) {
                endHeld();
            } else if (!moved && !longDone && t - downTime <= params.tapMs) {
                fire(Gesture.TAP);
            }
            setDirections(0);
            phase = Phase.IDLE;
        } else if (phase == Phase.MULTI) {
            endHeld();
            if (count > 0) {
                lifting = true;
                return;
            }
            if (!consumed && !multiMoved && t - multiStart <= params.tapMs) {
                fire(Gesture.tap(maxFingers));
            }
            phase = Phase.IDLE;
        }
        if (count <= 0) reset();
    }

    /** The touch stream was cancelled: release everything without firing. */
    void cancel() {
        endHeld();
        setDirections(0);
        reset();
    }

    /** Fires long presses; call at {@link #deadline()}. */
    void tick(long t) {
        long due = deadline();
        if (due < 0 || t < due) return;
        if (phase == Phase.SINGLE) {
            longDone = true;
            fire(Gesture.LONG_PRESS);
        } else if (phase == Phase.MULTI) {
            consumed = true;
            fire(Gesture.longPress(baseFingers));
        }
    }

    /** Uptime at which {@link #tick(long)} should run next, or -1 if nothing is pending. */
    long deadline() {
        if (phase == Phase.SINGLE && !moved && !longDone) return downTime + params.longPressMs;
        if (phase == Phase.MULTI && !consumed && !multiMoved && !lifting) return multiStart + params.longPressMs;
        return -1;
    }

    // ── For drawing feedback ─────────────────────────────────────────────────

    boolean stickActive() { return phase == Phase.SINGLE; }
    float anchorX() { return anchorX; }
    float anchorY() { return anchorY; }
    float fingerX() { return x[firstLive()]; }
    float fingerY() { return y[firstLive()]; }
    int directions() { return dirs; }

    // ── Internals ────────────────────────────────────────────────────────────

    private void trackStick() {
        int s = firstLive();
        float dx = x[s] - anchorX;
        float dy = y[s] - anchorY;
        float dist = (float) Math.hypot(dx, dy);
        if (dist > params.radius) {
            // Pull the centre along behind the finger.
            float pull = (dist - params.radius) / dist;
            anchorX += dx * pull;
            anchorY += dy * pull;
            dx = x[s] - anchorX;
            dy = y[s] - anchorY;
            dist = params.radius;
        }
        if (dist > params.deadzone) moved = true;
        float threshold = dirs != 0 ? params.deadzone * RELEASE_SHARE : params.deadzone;
        if (dist <= threshold) {
            sector = -1;
            setDirections(0);
            return;
        }
        // 0 deg = right, 90 deg = down (screen coordinates).
        double angle = Math.toDegrees(Math.atan2(dy, dx));
        int sectors = params.eightWay ? 8 : 4;
        double width = 360.0 / sectors;
        if (sector >= 0) {
            double diff = Math.abs(normalize(angle - sector * width));
            if (diff <= width / 2 + SECTOR_STICKINESS) {
                setDirections(maskFor(sector, sectors));
                return;
            }
        }
        sector = (int) Math.round(angle / width);
        sector = ((sector % sectors) + sectors) % sectors;
        setDirections(maskFor(sector, sectors));
    }

    private void trackMulti() {
        if (consumed || lifting) return;
        float cx = 0, cy = 0;
        int n = 0;
        for (int i = 0; i < MAX_POINTERS; i++) {
            if (!inBase[i]) continue;
            if (Math.hypot(x[i] - baseX[i], y[i] - baseY[i]) > params.deadzone) multiMoved = true;
            cx += x[i];
            cy += y[i];
            n++;
        }
        if (n == 0) return;
        cx /= n;
        cy /= n;
        float dcx = cx - baseCx;
        float dcy = cy - baseCy;
        float centroidMove = (float) Math.hypot(dcx, dcy);
        if (baseFingers == 2) {
            float spanChange = span() - baseSpan;
            if (Math.abs(spanChange) >= params.swipe * 0.75f && Math.abs(spanChange) > centroidMove) {
                consumed = true;
                fire(spanChange < 0 ? Gesture.PINCH_IN : Gesture.PINCH_OUT);
                return;
            }
        }
        if (centroidMove >= params.swipe) {
            int dir = Math.abs(dcx) >= Math.abs(dcy)
                    ? (dcx < 0 ? LEFT : RIGHT)
                    : (dcy < 0 ? UP : DOWN);
            consumed = true;
            fire(Gesture.swipe(baseFingers, dir));
        }
    }

    /** Re-measure the multi-finger baseline from the fingers down now. */
    private void rebase() {
        float cx = 0, cy = 0;
        int n = 0;
        for (int i = 0; i < MAX_POINTERS; i++) {
            inBase[i] = live[i];
            if (!live[i]) continue;
            baseX[i] = x[i];
            baseY[i] = y[i];
            cx += x[i];
            cy += y[i];
            n++;
        }
        baseFingers = n;
        baseCx = n > 0 ? cx / n : 0;
        baseCy = n > 0 ? cy / n : 0;
        baseSpan = span();
    }

    /** Distance between the two baseline fingers (0 unless exactly two). */
    private float span() {
        int a = -1, b = -1;
        for (int i = 0; i < MAX_POINTERS; i++) {
            if (!inBase[i]) continue;
            if (a < 0) a = i;
            else if (b < 0) b = i;
            else return 0;
        }
        if (a < 0 || b < 0) return 0;
        return (float) Math.hypot(x[a] - x[b], y[a] - y[b]);
    }

    private void fire(Gesture g) {
        if (g == null) return;
        if (g.hold) {
            endHeld();
            held = g;
        }
        listener.onGesture(g);
    }

    private void endHeld() {
        if (held == null) return;
        Gesture g = held;
        held = null;
        listener.onGestureEnd(g);
    }

    private void setDirections(int mask) {
        if (mask == dirs) return;
        dirs = mask;
        listener.onDirections(mask);
    }

    private void reset() {
        for (int i = 0; i < MAX_POINTERS; i++) {
            live[i] = false;
            inBase[i] = false;
        }
        count = 0;
        phase = Phase.IDLE;
        held = null;
        sector = -1;
    }

    private int slotFor(int id, boolean create) {
        for (int i = 0; i < MAX_POINTERS; i++) if (live[i] && ids[i] == id) return i;
        if (!create) return -1;
        for (int i = 0; i < MAX_POINTERS; i++) {
            if (!live[i]) {
                live[i] = true;
                inBase[i] = false;
                ids[i] = id;
                count++;
                return i;
            }
        }
        return -1;
    }

    private int firstLive() {
        for (int i = 0; i < MAX_POINTERS; i++) if (live[i]) return i;
        return 0;
    }

    private static double normalize(double degrees) {
        double d = degrees % 360.0;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    private static int maskFor(int sector, int sectors) {
        if (sectors == 4) {
            switch (sector) {
                case 0: return RIGHT;
                case 1: return DOWN;
                case 2: return LEFT;
                default: return UP;
            }
        }
        switch (sector) {
            case 0: return RIGHT;
            case 1: return RIGHT | DOWN;
            case 2: return DOWN;
            case 3: return DOWN | LEFT;
            case 4: return LEFT;
            case 5: return LEFT | UP;
            case 6: return UP;
            default: return UP | RIGHT;
        }
    }
}
