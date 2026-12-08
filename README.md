# SensorLight

An ultra-lightweight, open-source Android app for Motorola-style **double-chop / wave-to-flashlight** control (Android 8.0+).

## Features

- **Double-Chop / Wave Gesture:** Wave or chop the phone twice to toggle the flashlight on and off.
- **Low Resource & Battery Footprint:**
  - Pure Android platform APIs + `androidx.core:core-ktx` with R8 minification and resource shrinking (no Compose, AppCompat, Material, or heavy networking libraries).
  - **Smart Wake (default):** Unregisters the accelerometer when the screen is off and uses hardware `TYPE_SIGNIFICANT_MOTION` to briefly wake for 6 seconds on pickup.
  - **Screen On / Always On modes:** Choose between screen-on-only detection or continuous listening.
  - **80 ms Sensor FIFO Batching:** Samples at ~30 Hz while minimizing CPU wakeups.
- **Pocket Guard:** Uses the proximity sensor to avoid turning on inside a pocket or bag.
- **Quick Settings Tile & Silent Notification:** Toggle the flashlight directly from Android Quick Settings or the notification bar.
- **In-App Updates:** Checks GitHub Releases (`releases/latest`), downloads the new APK, and launches the Android package installer.
- **Minimal Dark UI & Discreet Icon:** Small black/grey/off-white adaptive & monochrome icon.

## Installation & Updates

1. Download the latest `SensorLight-v*.apk` from [Releases](https://github.com/devangdarji/SensorLight/releases).
2. Install the APK on your Android device (Android 8.0+).
3. To update later, open **SensorLight** and tap **Check for updates** → **Download & install**.

## Permissions

| Permission | Purpose |
| --- | --- |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps the motion gesture listener active when enabled. |
| `POST_NOTIFICATIONS` | Shows the silent ongoing status notification on Android 13+. |
| `WAKE_LOCK` | Holds a short 6-second timed partial wake lock during Smart Wake pickup. |
| `VIBRATE` | Optional haptic pulse on flashlight toggle. |
| `RECEIVE_BOOT_COMPLETED` | Optional auto-start after device reboot. |
| `INTERNET` | Used only when manually checking for updates on GitHub Releases. |
| `REQUEST_INSTALL_PACKAGES` | Opens the Android package installer for downloaded updates. |

## CI & Releases

- **CI (`.github/workflows/ci.yml`):** Runs unit tests, Android Lint, and builds a debug APK on pushes/PRs to `main`.
- **Releases (`.github/workflows/release.yml`):** Triggered automatically on `v*` tags (e.g., `v1.0.0`) or via `workflow_dispatch`. Builds the release APK and publishes it with `SHA256SUMS.txt` under **Releases**.
- **Signing Secrets (for in-app updates):** Set `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` in repository **Actions secrets** so every release shares the same signing key.

## Project Structure

```text
.github/
  workflows/
    ci.yml                  # Build, unit tests, lint, debug APK artifact
    release.yml             # Tag-triggered signed release APK + GitHub Release
app/
  src/main/
    java/org/sensorlight/app/
      MainActivity.kt       # Minimal settings & self-update UI
      data/Prefs.kt         # SharedPreferences wrapper
      sensor/ChopDetector.kt# High-pass filter + double-chop state machine
      service/
        ChopLightService.kt # Foreground listener with Smart Wake & Pocket Guard
        TorchTileService.kt # Android Quick Settings tile
      receiver/BootReceiver.kt
      torch/TorchController.kt
      update/
        AppUpdater.kt       # GitHub Releases API check, download & installer launch
        VersionComparator.kt
    res/                    # Matte dark UI, vectors, adaptive & monochrome icon
  src/test/                 # Pure JVM unit tests
```

## License

MIT — see [LICENSE](LICENSE).
