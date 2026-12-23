# FocusLock 配置说明

## 环境要求

- Android Studio，或命令行工具 + Android SDK（compileSdk 36）
- JDK 11 或更高版本（本项目编译目标为 Java 11）
- Android 13+（API 33+）的模拟器或真机

## 首次配置

1. 确保 `local.properties` 中的 `sdk.dir` 指向本机 Android SDK 路径
2. 可选：在项目根目录创建 `keystore.properties`（见下方“签名配置”），否则使用默认 debug 签名
3. 用 Android Studio 打开项目，等待 Gradle 同步完成

## 在 Android Studio 中运行

1. 打开项目，等待 Gradle 同步
2. 选择模拟器或连接的设备
3. 点击 Run ▶️

## 设为 Device Owner

安装应用后，需要通过 ADB 将 FocusLock 设为 Device Owner：

**重要：** 设备必须已恢复出厂设置，且未添加任何 Google 账号。

```bash
adb shell dpm set-device-owner com.tyler.selfcontrol/.receiver.SelfControlDeviceAdminReceiver
```

成功后会输出：`Success: Device owner set to package com.tyler.selfcontrol`

验证状态：

```bash
adb shell dumpsys device_policy
```

## 签名配置

开发过程中需要反复重装 APK。如果每次签名不同，Device Owner 状态会丢失。在项目根目录创建不提交到版本库的 `keystore.properties`：

```properties
storeFile=your.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

存在该文件时，debug 与 release 构建都会使用它签名；不存在时回退到默认 debug 签名（CI 场景）。

## 开发调试

debug 包在 `app/src/debug/AndroidManifest.xml` 中声明了 `android:testOnly="true"`，因此开发阶段可以用以下命令解除 Device Owner，无需恢复出厂设置：

```bash
adb shell dpm remove-active-admin com.tyler.selfcontrol/.receiver.SelfControlDeviceAdminReceiver
```

## 命令行构建

```bash
# Debug 构建
./gradlew assembleDebug

# Release 构建
./gradlew assembleRelease

# 运行单元测试
./gradlew testDebugUnitTest

# 静态分析
./gradlew detekt

# Lint
./gradlew lintDebug
```

APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`

## 常见问题

**"Device owner can only be set on factory reset device"**
- 恢复出厂设置测试设备/模拟器
- 设置过程中不要添加 Google 账号
- 再执行 ADB 命令

**"Not allowed to set device owner"**
- 确认设备上没有用户账号
- 确认应用已安装
- 确认包名与命令一致

**构建提示 Java 版本错误**
- 项目 `compileOptions` 与 `kotlinOptions` 使用 Java 11
- 确认本机 JDK 版本满足要求，必要时在 Android Studio 中调整 Gradle JDK

## 不纳入 Git 的文件

以下文件包含密钥，已被 `.gitignore` 忽略，请自行备份：

- `keystore.properties` — keystore 密码配置
- `*.keystore` / `*.jks` — 签名密钥
- `local.properties` — 本机 SDK 路径
