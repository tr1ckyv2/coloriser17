<p align="center">
  <img src="docs/logo.png" alt="Coloriser 17 logo" width="140">
</p>

<h1 align="center">Coloriser 17</h1>

---

<p align="center"><b>An LSPosed module that gives the ColorOS 17 system interface an iOS look</b></p>

<p align="center">Status bar, control center, notification center, lock screen and gesture bar, built for ColorOS 17. Every feature is off by default and turns on when you choose; only the look changes, ColorOS behavior stays.</p>

<p align="center"><b>English</b> | <a href="README-cn.md">简体中文</a> | <a href="README-tr.md">Türkçe</a></p>

<p align="center">
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/v/release/tr1ckyv2/coloriser17?style=flat&label=release&color=blue" alt="Latest release"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/downloads/tr1ckyv2/coloriser17/total?style=flat&label=GitHub%20download&color=blue" alt="GitHub downloads"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/stargazers"><img src="https://img.shields.io/github/stars/tr1ckyv2/coloriser17?style=flat&label=stars&color=yellow" alt="Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blueviolet?style=flat" alt="AGPL-3.0"></a>
  <a href="https://t.me/tr1ckyscrappylab"><img src="https://img.shields.io/badge/Telegram-channel-blue?style=flat&logo=telegram&logoColor=white" alt="Telegram channel"></a>
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/notification-center.png" alt="iOS 27 notification center" width="280">
  <img src="docs/screenshots/statusbar.png" alt="iOS status bar" width="420">
</p>

## Introduction

Coloriser 17 connects to the **ColorOS 17** `com.android.systemui` process on OPPO / OnePlus / realme devices with [libxposed API 101](https://github.com/libxposed/api). It changes how the system looks while keeping ColorOS behavior. The settings app has an iOS-style glass UI in English, Simplified Chinese, Russian and Turkish.

> Not affiliated with Apple, OPPO, OnePlus or realme. Apple, iOS, OPPO, OnePlus, realme and ColorOS are trademarks of their respective companies.

## Features (v1.0.0)

### Status bar
- **iOS 27 built-in icons** for Wi-Fi, cellular signal, battery and charging bolt.
- **iOS clock style**: `09:41 → 9:41`, with a heavier weight.
- **Large 4G / 5G label** with Apple font and optional custom weight; hide small network text and data arrows.
- **Battery**: bolt inside battery, Apple font and optional custom weight.
- **Wi-Fi**: merge the VPN key badge into the Wi-Fi icon.
- **Signal layout**: single-row signal with Wi-Fi, VPN and large network label; avoids Fluid Cloud overlap.
- **Hide** carrier name, network speed and left app notification icons.
- **Notification icon scale** follows the clock size (70–130%).

### Clock and icons
- **Icons beside the clock**: Do Not Disturb moon, silent, vibrate, alarm, headset, NFC and Bluetooth. Only one shows at a time.
- **iOS style glyphs** and **crossfade animation** for clock-side icons.
- **Auto location**: shows location beside the clock when a slot is free and hides the duplicate left icon.
- **Focus mode sync**: follows Bedtime, Driving and Game modes; scheduled Do Not Disturb still shows the moon.
- **Idle icon**: heart, star, person, work, sleep, drive, game or plane.
- **Colored capsules**: red for recording, green for calls, blue for navigation.

### Control center
- **Rounded tiles and sliders**: 28dp corners for tiles, 2x1 cards, brightness and volume sliders.
- **iOS blue accent**: active tiles use `#0A84FF`.
- **Frosted glass blur** for the shade and control center backdrop.
- **Dark frosted glass** (experimental, off by default).
- All four restore the original look live when turned off.

### Notifications and lock screen
- **iOS 27 notification center**: clear rounded Liquid Glass cards, centered date and clock, hidden settings button and expand arrows; the list scrolls without closing the panel and closes easily at the end.
- **Round clear-all button**.
- **Raise lock screen and always-on notifications** with an adjustable bottom margin (24–480dp).
- **iOS lock clock** with a heavy, tight typeface.

### Navigation and layout
- **Immersive gesture bar**: adjustable length (40–200dp) and bottom gap (0–12dp), plus a wide centered home indicator.
- **Layout sliders**: clock size, weight and margins; overall icon size; separate signal, 4G/5G, Wi-Fi and battery sizes; gaps between icons; icon margins; 4G/5G and battery font weights.

### Settings app
- **Glass UI** with blue-white and black-white themes, live status bar preview and language selector (System default, English, 简体中文, Русский, Türkçe).
- **Module pages**: Layout, Icons and navigation, About. The About page can hide the launcher icon; the module settings stay reachable from the LSPosed manager when the icon is hidden.
- **Diagnostics**: one-tap adapter report, local TXT and ZIP export, copy and clear; SystemUI restart; startup protection and pause notice when a hook does not load.
- **Update check** from [GitHub Releases](https://github.com/tr1ckyv2/coloriser17/releases).
- **Telegram channel**: [t.me/tr1ckyscrappylab](https://t.me/tr1ckyscrappylab).

## Install

1. Download the APK from [Releases](https://github.com/tr1ckyv2/coloriser17/releases) or build it from source.
2. Install and open the app once.
3. In LSPosed, enable **Coloriser 17** and select only **SystemUI** (`com.android.systemui`) as scope.
4. Reboot the phone or restart SystemUI.
5. Turn features on or off in the app. Most changes apply live; gesture bar and some clock changes need a SystemUI restart.

**Rollback:** disable the module in LSPosed, turn off the main switch, or use safe mode. If a feature fails on your ROM build, check the `Coloriser17` lines in the LSPosed log or use Diagnostics in the app.

## Build

Needs JDK 17+ (JDK 21 recommended), Android SDK Platform 37 and Build Tools 36.0.0. Gradle Wrapper and Android Gradle Plugin are included.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`. Set `sdk.dir=<Android SDK path>` in `local.properties`. `app/libs/api-101.0.0.jar` is build-only (`compileOnly`); LSPosed provides the API at runtime.

## Other projects

- [Kagami-mount-lab](https://github.com/tr1ckyv2/Kagami-mount-lab) — A KernelSU metamodule for per-module mounting with Kasumi Next, OverlayFS and Magic Mount. It adds systemless ad blocking, native module diagnostics and an offline WebUI.
- [trizygisk](https://github.com/tr1ckyv2/trizygisk) — Coming soon. A Zygisk module based on `task_work` injection.

## Credits and license

ColorOS 17 hook research and third-party credits are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Coloriser 17 is licensed under [AGPL-3.0](LICENSE); third-party components keep their own licenses.
