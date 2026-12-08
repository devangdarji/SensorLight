# SensorLight

An ultra-lightweight, open-source Android utility that brings Motorola-style **double-chop / wave-to-flashlight** control to any Android phone (Android 8.0+), built without heavy UI or networking libraries.

## Features

- **Double-Chop / Wave Gesture:** Wave or chop the phone twice quickly to toggle the flashlight on and off — no need to unlock the screen.
- **Ultra-Low Resource & Battery Footprint:**
  - Zero Jetpack Compose, AppCompat, Material, or third-party HTTP/JSON libraries — only pure Android platform APIs and `androidx.core:core-ktx` (with R8 minification & resource shrinking enabled).
  - **Smart Wake mode (default):** Unregisters the accelerometer completely when the screen is off (`0%` active polling) and arms the hardware `TYPE_SIGNIFICANT_MOTION` trigger sensor. Picking up the phone briefly wakes the accelerometer for 6 seconds to catch your wave.
  - **Screen On mode:** Only listens while the screen is on or while the flashlight is lit.
  - **Always On mode:** Keeps the accelerometer active continuously if your device's significant-motion sensor is slow.
  - **80 ms Sensor FIFO Batching:** Reduces CPU wakeups while sampling at ~30 Hz.
- **Pocket Guard:** Uses the proximity sensor to prevent accidental flashlight turn-on inside pockets or bags (turning the light off always works).
- **Quick Settings Tile & Notification Controls:** Toggle the light directly from Android Quick Settings or the silent low-priority service notification.
- **Discreet Icon & Matte Dark UI:** Small, understated black/grey/off-white adaptive & monochrome icon.
- **In-App Self-Updater:** Checks your GitHub Releases (`releases/latest`), downloads the release APK with progress, and opens Android's package installer.
- **No Camera Permission Required:** Uses `CameraManager.setTorchMode` directly without requesting camera capture access.

## Permissions Explained

| Permission | Why it is used |
| --- | --- |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps the motion gesture listener alive reliably when enabled. |
| `POST_NOTIFICATIONS` | Displays the silent ongoing status notification on Android 13+. |
| `WAKE_LOCK` | Holds a short 6-second timed partial wake lock during Smart Wake pickup. |
| `VIBRATE` | Optional short haptic pulse when the flashlight toggles. |
| `RECEIVE_BOOT_COMPLETED` | Optional auto-resume of the listener after reboot. |
| `INTERNET` | Only used on demand when you tap **Check for updates**. |
| `REQUEST_INSTALL_PACKAGES` | Lets SensorLight hand a downloaded release APK to Android's package installer. |

## Building & Releasing via GitHub Actions (No Android Studio Needed)

This repository is set up to build, test, lint, and publish release APKs automatically on GitHub Actions.

### 1. Push this project to a GitHub repository

```bash
git init
git add .
git commit -m "Initial SensorLight release"
git branch -M main
git remote add origin https://github.com/<your-username>/sensorlight.git
git push -u origin main
```

Every push to `main` runs `.github/workflows/ci.yml` (unit tests, Android Lint, debug APK build).

### 2. Configure Persistent Release Signing (Required for Self-Updates)

Android only allows an app to update itself if the new APK is signed with the **exact same keystore** as the installed APK.

1. Generate a release keystore once (on any machine with Java `keytool`, or inside GitHub Codespaces / Cloud Shell):

   ```bash
   keytool -genkeypair -v -keystore keystore.jks -alias sensorlight \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Base64-encode `keystore.jks`:

   ```bash
   # Linux / macOS / GitHub Codespaces
   base64 -w 0 keystore.jks
   ```
   ```powershell
   # Windows PowerShell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("keystore.jks")) | Set-Clipboard
   ```

3. In your GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:
   - `SIGNING_KEYSTORE_BASE64`: The base64 string of `keystore.jks`
   - `SIGNING_STORE_PASSWORD`: Your keystore password
   - `SIGNING_KEY_ALIAS`: `sensorlight`
   - `SIGNING_KEY_PASSWORD`: Your key password

> **Note:** If these secrets are not configured yet, the release workflow still builds and publishes an APK signed with an ephemeral debug key so you can test it, though in-app self-updates between two ephemeral-signed builds will be rejected by Android until persistent signing secrets are configured.

### 3. Publish a Release by Tag

Create and push a version tag starting with `v`:

```bash
git tag v1.0.0
git push origin v1.0.0
```

GitHub Actions (`.github/workflows/release.yml`) will automatically:
1. Compute `versionName` (`1.0.0`) and `versionCode` (`10000`) from the tag.
2. Embed your `owner/repo` into `BuildConfig.GITHUB_REPOSITORY` so the in-app updater automatically points to your repository.
3. Run unit tests and build the minified release APK.
4. Publish `SensorLight-v1.0.0.apk` and `SHA256SUMS.txt` directly in your GitHub **Releases** section.

You can also trigger a release manually from the **Actions → Release → Run workflow** button on GitHub.

### 4. Updating the App

1. Tag and push a newer version (for example, `v1.0.1`).
2. Wait for the **Release** GitHub Action to publish the new release.
3. Open **SensorLight** on your phone and tap **Check for updates** → **Download & install**.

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
