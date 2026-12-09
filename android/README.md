# Android port

An Android app for **Final Fantasy Tactics Recompiled**: the same PSXRecomp
runtime as the desktop builds, compiled with the Android NDK, with an Android
launcher in place of the desktop one.

Android cannot generate or compile the game on the device, so you build the
APK on a computer from your own disc and install it on your own phone or
tablet. **The APK contains code generated from your disc. Never upload or
share it.** No prebuilt APK is published.

## Requirements

- A Windows, Linux or macOS computer that can already run the desktop
  developer flow (Git, Python 3.11+, CMake, Ninja and a C/C++ compiler; see
  the main README).
- Your Final Fantasy Tactics (USA, `SCUS-94221`) CUE/BIN dump, matching the
  digests in `game.toml`.
- The Android SDK with NDK `27.2.12479018` (Android Studio's SDK Manager, or
  the command-line tools), JDK 17 or newer, and Gradle 8.9 or newer on `PATH`
  (or open `android/` in Android Studio once and use its Gradle).
- A 64-bit ARM device (`arm64-v8a`) running Android 8.0 (API 26) or newer.
  `x86_64` can be added for the emulator.

## Build

From the repository root:

```sh
python tools/android.py prepare
python tools/android.py generate --disc "/path/to/Final Fantasy Tactics (USA).cue"
python tools/android.py build
python tools/android.py install      # adb install -r on the connected device
```

- `prepare` verifies the pinned framework, applies `patches/psxrecomp-fft.patch`
  and `patches/psxrecomp-android.patch`, and downloads SDL3's Android Java
  sources at the version and SHA-256 pinned in
  `psxrecomp/third_party/deps.manifest` (into the ignored
  `android/third_party/`).
- `generate` is the desktop generation step: it builds the emitters and writes
  game and OpenBIOS C to `generated/` and `psxrecomp/generated/`.
- `build` runs `gradle assembleRelease` with `ANDROID_HOME` (or
  `android/local.properties`). Add `--abi x86_64` for the emulator. The APK is
  `android/app/build/outputs/apk/release/app-release.apk`, signed with your
  local Android debug key.

The native build uses the release-optimized variant; a debug-variant native
build is far too slow to play, so the Gradle `debug` variant is also built
with `RelWithDebInfo`.

## Using the app

1. Open the app. It installs the runtime files (game configuration, OpenBIOS,
   the mod catalog) into its storage folder.
2. Tap **Import disc** and select both the `.cue` and the `.bin`. The BIN is
   copied (about 520 MiB) and its MD5 checked against the USA dump; a
   non-matching dump is refused.
3. Optionally enable **16:9 3D View** (the same experimental mod as the
   desktop launcher's Mods page) and choose the touch controls: **Gestures**
   (the default; nothing is drawn over the game), **On-screen pad**, or
   **None**. **Gesture settings…** changes what each gesture does.
4. Tap **Play**. Back leaves the game.

Files live in the app's folder, normally
`Android/data/io.github.finfantacrecomp/files/`: memory cards in `saves/`, the
imported disc in `disc/`, mod selections in `mods/state.toml`. Uninstalling the
app deletes this folder, saves included; copy `saves/` off the device first.

### Controls

A connected controller is picked up through SDL3, as on desktop. The touch
controls and a physical keyboard all use the default desktop keyboard layout
from `keybinds.ini` (WASD, J/K/U/I, Q/E, 1/3, Enter, Backspace, F5 for game
speed); the touch controls assume those keys, so do not rebind them in the
app's `keybinds.ini`. FFT confirms with **Circle**.

#### Gesture controls

With **Gestures** selected, no buttons are drawn over the game. The whole
screen takes gestures:

| Gesture | Default |
| --- | --- |
| Drag one finger anywhere | Left analog stick |
| Tap | Circle (confirm) |
| Long press (held while the finger stays down) | Square |
| Two-finger tap | Cross (cancel) |
| Two-finger long press (held) | Select |
| Three-finger tap | Triangle |
| Three-finger long press (held) | Start |
| Two-finger swipe left / right | L1 / R1 |
| Two-finger swipe up / down | L2 / R2 |
| Three-finger swipe right | Cycle game speed (60/90/120 FPS) |
| Pinch in, pinch out, other three-finger swipes | Nothing |

The stick floats: where the finger lands is its centre, and dragging away
from that point tilts it. Drag past full travel and the centre follows the
finger, so reversing direction responds at once. A long press keeps working
with the stick, so you can hold its button and steer. Putting down a second
finger centres the stick and starts a multi-finger gesture; nothing steers
again until every finger has lifted.

FFT runs its pad in digital mode (`default_mode = "digital"`, `lock_mode =
true` in `game.toml`), where the runtime folds a controller's left stick onto
the D-pad. The gesture stick reaches the game the same way, as the player-1
direction keys, so it behaves like a controller's left stick in this game.

**Gesture settings…** on the launcher sets the button for every gesture
(any PlayStation button, a D-pad direction, the game-speed toggle or nothing),
an 8-way or 4-way stick, the stick's deadzone and travel, the long-press and
tap times, the multi-finger swipe distance, vibration, and an optional in-game
overlay that shows the stick ring and the name of each button pressed. A test
pad at the top of the screen shows what each gesture does. Changes save
immediately and apply the next time you tap **Play**.

With Android's gesture navigation, a swipe in from the side of the screen
is Back, and Back leaves the game. The gesture layer asks Android to ignore
that swipe on the lower 200 dp of each side edge, the most Android allows;
start drags a little away from the edges elsewhere.

The recognizer is plain Java and has a desktop test:
`android/tests/GestureRecognizerTest.java` (the command is in the file).

## How the port works

- `CMakeLists.txt` switches the desktop-only surfaces off for `ANDROID` (Dear
  ImGui launcher, setup wizard, netplay, rewind, Vulkan), links only the
  OpenBIOS backend, requires generated game C, and stages the runtime data
  that the Gradle build packages under `assets/runtime/`.
- `patches/psxrecomp-android.patch` (applied after the FFT patch) makes the
  framework build `libmain.so` for SDL's `SDLActivity`, adds a stack-switching
  fiber backend for arm64 and x86-64 (bionic has no `makecontext`/
  `swapcontext`), runs the runtime on a 64 MiB-stack thread with stdout and
  stderr forwarded to logcat (`adb logcat -s psxrecomp`), anchors all runtime
  files on the app data folder, and selects the software renderer, because the
  OpenGL backend targets desktop GL 3.3. Frames are presented through
  SDL_Renderer on OpenGL ES.
- The game runs in its own `:game` process that exits with the game, so each
  session starts from fresh native state.
- Code that the game loads at run time (overlays) runs through the runtime's
  interpreter, as on Linux and macOS desktop builds.

## Status

The Android port compiles, links and packages for `arm64-v8a` and `x86_64`,
and the fiber backend passes its switch test on both architectures (natively
and under qemu). The gesture controls are covered by a desktop JVM test of
their recognizer, but have not been tried on a touchscreen either. It has
**not yet been run on an Android device or emulator
with a generated game**: boot, rendering, audio, input, performance and
save/load on real hardware are unverified. Please report results with your
device model, Android version and `adb logcat -s psxrecomp SDL` output.

For CI, `python tools/android.py build --compile-check` builds the app without
generated code. That APK cannot play.
