package io.github.finfantacrecomp;

import android.os.Bundle;
import android.view.ViewGroup;

import org.libsdl.app.SDLActivity;

/**
 * Hosts the PSXRecomp runtime (libmain.so). Runs in the ":game" process; the
 * process exits with the game so the next session starts with fresh native
 * state.
 */
public class GameActivity extends SDLActivity {
    /** One of the ControlPrefs.MODE_* ids. */
    static final String EXTRA_TOUCH_MODE = "touch_mode";
    /** Serialized {@link GestureConfig}, for the gesture mode. */
    static final String EXTRA_GESTURE_CONFIG = "gesture_config";

    private TouchControlsView touchControls;
    private GestureControlsView gestureControls;

    @Override
    protected String[] getLibraries() {
        // SDL3 is linked statically into libmain.so.
        return new String[] {"main"};
    }

    @Override
    protected String[] getArguments() {
        return new String[] {"--data-dir", AppPaths.dataDir(this).getAbsolutePath()};
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (mBrokenLibraries || mLayout == null) return;
        String mode = getIntent().getStringExtra(EXTRA_TOUCH_MODE);
        if (mode == null) mode = ControlPrefs.MODE_GESTURES;
        ViewGroup.LayoutParams fill = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        if (ControlPrefs.MODE_PAD.equals(mode)) {
            touchControls = new TouchControlsView(this);
            mLayout.addView(touchControls, fill);
        } else if (ControlPrefs.MODE_GESTURES.equals(mode)) {
            // Settings come from the launcher process in the intent; this
            // process never reads the launcher's SharedPreferences.
            GestureConfig config = GestureConfig.parse(
                    getIntent().getStringExtra(EXTRA_GESTURE_CONFIG));
            gestureControls = new GestureControlsView(this, config, null);
            mLayout.addView(gestureControls, fill);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) return;
        if (touchControls != null) touchControls.releaseAll();
        if (gestureControls != null) gestureControls.releaseAll();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            // Native globals cannot be re-initialized in this process.
            System.exit(0);
        }
    }
}
