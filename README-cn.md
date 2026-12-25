<p align="center">
  <img src="docs/logo.png" alt="Coloriser 17 logo" width="140">
</p>

<h1 align="center">Coloriser 17</h1>

---

<p align="center"><b>面向 ColorOS 17 的系统界面 iOS 化 Xposed 模块</b></p>

<p align="center">从状态栏、控制中心、通知中心到锁屏和手势条，全部为 ColorOS 17 打造；所有功能默认关闭、按需开启，只改外观，不改 ColorOS 原有行为。</p>

<p align="center"><a href="README.md">English</a> | <b>简体中文</b> | <a href="README-tr.md">Türkçe</a></p>

<p align="center">
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/v/release/tr1ckyv2/coloriser17?style=flat&label=release&color=blue" alt="Latest release"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/downloads/tr1ckyv2/coloriser17/total?style=flat&label=GitHub%20download&color=blue" alt="GitHub downloads"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/stargazers"><img src="https://img.shields.io/github/stars/tr1ckyv2/coloriser17?style=flat&label=stars&color=yellow" alt="Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blueviolet?style=flat" alt="AGPL-3.0"></a>
  <a href="https://t.me/tr1ckyscrappylab"><img src="https://img.shields.io/badge/Telegram-channel-blue?style=flat&logo=telegram&logoColor=white" alt="Telegram channel"></a>
</p>

## 截图

<p align="center">
  <img src="docs/screenshots/notification-center.png" alt="iOS 27 notification center" width="280">
  <img src="docs/screenshots/statusbar.png" alt="iOS status bar" width="420">
</p>

## 简介

Coloriser 17 通过 [libxposed API 101](https://github.com/libxposed/api) 连接到 OPPO / OnePlus / realme 设备上的 **ColorOS 17** `com.android.systemui` 进程。它只改变外观，保留 ColorOS 原有行为。设置应用采用 iOS 风格玻璃界面，支持 English、简体中文、Русский 和 Türkçe。

> 本项目与 Apple、OPPO、OnePlus 或 realme 无关。Apple、iOS、OPPO、OnePlus、realme 和 ColorOS 是各自公司的商标。

## 功能（v1.0.0）

### 状态栏
- **iOS 27 内置图标**：Wi-Fi、移动信号、电池和充电闪电。
- **iOS 时钟样式**：`09:41 → 9:41`，字体更粗。
- **大号 4G / 5G 标签**：使用苹果字体，可自定义字重；隐藏小号网络文字和数据箭头。
- **电池**：电池内闪电、苹果字体和自定义字重。
- **Wi-Fi**：把 VPN 钥匙角标合并到 Wi-Fi 图标。
- **信号布局**：单排信号支持 Wi-Fi、VPN 和大号制式，并避让流体云。
- **隐藏**：运营商名称、网速和左侧应用通知图标。
- **通知图标比例**跟随时钟大小（70–130%）。

### 时钟与图标
- **时钟旁图标**：勿扰月亮、静音、振动、闹钟、耳机、NFC 和蓝牙，同时只显示一个。
- **iOS 风格图标**和**淡入淡出动画**。
- **定位自动补位**：有空位时在时钟旁显示定位，并隐藏左侧重复图标。
- **专注模式联动**：跟随就寝、驾驶和游戏模式；定时勿扰仍显示月亮。
- **空闲图标**：爱心、星星、个人、工作、睡眠、驾驶、游戏或飞机。
- **彩色胶囊**：录屏红色、通话绿色、导航蓝色。

### 控制中心
- **圆角磁贴和滑块**：磁贴、2x1 卡片、亮度和音量滑块使用 28dp 圆角。
- **iOS 蓝色强调**：开启的磁贴使用 `#0A84FF`。
- **毛玻璃模糊**：增强通知栏和控制中心背景模糊。
- **深色毛玻璃**（实验性，默认关闭）。
- 关闭开关后立即恢复原样。

### 通知与锁屏
- **iOS 27 通知中心**：通透圆润的 Liquid Glass 卡片、居中日期和时钟，隐藏设置按钮和展开箭头；列表可滚动且不会误关面板，滑到底部后可轻松关闭面板。
- **圆形全部清除按钮**。
- **锁屏与息屏通知上移**：底部边距可调（24–480dp）。
- **iOS 锁屏时钟**：粗体紧凑字体。

### 导航与布局
- **沉浸式手势条**：可调长度（40–200dp）和底部间距（0–12dp），主屏幕指示条加宽居中。
- **布局滑块**：时钟大小、字重和边距；整体图标大小；信号、4G/5G、Wi-Fi 和电池各自大小；图标间距、图标边距、4G/5G 与电池字重。

### 设置应用
- **玻璃界面**：蓝白和黑白主题、状态栏实时预览、语言选择（跟随系统、English、简体中文、Русский、Türkçe）。
- **模块页面**：布局、图标与导航、关于三个标签页；关于页可隐藏启动器图标，隐藏后仍可从 LSPosed 管理器打开模块设置。
- **诊断**：一键收集适配信息，导出本地 TXT 和 ZIP、复制和清除；重启 SystemUI；启动保护和功能暂停提示。
- **检查更新**：[GitHub Releases](https://github.com/tr1ckyv2/coloriser17/releases)。
- **Telegram 频道**：[t.me/tr1ckyscrappylab](https://t.me/tr1ckyscrappylab)。

## 安装

1. 从 [Releases](https://github.com/tr1ckyv2/coloriser17/releases) 下载 APK，或从源码构建。
2. 安装并打开一次应用。
3. 在 LSPosed 中启用 **Coloriser 17**，作用域只选 **SystemUI**（`com.android.systemui`）。
4. 重启手机或重启 SystemUI。
5. 在应用中开关功能。大多数修改立即生效；手势条和部分时钟修改需要重启 SystemUI。

**回滚：** 在 LSPosed 中停用模块、关闭主开关，或使用安全模式。若某项功能在您的 ROM 上无效，请查看 LSPosed 日志中的 `Coloriser17` 行或使用应用内诊断。

## 构建

需要 JDK 17+（推荐 JDK 21）、Android SDK Platform 37 和 Build Tools 36.0.0，已包含 Gradle Wrapper 和 Android Gradle Plugin。

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。在 `local.properties` 中设置 `sdk.dir=<Android SDK 路径>`。`app/libs/api-101.0.0.jar` 仅用于编译（`compileOnly`），运行时由 LSPosed 提供 API。

## 我的其他项目

- [Kagami-mount-lab](https://github.com/tr1ckyv2/Kagami-mount-lab) — 基于 Kasumi Next、OverlayFS 和 Magic Mount 的 KernelSU 元模块，支持按模块挂载。它提供无需系统的广告拦截、原生模块诊断和离线 WebUI。
- [trizygisk](https://github.com/tr1ckyv2/trizygisk) — 即将推出。一个基于 `task_work` 注入的 Zygisk 模块。

## 致谢与许可证

ColorOS 17 钩子研究和第三方致谢见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。Coloriser 17 以 [AGPL-3.0](LICENSE) 许可证发布，第三方组件保留各自的许可证。
