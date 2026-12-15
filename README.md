# MyEQ — Equalizer & Volume Booster

**MyEQ** is a modern Android audio equalizer, bass booster, virtualizer, and volume booster built for real-time sound shaping while music or media plays—featuring portable `.eq` preset import/export, instant Bluetooth & headphone auto-matching, customizable studio themes, system-wide quick-access controls, and built-in GitHub release updates.

> **A product of Plug-and-Play**  
> Built by **[Brainiac-Goat-Dev](https://brainiac-goat-dev.vercel.app)**

---

## Features

- **5-Band Graphic Equalizer**: Real-time frequency sculpting (`60 Hz`, `230 Hz`, `910 Hz`, `3.6 kHz`, `14 kHz`) with an interactive Canvas spline response curve and switchable **Curve + Faders** or **Segmented Bars** layouts.
- **Bass Boost & Virtualizer**: Tactile rotary arc dials (`0%–100%`) to deepen sub-bass punch and widen stereo soundstage.
- **Volume Booster**: `LoudnessEnhancer` gain amplification beyond standard system volume steps with a configurable safety ceiling and high-gain warning indicator above `+60%`.
- **Instant Headphone & Bluetooth Auto-Matching**: Detects wired headsets, USB-C DACs, Bluetooth TWS earbuds, over-ear headphones, and Bluetooth speakers via Android's `AudioDeviceCallback` and automatically loads either your pinned custom rule or the closest built-in acoustic profile.
- **`.eq` Preset Import & Export**: Save custom curves, export them as portable `.eq` JSON files, and import `.eq` presets from anywhere via Android's Storage Access Framework.
- **Customizable Design Studio**:
  - **Theme Modes**: Dark, Light, and System.
  - **Accent Palettes**: Electric Cyan, Amber Studio, Emerald Pulse, Crimson Synth, Violet Wave, and Material You Dynamic Color (Android 12+).
  - **Dark Surfaces**: Deep Slate or OLED Pitch Black.
- **Quick Access Everywhere**:
  - **Quick Settings Tile**: Toggle MyEQ directly from the Android notification shade; shows active preset and boost percentage.
  - **Home Screen Widget**: View connected device, active preset, and boost level, and toggle power, cycle presets, or toggle boost in one tap.
  - **Persistent Notification Controls**: Compact media-style notification with Bypass/Turn On, Next Preset, and +Boost actions.
- **Backup & Restore**: Export all custom presets, headphone device rules, and theme preferences into a portable `myeq-backup.json` bundle and restore them anytime.
- **In-App GitHub Releases Updater**: Checks `brainiac-goat-dev49/MyEQ` GitHub Releases (`latest` tag), matches version metadata against the installed build, displays release notes, and downloads/installs `MyEQ.apk` directly inside the app.

---

## User Guide

1. **Install**: Download **`MyEQ.apk`** from the [Latest GitHub Release](https://github.com/brainiac-goat-dev49/MyEQ/releases/tag/latest) and install it on Android 7.0+ (`minSdk 24`).
2. **First Launch**:
   - Grant **Notifications** permission (Android 13+) when prompted so persistent audio controls and release alerts can appear.
   - Optionally grant **Nearby Devices / Bluetooth Connect** (Android 12+) in **Presets & Devices** to display full Bluetooth headphone model names.
3. **Shape Your Sound**:
   - Play audio in any media app and adjust the 5 EQ bands, Volume Booster, Bass Boost, and Virtualizer on the **Equalizer** tab.
   - Tap **Save** to store a custom preset or **.eq** to export it.
   - Open **Presets & Devices** to import `.eq` files or pin a preset to any specific headphone or speaker.
   - Add the **MyEQ** Quick Settings tile in your notification shade or pin the **MyEQ** home widget from **Settings -> Quick Access Shortcuts**.
4. **Background Reliability on OEM Devices**:
   - If your phone aggressively stops background audio effects, open **Settings -> Battery Optimization** and set MyEQ to **Unrestricted**.

### `.eq` Preset File Format

MyEQ imports and exports clean JSON preset files with the `.eq` extension:

```json
{
  "format": "myeq-preset",
  "version": 1,
  "name": "Sony XM5 Studio",
  "bandsMb": [400, 150, -50, 300, 500],
  "bassBoost": 350,
  "virtualizer": 250,
  "volumeBoostMb": 450,
  "recommendedCategory": "BLUETOOTH_OVER_EAR"
}
```

---

## Permissions Explained

MyEQ requests only the permissions strictly needed for audio processing, device matching, quick controls, and in-app updates:

| Permission | Type | Why MyEQ Uses It |
| --- | --- | --- |
| `INTERNET` | Normal (Install-time) | Queries GitHub Releases (`api.github.com`) for updates and downloads `MyEQ.apk`. |
| `MODIFY_AUDIO_SETTINGS` | Normal (Install-time) | Attaches `Equalizer`, `BassBoost`, `Virtualizer`, and `LoudnessEnhancer` to Android's audio pipeline. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Normal (Install-time) | Keeps `AudioEngineService` running seamlessly while listening in other apps. |
| `RECEIVE_BOOT_COMPLETED` | Normal (Install-time) | Restores your active equalizer profile after reboot when **Autostart Audio Engine** is enabled. |
| `POST_NOTIFICATIONS` | Runtime (Android 13+) | Displays persistent playback controls (Power, Next Preset, Boost) and release update notifications. |
| `BLUETOOTH_CONNECT` | Runtime, Optional (Android 12+) | Reads full Bluetooth device names for model-specific preset matching. |
| `REQUEST_INSTALL_PACKAGES` | Special App Access | Allows the in-app updater to launch the Android installer for downloaded `MyEQ.apk` updates via `FileProvider`. |

MyEQ does **not** request storage media permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`), Accessibility access, or Display Over Other Apps. Preset `.eq` files and `.json` backups are handled via Android's Storage Access Framework document picker.

---

## What It's Built With

- **Language**: Kotlin
- **UI & Design**: Jetpack Compose, Material Design 3, adaptive `NavigationBar` / `NavigationRail`, custom Compose `Canvas` spline & rotary arc dials
- **Typography**: Space Grotesk, Plus Jakarta Sans, JetBrains Mono (bundled `.ttf` fonts)
- **Audio DSP**: Android `DynamicsProcessing` (API 28+, 5-band Pre-EQ + Bass shelf + Input Gain + Limiter), `Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`, `AudioPlaybackCallback`, & `AudioDeviceCallback`
- **Architecture & Concurrency**: MVVM, Kotlin Coroutines & `StateFlow`
- **Local Data**: Room (`PresetEntity`, `DeviceRuleEntity`), Jetpack DataStore Preferences, Storage Access Framework
- **Networking & JSON**: Retrofit 2, OkHttp, Moshi (KSP codegen)
- **Quick Access & System Services**: Foreground `Service` (`mediaPlayback`), Quick Settings `TileService`, `AppWidgetProvider`, `BootReceiver`, `FileProvider`
- **Build Toolchain**: Gradle (`9.3.1`, Kotlin DSL), Android Gradle Plugin (`9.1.1`), `minSdk 24`, `targetSdk 36`, `compileSdk 36`

---

## Building with Gradle & GitHub Actions

### Local Gradle Build

Prerequisites: **JDK 17+** (Temurin recommended) and **Android SDK Platform 36**.

```bash
# Make gradlew executable (Linux/macOS)
chmod +x gradlew

# Restore the debug keystore if not already present
base64 -d debug.keystore.base64 > debug.keystore

# Copy environment template if .env is missing
cp -n .env.example .env

# Build the debug APK
VERSION_CODE=1 VERSION_NAME=1.0.1 ./gradlew assembleDebug --stacktrace
```

Output APK location: `app/build/outputs/apk/debug/app-debug.apk`.

To run unit tests locally:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.MyEqLogicTest"
```

### Automated GitHub Actions Workflow (`.github/workflows/build-apk.yml`)

Every push to `main` or `master` (or manual `workflow_dispatch`) runs `.github/workflows/build-apk.yml`:
1. Sets up **JDK 17 (Temurin)** and Gradle caching via `gradle/actions/setup-gradle@v3`.
2. Restores `debug.keystore` from `debug.keystore.base64` and copies it to `~/.android/debug.keystore`.
3. Builds `./gradlew assembleDebug --stacktrace` with matching version environment variables:
   - `VERSION_CODE=${{ github.run_number }}`
   - `VERSION_NAME=1.0.${{ github.run_number }}`
4. Packages the output strictly as **`MyEQ.apk`** inside `release-assets/MyEQ.apk`.
5. Generates release notes from recent commits with `<!-- MYEQ_META:version=1.0.<run_number>;versionCode=<run_number> -->` and publishes `MyEQ.apk` directly to the rolling **`latest`** GitHub Release (`MyEQ v1.0.<run_number> (Build #<run_number>)`), plus uploads `MyEQ.apk` as a workflow artifact fallback.

---

## Who Built It

- **Developer**: [Brainiac-Goat-Dev](https://brainiac-goat-dev.vercel.app)
- **Brand**: Plug-and-Play (`com.myeq.pap`)
- **Source & Releases**: [github.com/brainiac-goat-dev49/MyEQ](https://github.com/brainiac-goat-dev49/MyEQ)
