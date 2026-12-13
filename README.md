# NetWatch Android

NetWatch is a lightweight Persian-first Android data-usage dashboard built with Kotlin.

## Features
- Device traffic totals for today, this week, and this month.
- Today's Wi-Fi and mobile-data breakdown where Android exposes the counters.
- Live device download and upload speed estimate.
- Top apps by today's network usage using Android NetworkStatsManager.
- Configurable daily data cap with a local notification when the cap is reached.
- Persian RTL-friendly interface and dark dashboard.
- Automatic debug APK build with GitHub Actions.

## Build and install
1. Open the **Actions** tab and select the latest **Android APK** run.
2. Download the `NetWatch-debug-apk` artifact.
3. Extract the ZIP and install `app-debug.apk` on your Android device.

You can also push a version tag such as `v1.1.0` to publish the APK as a GitHub Release.

## First launch
- Tap **فعال‌سازی دسترسی آمار مصرف**.
- In Android's Usage Access settings, allow NetWatch.
- Return to NetWatch and refresh the dashboard.
- To receive daily-cap notifications on Android 13+, allow notifications when Android asks.

## Important Android limitations
Network statistics are supplied by Android and may be delayed or incomplete depending on device vendor, Android version, network type, VPN use, and system accounting. Per-app totals depend on the device exposing UID-level network statistics. Some system traffic may be grouped under shared UIDs or omitted. NetWatch does not inspect packet contents and does not send usage data to a server.

The current build is a debug APK for direct testing; it is not a Play Store-signed release.
