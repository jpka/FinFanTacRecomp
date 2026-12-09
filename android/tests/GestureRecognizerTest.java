package io.github.finfantacrecomp;

import java.util.ArrayList;
import java.util.List;

/**
 * Desktop-JVM test of the gesture recognizer and its settings (no Android
 * SDK needed). From the repository root:
 *
 *   d=android/app/src/main/java/io/github/finfantacrecomp
 *   javac -d build/gesture-test $d/Gesture.java $d/GestureAction.java \
 *       $d/GestureConfig.java $d/GestureRecognizer.java android/tests/GestureRecognizerTest.java
 *   java -ea -cp build/gesture-test io.github.finfantacrecomp.GestureRecognizerTest
 */
public final class GestureRecognizerTest {
    private static final List<String> events = new ArrayList<>();
    private static int failures;

    private static final GestureRecognizer.Listener LOG = new GestureRecognizer.Listener() {
        @Override public void onDirections(int mask) { events.add("dir:" + dirs(mask)); }
        @Override public void onGesture(Gesture g) { events.add("on:" + g.id); }
        @Override public void onGestureEnd(Gesture g) { events.add("off:" + g.id); }
    };

    private static String dirs(int mask) {
        if (mask == 0) return "0";
        StringBuilder s = new StringBuilder();
        if ((mask & GestureRecognizer.UP) != 0) s.append('U');
        if ((mask & GestureRecognizer.DOWN) != 0) s.append('D');
        if ((mask & GestureRecognizer.LEFT) != 0) s.append('L');
        if ((mask & GestureRecognizer.RIGHT) != 0) s.append('R');
        return s.toString();
    }

    /** density 1: deadzone 12, travel 48, swipe 56, long press 450 ms, tap 300 ms. */
    private static GestureRecognizer fresh(boolean eightWay) {
        events.clear();
        GestureConfig c = new GestureConfig();
        c.eightWay = eightWay;
        return new GestureRecognizer(LOG, c.params(1f));
    }

    private static void drag(GestureRecognizer r, int id, float x, float y, long t) {
        r.move(id, x, y);
        r.moved(t);
    }

    private static void expect(String name, String... want) {
        String got = String.join(" ", events);
        String exp = String.join(" ", want);
        if (got.equals(exp)) {
            System.out.println("ok   " + name);
        } else {
            failures++;
            System.out.println("FAIL " + name + "\n     want: " + exp + "\n     got:  " + got);
        }
    }

    public static void main(String[] args) {
        GestureRecognizer r;

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 104, 103, 50);
        r.up(0, 120);
        expect("short still touch is a tap", "on:tap");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.up(0, 400);
        expect("slow touch is not a tap");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 108, 100, 30);
        drag(r, 0, 130, 102, 60);
        drag(r, 0, 131, 140, 90);
        drag(r, 0, 100, 140, 120);
        r.up(0, 150);
        expect("drag steers the stick and is not a tap", "dir:R", "dir:DR", "dir:D", "dir:0");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 130, 108, 30);   // 15 deg below right: right
        drag(r, 0, 130, 116, 60);   // ~28 deg: inside the stickiness margin, still right
        drag(r, 0, 130, 125, 90);   // ~40 deg: down-right
        expect("direction hysteresis", "dir:R", "dir:DR");

        r = fresh(false);
        r.down(0, 100, 100, 0);
        drag(r, 0, 130, 125, 30);   // ~40 deg, 4-way: right
        drag(r, 0, 120, 130, 60);   // ~56 deg: past 45 + 8, down
        expect("4-way stick has no diagonals", "dir:R", "dir:D");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 250, 100, 30);   // past full travel: centre follows to x=202
        drag(r, 0, 180, 100, 60);   // 22 left of the new centre
        expect("centre follows the finger, so reversing is immediate", "dir:R", "dir:L");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 120, 100, 30);
        drag(r, 0, 109, 100, 60);   // 9 px: inside 12 but outside the 0.75 release share
        drag(r, 0, 107, 100, 90);   // 7 px: released
        expect("deadzone release hysteresis", "dir:R", "dir:0");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.tick(449);
        r.tick(450);
        drag(r, 0, 100, 60, 500);
        r.up(0, 700);
        expect("long press holds and the stick still works", "on:long_press", "dir:U", "off:long_press", "dir:0");
        r = fresh(true);
        r.down(0, 100, 100, 0);
        if (r.deadline() != 450) { failures++; System.out.println("FAIL deadline " + r.deadline()); }
        drag(r, 0, 130, 100, 100);
        if (r.deadline() != -1) { failures++; System.out.println("FAIL deadline after move"); }
        r.tick(1000);
        r.up(0, 1000);
        expect("moving cancels the long press", "dir:R", "dir:0");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 300, 100, 40);
        r.up(0, 150);
        r.up(1, 170);
        expect("two-finger tap", "on:two_tap");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 200, 100, 20);
        r.down(2, 300, 100, 40);
        r.up(2, 150);
        r.up(1, 160);
        r.up(0, 170);
        expect("three-finger tap", "on:three_tap");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 140, 100, 30);
        r.down(1, 300, 100, 60);
        r.up(1, 160);
        r.up(0, 170);
        expect("second finger centres the stick, then taps", "dir:R", "dir:0", "on:two_tap");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 200, 100, 10);
        r.move(0, 60, 102);
        drag(r, 1, 160, 102, 60);
        r.move(0, 30, 102);
        drag(r, 1, 130, 102, 90);
        r.up(0, 120);
        r.up(1, 130);
        expect("two-finger swipe left fires once, and no tap", "on:two_swipe_left");

        r = fresh(true);
        r.down(0, 100, 300, 0);
        r.down(1, 200, 300, 10);
        r.down(2, 300, 300, 20);
        r.move(0, 100, 240);
        r.move(1, 200, 240);
        drag(r, 2, 300, 240, 80);
        expect("three-finger swipe up", "on:three_swipe_up");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 300, 100, 10);
        r.move(0, 70, 100);
        drag(r, 1, 330, 100, 60);
        expect("spread is pinch out", "on:pinch_out");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 300, 100, 10);
        r.move(0, 130, 100);
        drag(r, 1, 270, 100, 60);
        expect("pinch in", "on:pinch_in");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 300, 100, 10);
        r.tick(460);
        r.up(1, 600);
        r.up(0, 610);
        expect("two-finger long press holds until a finger lifts", "on:two_long_press", "off:two_long_press");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        r.down(1, 300, 100, 10);
        r.up(1, 60);
        if (r.deadline() != -1) { failures++; System.out.println("FAIL no long press once lifting"); }
        drag(r, 0, 200, 100, 80);
        r.up(0, 400);
        expect("leftover finger does not steer or tap after a slow lift");

        r = fresh(true);
        r.down(0, 100, 100, 0);
        drag(r, 0, 140, 100, 30);
        r.cancel();
        expect("cancel releases without firing", "dir:R", "dir:0");

        GestureConfig c = new GestureConfig();
        c.actions.put(Gesture.TAP, GestureAction.CROSS);
        c.deadzoneDp = 20;
        c.eightWay = false;
        c.feedback = true;
        GestureConfig back = GestureConfig.parse(c.serialize());
        boolean roundTrip = back.action(Gesture.TAP) == GestureAction.CROSS && back.deadzoneDp == 20
                && !back.eightWay && back.feedback
                && back.action(Gesture.TWO_FINGER_TAP) == GestureAction.CROSS;
        GestureConfig junk = GestureConfig.parse("deadzone_dp=999\ngesture.tap=bogus\nradius_dp=x\nnope");
        boolean lenient = junk.deadzoneDp == GestureConfig.DEADZONE_MAX
                && junk.action(Gesture.TAP) == GestureAction.CIRCLE
                && junk.radiusDp == GestureConfig.RADIUS_DEFAULT;
        System.out.println((roundTrip ? "ok   " : "FAIL ") + "config round trip");
        System.out.println((lenient ? "ok   " : "FAIL ") + "config parse is lenient and clamps");
        if (!roundTrip) failures++;
        if (!lenient) failures++;

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("all gesture tests passed");
    }
}
