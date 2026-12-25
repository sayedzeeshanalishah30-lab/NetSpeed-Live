# NetSpeed Live

Native Android app written in **Kotlin** that displays real-time internet speed in the top status bar next to the Wi-Fi icon — just like Xiaomi / MIUI / HyperOS phones.

## Features

- **Real-Time Status Bar Icon**: A Foreground Service samples `TrafficStats` every second and renders a dynamic two-line bitmap notification icon (e.g., `1.2 / MB/s` or `450 / KB/s`) that automatically adapts to light and dark status bars.
- **Expanded Notification Shade Details**: Shows live **Download** speed, **Upload** speed, total speed, active network type (`Wi-Fi` / `Mobile Data`), and **Today's Wi-Fi & Mobile data usage**. Includes a quick **Stop** action button.
- **Main Dashboard**: Material 3 screen with:
  - Live speed readout + mini Xiaomi-style status bar preview
  - **Start / Stop** toggle switch (handles Android 13+ `POST_NOTIFICATIONS` permission)
  - **Auto-Start on Boot** switch (`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`)
  - Today's Wi-Fi & Mobile usage cards with a **Reset Today** action
  - Quick shortcut to battery settings for OEMs with aggressive background killing
- **Battery-Aware**: Pauses UI/notification redraws while the screen is off and seamlessly folds transferred bytes into today's totals when the screen turns back on.
- **CI APK Builds**: GitHub Actions (`.github/workflows/build.yml`) compiles and uploads the debug APK artifact automatically on every push.

## Tech Stack

- Kotlin + ViewBinding + Material 3
- `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`
- `FOREGROUND_SERVICE_SPECIAL_USE` (Android 14 / 15 compliant)
- `TrafficStats` API + `ConnectivityManager`
- Gradle 8.8 / AGP 8.5.2 / JDK 17

## Building Locally

```bash
./gradlew assembleDebug
```

The compiled APK is output to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Downloading from GitHub Actions

1. Open the **Actions** tab on GitHub.
2. Select the latest **Build Debug APK** workflow run.
3. Download the **NetSpeed-Live-debug-apk** artifact and install the APK on your Android device.

## Note for Xiaomi / MIUI / HyperOS Users

For reliable continuous updates in the status bar, open the app's **Battery Settings** and select **No restrictions** (and enable **Autostart** in system Security settings if applicable).
