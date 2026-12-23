# FocusLock

[![Android CI](https://github.com/SaoRui-byte/FocusLock/actions/workflows/android.yml/badge.svg)](https://github.com/SaoRui-byte/FocusLock/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

一个基于 **Device Owner** 的 Android 应用锁定工具：选几个分心的应用，设定一个解锁时间，它们会从系统层面被挂起，直到期限结束才自动恢复。

与依赖无障碍服务或轮询前台应用的拦截方案不同，FocusLock 通过 Android 的设备管理 API 直接挂起应用，卸载重装、修改系统时间、进入安全模式都不能绕过。

## 功能

- **锁定应用** — 在应用选择器中勾选一个或多个应用，设置锁定时长（年/天/小时/分钟或预设）或截止日期，确认后立即锁定
- **到期自动解锁** — 锁定到期后自动恢复应用，无需手动操作
- **锁定只能延长** — 对已锁定的应用再次设置期限，会取更晚的解锁时间，不能被更短的时长覆盖
- **防卸载重装** — 锁定期内卸载再重装目标应用，会被立即重新挂起
- **防改时间** — 通过单调时钟检测系统时间被调快/调慢，改用可信时间计算剩余期限
- **防绕过** — 锁定期内禁止修改系统日期时间、禁止进入安全模式、禁止卸载 FocusLock 自身；全部解锁后自动解除这些限制
- **锁定备份与恢复** — 锁定记录同时备份到系统侧的 Device Policy 存储，应用数据被清除或 FocusLock 自身更新后仍能恢复锁定
- **系统应用保护** — 系统关键应用（设置、系统界面、电话、安装器等）永远不会出现在选择器中，也不能被锁定

## 为什么需要 Device Owner

普通应用无法挂起其他应用，也无法阻止用户修改系统时间或卸载自己。把 FocusLock 设为 Device Owner（`dpm set-device-owner`）后才能使用：

- `DevicePolicyManager.setPackagesSuspended()` — 应用在系统层面被挂起，而不是被悬浮窗遮挡
- `UserManager` 限制项 — `DISALLOW_CONFIG_DATE_TIME`、`DISALLOW_SAFE_BOOT`
- `setUninstallBlocked()` — 锁定期间阻止卸载 FocusLock 自身
- `setApplicationRestrictions()` — 保存锁定记录的系统侧备份

## 核心设计

- **核心逻辑与系统能力解耦。** `LockManager` 只依赖 `LockEnforcer`、`LockGuard`、`TrustedTimeProvider` 三个接口，单元测试中用假实现替换，无需真机即可覆盖锁定/解锁/重装/恢复等路径。
- **锁定只能延长。** 再次锁定同一应用时取 `max(existing.unlockAt, newUnlockAt)`，保证已锁定的应用不能提前解锁。
- **三重防绕过：**
  - *时间篡改*：`TimeAnchorPolicy` 记录「墙钟时间 + 单调时钟 + 开机次数」锚点；同一开机周期内墙钟与单调时钟差值超过 5 分钟即视为被篡改，改用单调时钟推算当前时间。
  - *重装绕过*：除了静态的 `PackageChangeReceiver`，锁定期内还会启动前台服务 `LockGuardService`，动态监听装包广播并在 Android 15 跳过后台静态接收器时依然及时重新挂起应用；挂起后会反复确认直到系统报告已生效。
  - *数据清除*：锁定记录同步备份到系统侧，`reapplyActiveLocks()` 在启动、开机、自身更新后从备份补齐缺失记录。
- **双重到期唤醒。** `ExpiryScheduler` 以 `ELAPSED_REALTIME_WAKEUP` 精确闹钟为主、WorkManager 单次任务为兜底，均基于单调时钟，不受修改系统时间影响。
- **按需常驻。** 前台守护服务只在存在活跃锁定时运行，全部到期后自动停止，不常驻、不轮询。

## 架构

```mermaid
graph TD
    UI["Compose UI<br/>HomeScreen · AppPickerScreen"] --> VM["ViewModels"]
    VM --> LM["LockManager<br/>（核心业务逻辑）"]
    LM --> ENF["LockEnforcer<br/>AndroidLockEnforcer"]
    LM --> GRD["LockGuard<br/>AndroidLockGuard"]
    LM --> TIME["TrustedTimeProvider<br/>TimeGuard"]
    LM --> DAO["LockedAppDao"]
    DAO --> DB[("Room DB<br/>locked_apps")]
    ENF --> DPM["DevicePolicyManager"]
    GRD --> SVC["LockGuardService<br/>（锁定期前台守护）"]
    SCHED["ExpiryScheduler"] --> ALARM["AlarmManager + WorkManager"]
    RECV["BootReceiver · TimeChangeReceiver<br/>PackageChangeReceiver · ExpiryAlarmReceiver"] --> LM
    RECV --> SCHED
```

```
app/src/main/java/com/tyler/selfcontrol/
├── data/
│   ├── model/LockedApp.kt          # Room 实体：包名、应用名、锁定时间、解锁时间
│   ├── dao/LockedAppDao.kt         # 锁定记录读写
│   └── database/FocusLockDatabase.kt
├── di/                             # Hilt 模块（Database / Lock / Time / Clock）
├── domain/
│   ├── LockManager.kt              # 锁定、到期解锁、重装重挂、恢复、限制开关
│   ├── LockTime.kt                 # 解锁时间计算与格式化
│   ├── ExpiryScheduler.kt          # 到期唤醒调度
│   ├── TimeGuard.kt                # 持久化时间锚点
│   ├── TimeAnchorPolicy.kt         # 防改时间纯逻辑
│   ├── LockEnforcer.kt / AndroidLockEnforcer.kt  # 系统锁定能力抽象与实现
│   ├── LockGuard.kt / AndroidLockGuard.kt        # 前台守护抽象与实现
│   ├── TrustedTimeProvider.kt
│   └── ProtectedPackages.kt        # 不可锁定的系统关键应用名单
├── receiver/                       # 开机、时间变化、装包变化、到期闹钟、设备管理员
├── service/LockGuardService.kt     # 锁定期前台守护
├── worker/UnlockWorker.kt          # WorkManager 兜底到期解锁
└── ui/                             # Compose 界面（Home、AppPicker、主题）
```

**技术栈：** Kotlin 2.0 · Jetpack Compose · Material 3 · Room · Hilt · WorkManager · Coroutines

## 工作原理

### 锁定流程

1. `HomeScreen` 点击「锁定应用」进入 `AppPickerScreen`，列出可启动的应用（排除受保护包与 FocusLock 自身）
2. 选择应用与时长/截止日期，确认后调用 `LockManager.lockApps()`
3. 校验 Device Owner 状态与解锁时间，过滤受保护包
4. 调用 `setPackagesSuspended()` 挂起应用，仅保存成功的记录
5. 写入 Room 数据库，并把记录备份到系统侧
6. 同步开启时间限制、安全模式限制、防卸载，并启动前台守护服务
7. 重新安排下一次到期唤醒

### 到期解锁

`ExpiryScheduler` 找到最早一个未来的 `unlockAt`，分别安排 AlarmManager 精确闹钟和 WorkManager 单次任务。任一触发后调用 `LockManager.reapplyActiveLocks()`：先解除到期应用的挂起并清理记录，若已无活跃锁定则解除全部限制、停止守护服务并重置时间锚点。

### 重启 / 进程重建 / 自身更新

`BootReceiver`、`PackageChangeReceiver`（`MY_PACKAGE_REPLACED`）、`LockGuardService` 启动以及 `Application.onCreate()` 都会调用 `reapplyActiveLocks()`，确保锁定状态不会因系统行为丢失。

## 测试

单元测试覆盖核心领域逻辑：

- `LockManagerTest` — 锁定校验、延长不可缩短、受保护包过滤、部分失败、到期解锁、重装重挂、备份恢复、守护服务启停
- `LockTimeTest` — 时长计算（含多年与溢出）、日期时间转换、剩余时间格式化
- `TimeAnchorPolicyTest` — 首次锚定、重启重锚、正常校时、向前/向后改时间检测

```bash
./gradlew testDebugUnitTest
```

CI 在每次 push 和 PR 时运行 detekt、单元测试、lint 和 debug 构建。

## 快速开始

> **注意：** 设置 Device Owner 需要一台恢复出厂设置（或全新的模拟器）且未登录任何 Google 账号的设备，这是 Android 平台的要求。

```bash
# 1. 构建
./gradlew assembleDebug

# 2. 安装（模拟器用 -e，真机替换为 -d）
adb -e install -r -t app/build/outputs/apk/debug/app-debug.apk

# 3. 设为 Device Owner
adb shell dpm set-device-owner com.tyler.selfcontrol/.receiver.SelfControlDeviceAdminReceiver

# 4. 验证
adb shell dumpsys device_policy
```

更详细的配置说明见 [SETUP.md](SETUP.md)。

### 签名

如果根目录存在 `keystore.properties`，debug 和 release 构建都会使用该配置中的 keystore 签名，这样开发过程中重装 APK 不会丢失 Device Owner 状态。文件不存在时（例如 CI）回退到默认 debug 签名。

```properties
# keystore.properties（不提交到版本库）
storeFile=your.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

## 已知限制

- 需要 Device Owner 状态，首次设置必须恢复出厂设置
- 部分系统应用无法被挂起，因此被排除在选择器之外
- 锁定期内禁止修改系统时间，依赖时间准确性的用户需提前确认
- debug 包带有 `android:testOnly="true"`，可用 `adb shell dpm remove-active-admin` 解除 Device Owner，方便开发测试；release 包无此标记

## License

[MIT](LICENSE)

本项目基于 [TTeuber/AndroidPhoneManager](https://github.com/TTeuber/AndroidPhoneManager) 重写，沿用其 MIT 许可证，原始版权声明保留在 [LICENSE](LICENSE) 中。
