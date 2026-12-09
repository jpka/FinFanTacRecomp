package io.github.finfantacrecomp;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/**
 * Configures the gesture controls: the button each gesture presses, the
 * stick's feel and the gesture timings. A test pad at the top runs the same
 * recognizer as the game, so changes can be tried at once. Every change is
 * saved immediately.
 */
public class GestureSettingsActivity extends Activity {
    private interface IntSetter { void set(int value); }

    private GestureConfig config;
    private GestureControlsView testPad;
    private TextView testStatus;
    private String lastAction = "";
    private String lastDirections = "centred";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = ControlPrefs.gestures(this);
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);

        TextView title = text("Gesture controls", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        root.addView(text("No buttons are drawn in game. Drag one finger anywhere to use the "
                + "left analog stick; the other gestures press the buttons chosen below. "
                + "Try them in the box.", 13));

        // Test pad: the game's recognizer, reporting instead of pressing keys.
        FrameLayout box = new FrameLayout(this);
        GradientDrawable border = new GradientDrawable();
        border.setColor(0xFF1A1A1A);
        border.setStroke(dp(1), 0xFFC9A227);
        border.setCornerRadius(dp(8));
        box.setBackground(border);
        testStatus = text("", 14);
        testStatus.setGravity(Gravity.CENTER);
        box.addView(testStatus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        testPad = new GestureControlsView(this, config, new GestureControlsView.Monitor() {
            @Override
            public void onDirections(int mask) {
                lastDirections = describe(mask);
                showTestStatus();
            }

            @Override
            public void onAction(Gesture gesture, GestureAction action) {
                lastAction = gesture.label + " → " + action.label;
                showTestStatus();
            }
        });
        box.addView(testPad, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
        boxParams.setMargins(0, dp(10), 0, dp(10));
        root.addView(box, boxParams);
        showTestStatus();

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, 0, 0, pad);

        column.addView(section("Stick (one-finger drag)"));
        column.addView(toggle("8-way stick (diagonals); off = 4-way", config.eightWay,
                v -> config.eightWay = v));
        column.addView(slider("Deadzone", "dp", GestureConfig.DEADZONE_MIN, GestureConfig.DEADZONE_MAX,
                config.deadzoneDp, v -> config.deadzoneDp = v));
        column.addView(slider("Full travel (the centre follows past this)", "dp",
                GestureConfig.RADIUS_MIN, GestureConfig.RADIUS_MAX, config.radiusDp,
                v -> config.radiusDp = v));

        column.addView(section("Timing and distance"));
        column.addView(slider("Long press after", "ms", GestureConfig.LONG_PRESS_MIN,
                GestureConfig.LONG_PRESS_MAX, config.longPressMs, v -> config.longPressMs = v));
        column.addView(slider("Tap must end within", "ms", GestureConfig.TAP_MIN, GestureConfig.TAP_MAX,
                config.tapMs, v -> config.tapMs = v));
        column.addView(slider("Multi-finger swipe and pinch distance", "dp", GestureConfig.SWIPE_MIN,
                GestureConfig.SWIPE_MAX, config.swipeDp, v -> config.swipeDp = v));

        column.addView(section("Feedback"));
        column.addView(toggle("Vibrate on presses and direction changes", config.haptics,
                v -> config.haptics = v));
        column.addView(toggle("Show the stick ring and button names in game", config.feedback,
                v -> config.feedback = v));

        column.addView(section("Buttons"));
        String[] labels = new String[GestureAction.values().length];
        for (int i = 0; i < labels.length; i++) labels[i] = GestureAction.values()[i].label;
        for (Gesture gesture : Gesture.values()) column.addView(binding(gesture, labels));

        Button reset = new Button(this);
        reset.setText("Reset to defaults");
        reset.setOnClickListener(v -> {
            config = new GestureConfig();
            save();
            setContentView(buildUi());
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetParams.setMargins(0, dp(16), 0, 0);
        column.addView(reset, resetParams);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void save() {
        ControlPrefs.setGestures(this, config);
        if (testPad != null) testPad.setConfig(config);
    }

    private void showTestStatus() {
        testStatus.setText("Stick: " + lastDirections
                + (lastAction.isEmpty() ? "\nTap, drag or swipe here" : "\n" + lastAction));
    }

    private static String describe(int mask) {
        if (mask == 0) return "centred";
        StringBuilder s = new StringBuilder();
        if ((mask & GestureRecognizer.UP) != 0) s.append("up ");
        if ((mask & GestureRecognizer.DOWN) != 0) s.append("down ");
        if ((mask & GestureRecognizer.LEFT) != 0) s.append("left ");
        if ((mask & GestureRecognizer.RIGHT) != 0) s.append("right ");
        return s.toString().trim();
    }

    private View binding(Gesture gesture, String[] labels) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(2), 0, dp(2));
        TextView name = text(gesture.label, 14);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(config.action(gesture).ordinal(), false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                GestureAction chosen = GestureAction.values()[position];
                if (config.action(gesture) == chosen) return;
                config.actions.put(gesture, chosen);
                save();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        row.addView(spinner, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        return row;
    }

    private View slider(String name, String unit, int min, int max, int value, IntSetter setter) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(6), 0, dp(2));
        TextView label = text(String.format(Locale.ROOT, "%s: %d %s", name, value, unit), 14);
        box.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                label.setText(String.format(Locale.ROOT, "%s: %d %s", name, progress, unit));
                if (!fromUser) return;
                setter.set(progress);
                save();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(bar);
        return box;
    }

    private interface BoolSetter { void set(boolean value); }

    private View toggle(String name, boolean value, BoolSetter setter) {
        Switch view = new Switch(this);
        view.setText(name);
        view.setChecked(value);
        view.setPadding(0, dp(6), 0, dp(6));
        view.setOnCheckedChangeListener((b, checked) -> {
            setter.set(checked);
            save();
        });
        return view;
    }

    private TextView section(String name) {
        TextView view = text(name, 16);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(14), 0, dp(2));
        return view;
    }

    private TextView text(String value, int sp) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return view;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
