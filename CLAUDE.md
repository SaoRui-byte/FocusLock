# FocusLock - Claude Context

FocusLock 是一个基于 Device Owner 的 Android 应用锁定工具。核心逻辑在 `domain/LockManager.kt`，文档见 `README.md`。

## Device Owner Setup

```bash
# Set device owner (required for app locking to work)
adb shell dpm set-device-owner com.tyler.selfcontrol/.receiver.SelfControlDeviceAdminReceiver

# Check status
adb shell dumpsys device_policy
```

## Build & Test

```bash
./gradlew assembleDebug        # build
./gradlew testDebugUnitTest    # unit tests (LockManager, LockTime, TimeAnchorPolicy)
./gradlew lintDebug            # lint
./gradlew detekt               # static analysis (config/detekt/detekt.yml)
```

Uses signing config from `keystore.properties` (even for debug builds to maintain device owner status). When `keystore.properties` is absent (e.g. CI), builds fall back to default debug signing.

## Deploying

- use `adb -e install -r -t app/build/outputs/apk/debug/app-debug.apk` to install the app to the emulator
- debug builds set `android:testOnly="true"`, allowing `adb shell dpm remove-active-admin com.tyler.selfcontrol/.receiver.SelfControlDeviceAdminReceiver` to clear Device Owner without a factory reset
