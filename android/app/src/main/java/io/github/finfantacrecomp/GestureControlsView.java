package io.github.finfantacrecomp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Invisible full-screen gesture layer over the game surface: no controls are
 * drawn. A one-finger drag anywhere is the left analog stick; taps, long
 * presses, multi-finger swipes and pinches press the buttons chosen in
 * {@link GestureSettingsActivity}.
 *
 * FFT runs its pad in digital mode (game.toml: default_mode = "digital",
 * lock_mode = true), where the runtime folds a controller's left stick onto
 * the D-pad. The stick therefore reaches the game as the player-1 keyboard
 * directions (W/A/S/D, bound to both the D-pad and the left stick in
 * keybinds.ini), and buttons as the rest of that layout, through the runtime's
 * normal keyboard binding path. A physical controller or keyboard keeps
 * working alongside it.
 *
 * The same view, with a {@link Monitor}, is the test pad on the settings
 * screen; it then sends no keys.
 */
final class GestureControlsView extends View implements GestureRecognizer.Listener {
    /** Receives what the view recognizes; used by the settings screen's test pad. */
    interface Monitor {
        void onDirections(int mask);
        void onAction(Gesture gesture, GestureAction action);
    }

    /** How long a tapped button stays down: several frames even at 120 FPS. */
    private static final long PULSE_MS = 80;
    private static final long LABEL_MS = 700;

    private final GestureRecognizer recognizer;
    private final Monitor monitor;
    private final boolean sendKeys;
    private GestureConfig config;

    /** Keys held down and by how many sources, so overlapping presses release once. */
    private final Map<Integer, Integer> keyRefs = new HashMap<>();
    private final Runnable longPressCheck = this::checkLongPress;

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String lastLabel;
    private long lastLabelUntil;

    GestureControlsView(Context context, GestureConfig config, Monitor monitor) {
        super(context);
        this.config = config;
        this.monitor = monitor;
        this.sendKeys = monitor == null;
        float density = getResources().getDisplayMetrics().density;
        recognizer = new GestureRecognizer(this, config.params(density));
        setFocusable(false);
        setHapticFeedbackEnabled(true);

        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2f * density);
        ring.setColor(0x60FFFFFF);
        knob.setColor(0x50FFFFFF);
        label.setColor(0xD0FFFFFF);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(18f * density);
        label.setFakeBoldText(true);
        labelShadow.set(label);
        labelShadow.setColor(0xA0000000);
    }

    void setConfig(GestureConfig config) {
        releaseAll();
        this.config = config;
        recognizer.setParams(config.params(getResources().getDisplayMetrics().density));
        invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (!sendKeys || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        // Drags start anywhere, so keep gesture navigation's edge swipe (Back,
        // which leaves the game) off the screen edges. Android honours at most
        // 200 dp of exclusion per edge, so ask for the lower part of each edge,
        // where thumbs rest in landscape.
        float density = getResources().getDisplayMetrics().density;
        int w = right - left;
        int h = bottom - top;
        int edge = (int) (32 * density);
        int span = Math.min(h, (int) (200 * density));
        setSystemGestureExclusionRects(Arrays.asList(
                new Rect(0, h - span, edge, h),
                new Rect(w - edge, h - span, w, h)));
    }

    // ── Touch input ──────────────────────────────────────────────────────────

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        long t = event.getEventTime();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = event.getActionIndex();
                recognizer.down(event.getPointerId(i), event.getX(i), event.getY(i), t);
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    recognizer.move(event.getPointerId(i), event.getX(i), event.getY(i));
                }
                recognizer.moved(t);
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP: {
                int i = event.getActionIndex();
                recognizer.move(event.getPointerId(i), event.getX(i), event.getY(i));
                recognizer.moved(t);
                recognizer.up(event.getPointerId(i), t);
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                recognizer.cancel();
                break;
            default:
                break;
        }
        scheduleLongPress();
        if (showFeedback()) invalidate();
        return true;
    }

    private void scheduleLongPress() {
        removeCallbacks(longPressCheck);
        long due = recognizer.deadline();
        if (due >= 0) postDelayed(longPressCheck, Math.max(0, due - SystemClock.uptimeMillis()));
    }

    private void checkLongPress() {
        recognizer.tick(SystemClock.uptimeMillis());
        scheduleLongPress();
    }

    // ── Recognizer output ────────────────────────────────────────────────────

    @Override
    public void onDirections(int mask) {
        setKey(KeyEvent.KEYCODE_W, (mask & GestureRecognizer.UP) != 0);
        setKey(KeyEvent.KEYCODE_S, (mask & GestureRecognizer.DOWN) != 0);
        setKey(KeyEvent.KEYCODE_A, (mask & GestureRecognizer.LEFT) != 0);
        setKey(KeyEvent.KEYCODE_D, (mask & GestureRecognizer.RIGHT) != 0);
        if (mask != 0 && config.haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (monitor != null) monitor.onDirections(mask);
    }

    @Override
    public void onGesture(Gesture gesture) {
        GestureAction action = config.action(gesture);
        if (monitor != null) monitor.onAction(gesture, action);
        if (action == GestureAction.NONE) return;
        int key = keyFor(action);
        if (config.haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        lastLabel = action.label;
        lastLabelUntil = SystemClock.uptimeMillis() + LABEL_MS;
        if (showFeedback()) {
            invalidate();
            postInvalidateDelayed(LABEL_MS + 16);
        }
        pressKey(key);
        if (!gesture.hold) postDelayed(() -> releaseKey(key), PULSE_MS);
    }

    @Override
    public void onGestureEnd(Gesture gesture) {
        GestureAction action = config.action(gesture);
        if (action != GestureAction.NONE) releaseKey(keyFor(action));
    }

    /** Release every key, e.g. when the activity loses focus. */
    void releaseAll() {
        removeCallbacks(longPressCheck);
        recognizer.cancel();
        for (Integer key : keyRefs.keySet()) {
            if (sendKeys) SDLActivity.onNativeKeyUp(key);
        }
        keyRefs.clear();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseAll();
        super.onDetachedFromWindow();
    }

    /** The player-1 key in the shipped keybinds.ini for each action. */
    static int keyFor(GestureAction action) {
        switch (action) {
            case CROSS: return KeyEvent.KEYCODE_J;
            case CIRCLE: return KeyEvent.KEYCODE_K;
            case SQUARE: return KeyEvent.KEYCODE_U;
            case TRIANGLE: return KeyEvent.KEYCODE_I;
            case L1: return KeyEvent.KEYCODE_Q;
            case R1: return KeyEvent.KEYCODE_E;
            case L2: return KeyEvent.KEYCODE_1;
            case R2: return KeyEvent.KEYCODE_3;
            case START: return KeyEvent.KEYCODE_ENTER;
            case SELECT: return KeyEvent.KEYCODE_DEL;
            // The D-pad actions use the arrow keys so they never collide
            // with the stick's W/A/S/D in the reference counts.
            case UP: return KeyEvent.KEYCODE_DPAD_UP;
            case DOWN: return KeyEvent.KEYCODE_DPAD_DOWN;
            case LEFT: return KeyEvent.KEYCODE_DPAD_LEFT;
            case RIGHT: return KeyEvent.KEYCODE_DPAD_RIGHT;
            // [KeyMap] GameSpeed defaults to F5.
            case GAME_SPEED: return KeyEvent.KEYCODE_F5;
            default: return KeyEvent.KEYCODE_UNKNOWN;
        }
    }

    private void setKey(int key, boolean down) {
        // Only the stick uses W/A/S/D, so each is held at most once.
        boolean isDown = keyRefs.containsKey(key);
        if (down && !isDown) pressKey(key);
        else if (!down && isDown) releaseKey(key);
    }

    private void pressKey(int key) {
        if (key == KeyEvent.KEYCODE_UNKNOWN) return;
        Integer refs = keyRefs.get(key);
        keyRefs.put(key, refs == null ? 1 : refs + 1);
        if (refs == null && sendKeys) SDLActivity.onNativeKeyDown(key);
    }

    private void releaseKey(int key) {
        Integer refs = keyRefs.get(key);
        if (refs == null) return;
        if (refs > 1) {
            keyRefs.put(key, refs - 1);
            return;
        }
        keyRefs.remove(key);
        if (sendKeys) SDLActivity.onNativeKeyUp(key);
    }

    // ── Optional feedback ────────────────────────────────────────────────────

    private boolean showFeedback() {
        return config.feedback || monitor != null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!showFeedback()) return;
        float density = getResources().getDisplayMetrics().density;
        if (recognizer.stickActive()) {
            float r = Math.max(config.radiusDp, config.deadzoneDp + 8) * density;
            canvas.drawCircle(recognizer.anchorX(), recognizer.anchorY(), r, ring);
            canvas.drawCircle(recognizer.anchorX(), recognizer.anchorY(),
                    config.deadzoneDp * density, ring);
            canvas.drawCircle(recognizer.fingerX(), recognizer.fingerY(), 14f * density, knob);
        }
        if (lastLabel != null && SystemClock.uptimeMillis() < lastLabelUntil) {
            float cx = getWidth() / 2f;
            float cy = getHeight() * 0.2f + label.getTextSize();
            canvas.drawText(lastLabel, cx + density, cy + density, labelShadow);
            canvas.drawText(lastLabel, cx, cy, label);
        }
    }
}
