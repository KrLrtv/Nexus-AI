# HoldTap Shizuku 0.4.0

Android floating autoclicker with adjustable position, size, opacity, and interval.
This is a **separate** experimental version from HoldTap 0.2.1 / Probe.

Modes per hold:
- **Continuous** — repeats until finger lifts, screen locks, service stops, or the duration cap.
- **2 taps** — sends at most two successfully completed clicks, then waits for a full lift.
- **3 taps** — sends at most three successfully completed clicks, then waits for a full lift.

**Starting conditions**: Shizuku (running via wireless debugging on Android 11+, no PC), its authorization for HoldTap Shizuku, Android Accessibility service for HoldTap Shizuku, and compatible access to the touchscreen input device under the `shell` user. On firmware where reading `/dev/input/event*` is blocked, the physical hold cannot be monitored and **the app stops safely**.

1. Install Shizuku from https://shizuku.rikka.app/download/ and start it via wireless debugging.
2. Open HoldTap Shizuku, authorize it in Shizuku and enable Accessibility.
3. Choose `Continuous`, `2`, or `3` mode.
4. Open the in-app counter. Show overlay, move it over the counter, press `Готово`.
5. Hold the circle exactly where to click and lift to stop. If 2 or 3 taps succeeded, lift before starting a new batch.

**Important**: Android's `dispatchGesture` cancels existing application touch streams. Shizuku monitors kernel physical touch events in an independent process, so it may still detect the release, but stock firmware can restrict the `shell` user's device access. Actual tap rate can be slower than 10ms due to gesture scheduling. Do not rely on exact counts for purchases or other sensitive actions. A callback reports completion by Android, not that a target app acted on it.

No internet permission, screen capture, or window-content read permission. Full source and tests here.

Build: JDK 17 / Android SDK 35 / Gradle 8.9. `sh tools/test_core.sh`, `gradle :app:assembleDebug`.
