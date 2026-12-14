# HoldTap 0.1.0

Android 8+ prototype. Semi-transparent movable button with configurable size, opacity, click rate and hold limit. Requires an enabled HoldTap accessibility service and an authorized running Shizuku service. Physical touchscreen reading depends on device firmware permissions. No internet permission, screen capture or window content access.

## Install on phone
Open the Build HoldTap APK Actions run, download the HoldTap-debug-APK artifact, unzip it and install HoldTap-debug.apk. Start Shizuku (wireless debugging on Android 11+), enable HoldTap accessibility service and grant Shizuku access from the app. Test in the built-in counter screen before using in other apps. Drag the circle, press «Готово», hold with one finger. Release to stop. Use × to hide.

## Build
JDK 17, Android SDK 35, Gradle 8.9.
Run: sh tools/test_core.sh
Run: gradle --no-daemon :app:assembleDebug

The hardware hold mechanism requires device testing; a successful build does not verify physical behavior.
