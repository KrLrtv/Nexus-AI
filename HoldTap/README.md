# HoldTap 0.2.1
Enable HoldTap in Android Accessibility settings. Show the overlay, move the circle over a target, tap «Готово». Hold a point on the circle. Its initial screen coordinates select an accessible clickable node; repeat ACTION_CLICK on that same node until release, cancellation, second finger on the overlay, moving outside, lock, window change or time limit. No Shizuku, root, ADB, volume keys, random coordinates or dispatchGesture. Custom surfaces without accessible clickable controls are unsupported. Actual device behavior needs testing.

Repeat interval: 10–1000 ms, default 10 ms (up to 100 actions/s). Actual throughput depends on accessibility action latency. New interval preference starts at 10 ms even when upgrading from earlier versions.
