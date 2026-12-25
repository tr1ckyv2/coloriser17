# Coloriser 17

**English** · [简体中文](#简体中文) · [Türkçe](#türkçe)

**An LSPosed module that gives the ColorOS 17 system interface an iOS look.**

> Suggested GitHub description: `An LSPosed module that gives ColorOS 17 SystemUI an iOS look: status bar, control center, lock screen and notifications.`

Coloriser 17 connects to the **ColorOS 17** `com.android.systemui` process on OPPO / OnePlus / realme devices with [libxposed API 101](https://github.com/libxposed/api) and applies settings that move the system's own look closer to iPhone / iOS 26+. The settings app uses iOS-style grouped lists and offers a language selector: System default, English (US), Simplified Chinese, Russian and Turkish.

> This project is not affiliated with Apple, OPPO, OnePlus or realme. Apple, iOS, OPPO, OnePlus, realme and ColorOS are trademarks of their respective companies.

## Features (v0.1.0)

All features except the experimental dark glass tint are **on** by default; dark glass is off on first install. The main switch (`iOS Look`) pauses everything; each feature can also be turned off on its own.

| Section | Feature | What it does |
| --- | --- | --- |
| Status bar | iOS clock style | Shows the 24-hour clock as `09:41 → 9:41` and gives the clock a medium-bold weight. |
| Status bar | iOS battery icon | Draws a rounded iOS battery with a terminal nub. Green fill and a bolt while charging, yellow at 20% and below. |
| Status bar | iOS signal and Wi-Fi icons | Draws signal bars and the Wi-Fi icon like iOS 27. Hides vibrate, SIM and other extra icons. |
| Status bar | Hide carrier name | Removes operator text from the lock screen, status bar and control center. |
| Status bar | Hide network speed | Removes the live speed readout from the status bar. |
| Status bar | Hide notification icons | Keeps only the clock and system icons, like iOS. |
| Control center | Rounded tiles and sliders | Gives tiles, 2x1 cards and brightness / volume sliders a 28dp corner radius. Turning the setting off restores tile, card and slider corners live. |
| Control center | iOS blue accent | Paints active tiles in iOS system blue `#0A84FF`. |
| Control center | Frosted glass blur | Raises the blur of the notification shade and control center backdrop to 80dp. Turning the setting off restores the original blur live. |
| Control center | Dark frosted glass (experimental, off by default) | Adds a translucent dark tone to the control center backdrop. Turning the setting off restores the original backdrop live. |
| Notifications | iOS 27 notification center | Makes notification cards clear and round like Liquid Glass. Moves the clock, date and notification text closer to the iOS layout. Hides the settings button and expand arrows. |
| Notifications | Round clear all | Turns the clear-all button in the notification shade into a circle. |
| Lock screen | iOS lock clock | Uses a heavy, tight iOS-style typeface for the lock screen clock. |
| Navigation | iOS home indicator | Widens the bottom gesture bar to about 34% of the screen width and centres it. |
| App | Language | Selects the app language from the top of the settings screen: System default, English (US), Simplified Chinese, Russian, Turkish. System default follows the phone language (zh, ru, tr) and falls back to English for all other languages. |

### How it works

- Module entry: `dev.coloriser17.ColoriserModule` (`libxposed API 101`, scope `com.android.systemui` only).
- Hooks find ColorOS 17 SystemUI classes by name. If a class or method is missing on that ROM build, only that feature is skipped and a line is written to the LSPosed log with the `Coloriser17` tag.
- Every hook callback is guarded against errors, so SystemUI does not crash and the user always has a way back.
- Settings live in the `coloriser17` `SharedPreferences` group. Hooks read this group through LSPosed remote preferences and refresh it once per second to apply changes live.

### Installation

1. Download the APK from the [Releases](https://github.com/tr1ckyv2/coloriser17/releases) page, or build it with the command below if no release exists yet.
2. Install the APK and open the app once.
3. In the LSPosed manager, enable the **Coloriser 17** module and select only **SystemUI** (`com.android.systemui`) as scope.
4. Reboot the phone, or restart SystemUI.
5. Turn off any feature you do not want in the settings. Most changes appear at once; hidden views, the clear-all button, corner settings (tiles, 2x1 cards, brightness and volume sliders), blur and glass tint return live when the setting is turned off.

**Rollback:** If a setting breaks SystemUI, disable the module in the LSPosed manager, turn off the main switch, or boot the phone in safe mode and disable the module. This is a young module; back up your data before the first install.

### Building

Requirements: JDK 17+ (JDK 21 or 25 recommended), Android SDK Platform 37 (`platforms;android-37.0`) and Build Tools 36.0.0. Gradle Wrapper 9.3.1 and Android Gradle Plugin 9.1.0 are used.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

Do not forget to write `sdk.dir=<Android SDK path>` into `local.properties`. `app/libs/api-101.0.0.jar` is used at build time only (`compileOnly`); LSPosed provides the API at runtime.

### Verification status

- `v0.1.0`: verified with `:app:assembleDebug`, `:app:lintDebug` (0 issues) and 9 JVM unit tests (`IosTextTest`, `BatteryGeometryTest`, `SettingsKeysTest`, `FeatureCatalogTest`). The APK contains only module classes; the `libxposed` API and the Kotlin runtime are not bundled.
- Core visual features (status bar clock, iOS battery, Wi-Fi icon, notification center glass cards and clock, control center corners and blue accent, 12/24-hour and night-mode checks) were checked on a physical ColorOS 17 device.
- Hook targets are based on class names and method signatures of open-source modules that run on ColorOS 17 (see the credits list below).
- ColorOS builds vary by device, region and OTA. If a feature has no effect, check the `Coloriser17` lines in the LSPosed log or restart SystemUI.
- Live restore paths (hidden views, clear-all, corner radius: slider / tile / 2x1 card, blur and glass tint) are marked with `ON-DEVICE CHECK` in the code; they are not yet verified on device.
- Built against Android 17 (API 37) SDK stubs (`platforms;android-37.0`); hook targets were compared with the class, method and field signatures in ColorOS 17 reference sources.

### Roadmap

- iOS notification dots and more status bar details.
- Dynamic Island look for Fluid Cloud / camera cutout and capsule effects.
- Rounded notification cards and iOS-style notification headers.
- Recents cards, volume panel and power menu changes.
- Lock screen clock size, date format and wallpaper blur.
- Live preview and a SystemUI restart button for every setting.

### Project structure

| Path | Content |
| --- | --- |
| `app/src/main/java/dev/coloriser17/ColoriserModule.java` | libxposed API 101 entry point, SystemUI scope. |
| `app/src/main/java/dev/coloriser17/hooks/` | Status bar, battery, control, notification and navigation hooks. |
| `app/src/main/java/dev/coloriser17/xposed/` | Hook callback, reflection helpers and SystemUI context. |
| `app/src/main/java/dev/coloriser17/ui/MainActivity.java` | iOS-style settings screen with the language selector. |
| `app/src/main/java/dev/coloriser17/IosText.java`, `BatteryGeometry.java` | Pure helpers with unit tests. |
| `app/src/main/res/values*/strings.xml` | UI text in English (default), Simplified Chinese (`zh-rCN`), Russian (`ru`) and Turkish (`tr`). |
| `app/src/main/resources/META-INF/xposed/` | `module.prop`, `java_init.list`, `scope.list`. |

### Credits

Open-source projects studied for ColorOS 17 SystemUI class names and hook approaches: [rikumi/coloros-mod](https://github.com/rikumi/coloros-mod) (GPL-3.0), [SANWU5/c17-statusbar](https://github.com/SANWU5/c17-statusbar) (GPL-3.0), [suqi8/OShin](https://github.com/suqi8/OShin) (AGPL-3.0), [MiToverG422/ONextBox](https://github.com/MiToverG422/ONextBox) (GPL-3.0), [DHD2280/Oxygen-Customizer](https://github.com/DHD2280/Oxygen-Customizer) (GPL-3.0), [MuYuanXing/FrostShade](https://github.com/MuYuanXing/FrostShade) (MPL-2.0), [Luckyumimi/Color-lyric](https://github.com/Luckyumimi/Color-lyric), [luckyzyx/LuckyTool](https://github.com/luckyzyx/LuckyTool) (GPL-3.0), [Zechariah0825/LuckyTool-Reborn](https://github.com/Zechariah0825/LuckyTool-Reborn) (GPL-3.0) and [thesajidalam/coloroslab](https://github.com/thesajidalam/coloroslab) (MIT). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for details.

### License

Coloriser 17 is released under the [AGPL-3.0](LICENSE) license. Third-party components keep their own licenses.

---

## 简体中文

[English](#coloriser-17) · **简体中文** · [Türkçe](#türkçe)

**给 ColorOS 17 系统界面带来 iOS 外观的 LSPosed 模块。**

> 建议的 GitHub 描述：`为 ColorOS 17 SystemUI 提供 iOS 外观的 LSPosed 模块：状态栏、控制中心、锁屏和通知。`

Coloriser 17 通过 [libxposed API 101](https://github.com/libxposed/api) 连接到 OPPO / OnePlus / realme 设备上的 **ColorOS 17** `com.android.systemui` 进程，并应用设置，让系统自身的外观更接近 iPhone / iOS 26+。设置应用采用 iOS 风格的分组列表，并提供语言选择：跟随系统、English (US)、简体中文、Русский、Türkçe。

> 本项目与 Apple、OPPO、OnePlus 或 realme 无关。Apple、iOS、OPPO、OnePlus、realme 和 ColorOS 是各自公司的商标。

### 功能（v0.1.0）

除实验性的深色玻璃色调外，所有功能默认**开启**；深色玻璃在首次安装时关闭。主开关（`iOS 外观`）关闭后全部暂停，也可以单独关闭每一项。

| 分组 | 功能 | 作用 |
| --- | --- | --- |
| 状态栏 | iOS 时钟样式 | 以 iOS 方式显示 24 小时制时间 `09:41 → 9:41`，并让时钟字体更粗。 |
| 状态栏 | iOS 电池图标 | 把电池改为带圆角边框和电极凸起的 iOS 电池。充电时为绿色填充和闪电，20% 及以下为黄色填充。 |
| 状态栏 | iOS 信号和 Wi-Fi 图标 | 像 iOS 27 一样绘制信号格和 Wi-Fi 图标，隐藏振动、SIM 和其他额外图标。 |
| 状态栏 | 隐藏运营商名称 | 移除锁屏、状态栏和控制中心中的运营商文字。 |
| 状态栏 | 隐藏网速 | 移除状态栏中的实时网速显示。 |
| 状态栏 | 隐藏通知图标 | 像 iOS 一样只保留时钟和系统图标。 |
| 控制中心 | 圆角磁贴和滑块 | 给磁贴、2x1 卡片和亮度 / 音量滑块加上 28dp 圆角。关闭后磁贴、卡片和滑块圆角立即恢复。 |
| 控制中心 | iOS 蓝色强调 | 用 iOS 系统蓝 `#0A84FF` 绘制开启的磁贴。 |
| 控制中心 | 毛玻璃模糊 | 把通知栏和控制中心背景的模糊提高到 80dp。关闭后背景立即恢复原来的模糊。 |
| 控制中心 | 深色毛玻璃（实验性，默认关闭） | 为控制中心背景添加半透明深色调。关闭后背景立即恢复原样。 |
| 通知 | iOS 27 通知中心 | 让通知卡片像 Liquid Glass 一样通透圆润，让时钟、日期和通知文字更接近 iOS 布局，并隐藏设置按钮和展开箭头。 |
| 通知 | 圆形全部清除 | 把通知栏中的全部清除按钮变成圆形。 |
| 锁屏 | iOS 锁屏时钟 | 为锁屏时钟使用粗体、紧凑的 iOS 风格字体。 |
| 导航 | iOS 主屏幕指示条 | 把底部手势条加宽到屏幕宽度的约 34% 并居中。 |
| 应用 | 语言 | 在设置页顶部选择应用语言：跟随系统、English (US)、简体中文、Русский、Türkçe。跟随系统时使用手机语言（zh、ru、tr），其他语言使用英语。 |

### 工作原理

- 模块入口：`dev.coloriser17.ColoriserModule`（`libxposed API 101`，作用域仅为 `com.android.systemui`）。
- 钩子按类名查找 ColorOS 17 SystemUI 类；如果某个类或方法在该 ROM 版本中不存在，只跳过该功能，并在 LSPosed 日志中写入 `Coloriser17` 标签的行。
- 所有钩子回调都有错误保护，避免 SystemUI 崩溃，并始终给用户留下恢复的方法。
- 设置保存在名为 `coloriser17` 的 `SharedPreferences` 组中；钩子通过 LSPosed 远程首选项读取，并每秒刷新一次以实时应用更改。

### 安装

1. 从 [Releases](https://github.com/tr1ckyv2/coloriser17/releases) 页面下载 APK；如果还没有发布版本，用下面的命令自行构建。
2. 安装 APK 并打开应用一次。
3. 在 LSPosed 管理器中启用 **Coloriser 17** 模块，作用域只选择 **SystemUI**（`com.android.systemui`）。
4. 重启手机，或重启 SystemUI。
5. 在设置中关闭不需要的功能。大多数更改立即生效；隐藏的视图、全部清除按钮、圆角设置（磁贴、2x1 卡片、亮度和音量滑块）、模糊和玻璃色调在关闭设置后会立即恢复。

**恢复：** 如果某个设置导致 SystemUI 异常，请在 LSPosed 管理器中停用模块、关闭主开关，或在安全模式下开机并停用模块。本项目还很年轻，首次安装前请备份数据。

### 构建

要求：JDK 17+（建议 JDK 21 或 25）、Android SDK Platform 37（`platforms;android-37.0`）和 Build Tools 36.0.0。使用 Gradle Wrapper 9.3.1 和 Android Gradle Plugin 9.1.0。

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Windows：

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

别忘了在 `local.properties` 中写入 `sdk.dir=<Android SDK 路径>`。`app/libs/api-101.0.0.jar` 只在构建时使用（`compileOnly`）；运行时 API 由 LSPosed 提供。

### 验证状态

- `v0.1.0`：已通过 `:app:assembleDebug`、`:app:lintDebug`（0 个问题）和 9 个 JVM 单元测试（`IosTextTest`、`BatteryGeometryTest`、`SettingsKeysTest`、`FeatureCatalogTest`）。APK 中只有模块类；不包含 `libxposed` API 和 Kotlin 运行时。
- 核心视觉功能（状态栏时钟、iOS 电池、Wi-Fi 图标、通知中心玻璃卡片和时钟、控制中心圆角和蓝色强调、12/24 小时制和夜间模式检查）已在 ColorOS 17 真机上检查。
- 钩子目标基于可在 ColorOS 17 上运行的开源模块（见下方致谢）的类名和方法签名。
- ColorOS 版本会因设备、地区和 OTA 而不同。如果某个功能没有效果，请查看 LSPosed 日志中的 `Coloriser17` 行或重启 SystemUI。
- 实时恢复路径（隐藏的视图、全部清除、圆角：滑块 / 磁贴 / 2x1 卡片、模糊和玻璃色调）在代码中标记为 `ON-DEVICE CHECK`；尚未在真机上验证。
- 针对 Android 17（API 37）SDK 存根（`platforms;android-37.0`）构建；钩子目标已与 ColorOS 17 参考源码中的类、方法和字段签名进行对比。

### 路线图

- iOS 通知圆点和更多状态栏细节。
- 为 Fluid Cloud / 摄像头开孔提供灵动岛外观和胶囊效果。
- 圆角通知卡片和 iOS 风格的通知标题。
- 最近任务卡片、音量面板和电源菜单调整。
- 锁屏时钟大小、日期格式和壁纸模糊。
- 每项设置的实时预览和 SystemUI 重启按钮。

### 项目结构

| 路径 | 内容 |
| --- | --- |
| `app/src/main/java/dev/coloriser17/ColoriserModule.java` | libxposed API 101 入口，作用域为 SystemUI。 |
| `app/src/main/java/dev/coloriser17/hooks/` | 状态栏、电池、控制、通知和导航钩子。 |
| `app/src/main/java/dev/coloriser17/xposed/` | 钩子回调、反射工具和 SystemUI 上下文。 |
| `app/src/main/java/dev/coloriser17/ui/MainActivity.java` | iOS 风格设置界面和语言选择。 |
| `app/src/main/java/dev/coloriser17/IosText.java`、`BatteryGeometry.java` | 带单元测试的纯辅助类。 |
| `app/src/main/res/values*/strings.xml` | 界面文字：英语（默认）、简体中文（`zh-rCN`）、俄语（`ru`）和土耳其语（`tr`）。 |
| `app/src/main/resources/META-INF/xposed/` | `module.prop`、`java_init.list`、`scope.list`。 |

### 致谢

为 ColorOS 17 SystemUI 类名和钩子方法提供参考的开源项目：[rikumi/coloros-mod](https://github.com/rikumi/coloros-mod)（GPL-3.0）、[SANWU5/c17-statusbar](https://github.com/SANWU5/c17-statusbar)（GPL-3.0）、[suqi8/OShin](https://github.com/suqi8/OShin)（AGPL-3.0）、[MiToverG422/ONextBox](https://github.com/MiToverG422/ONextBox)（GPL-3.0）、[DHD2280/Oxygen-Customizer](https://github.com/DHD2280/Oxygen-Customizer)（GPL-3.0）、[MuYuanXing/FrostShade](https://github.com/MuYuanXing/FrostShade)（MPL-2.0）、[Luckyumimi/Color-lyric](https://github.com/Luckyumimi/Color-lyric)、[luckyzyx/LuckyTool](https://github.com/luckyzyx/LuckyTool)（GPL-3.0）、[Zechariah0825/LuckyTool-Reborn](https://github.com/Zechariah0825/LuckyTool-Reborn)（GPL-3.0）和 [thesajidalam/coloroslab](https://github.com/thesajidalam/coloroslab)（MIT）。详情见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

### 许可证

Coloriser 17 以 [AGPL-3.0](LICENSE) 许可证发布。第三方组件保留各自的许可证。

---

## Türkçe

[English](#coloriser-17) · [简体中文](#简体中文) · **Türkçe**

**ColorOS 17 sistem arayüzünü iOS görünümüne kavuşturan LSPosed modülü.**

> Önerilen GitHub açıklaması: `ColorOS 17 SystemUI için iOS görünümü veren LSPosed modülü: durum çubuğu, kontrol merkezi, kilit ekranı ve bildirimler.`

Coloriser 17, OPPO / OnePlus / realme cihazlardaki **ColorOS 17** `com.android.systemui` sürecine [libxposed API 101](https://github.com/libxposed/api) ile bağlanır ve sistemin kendi görünümünü iPhone / iOS 26+ görünümüne yaklaştıran ayarlar uygular. Ayarlar uygulaması iOS tarzı gruplu listeler kullanır ve dil seçici sunar: Sistem varsayılanı, English (US), 简体中文, Русский ve Türkçe.

> Bu proje Apple, OPPO, OnePlus veya realme ile ilişkili değildir. Apple, iOS, OPPO, OnePlus, realme ve ColorOS ilgili şirketlerin ticari markalarıdır.

### Özellikler (v0.1.0)

Deneysel koyu cam tonu dışındaki tüm özellikler varsayılan olarak **açıktır**; koyu cam tonu ilk kurulumda kapalıdır. Ayarlardaki ana anahtar (`iOS Görünümü`) kapatılınca hepsi duraklar; tek tek kapatmak da mümkündür.

| Bölüm | Özellik | Ne yapar |
| --- | --- | --- |
| Durum çubuğu | iOS saat biçimi | 24 saatlik saati `09:41 → 9:41` biçiminde gösterir ve saat yazı tipini yarı kalın yapar. |
| Durum çubuğu | iOS pil simgesi | Yuvarlak çerçeveli ve çentikli iOS pili çizer. Şarjda yeşil dolgu ve şimşek, %20 ve altında sarı dolgu gösterir. |
| Durum çubuğu | iOS sinyal ve Wi-Fi simgeleri | Sinyal çubuklarını ve Wi-Fi simgesini iOS 27 gibi çizer. Titreşim, SIM ve diğer ek simgeleri gizler. |
| Durum çubuğu | Taşıyıcı adını gizle | Kilit ekranı, durum çubuğu ve kontrol merkezindeki operatör yazılarını kaldırır. |
| Durum çubuğu | Ağ hızını gizle | Durum çubuğundaki anlık hız göstergesini kaldırır. |
| Durum çubuğu | Bildirim simgelerini gizle | iOS gibi yalnızca saati ve sistem simgelerini bırakır. |
| Kontrol merkezi | Yuvarlak döşeme ve kaydırıcılar | Döşemelere, 2x1 kartlara ve parlaklık / ses kaydırıcılarına 28dp yuvarlak köşe verir. Ayar kapanınca döşeme, kart ve kaydırıcı köşeleri canlı olarak özgün hâline döner. |
| Kontrol merkezi | iOS mavi vurgu | Etkin döşemeleri iOS sistem mavisi `#0A84FF` ile boyar. |
| Kontrol merkezi | Buzlu cam bulanıklığı | Bildirim gölgesi ve kontrol merkezi arka planının bulanıklığını 80dp'ye çıkarır. Ayar kapanınca arka plan canlı olarak özgün bulanıklığına döner. |
| Kontrol merkezi | Koyu buzlu cam (deneysel, varsayılan kapalı) | Kontrol merkezi arka planına yarı saydam koyu bir ton ekler. Ayar kapanınca arka plan canlı olarak özgün hâline döner. |
| Bildirimler | iOS 27 bildirim merkezi | Bildirim kartlarını Liquid Glass gibi saydam ve yuvarlak yapar. Saat, tarih ve bildirim yazılarını iOS düzenine yaklaştırır; ayar ve açma oklarını gizler. |
| Bildirimler | Yuvarlak tümünü temizle | Bildirim tepsisindeki “tümünü temizle” düğmesini daire yapar. |
| Kilit ekranı | iOS kilit saati | Kilit ekranı saatine kalın ve sıkı aralıklı iOS benzeri yazı tipi uygular. |
| Gezinme | iOS ana çubuk | Alttaki hareket çubuğunu ekran genişliğinin yaklaşık %34'üne genişletir ve ortalar. |
| Uygulama | Dil | Ayarlar ekranının en üstünden uygulama dilini seçer: Sistem varsayılanı, English (US), 简体中文, Русский, Türkçe. Sistem varsayılanı telefonun dilini (zh, ru, tr) kullanır; diğer dillerde İngilizceye döner. |

### Nasıl çalışır?

- Modül girişi: `dev.coloriser17.ColoriserModule` (`libxposed API 101`, kapsam yalnızca `com.android.systemui`).
- Kancalar ColorOS 17 SystemUI sınıflarını sınıf adıyla bulur; bir sınıf veya yöntem o ROM yapısında yoksa yalnızca o özellik atlanır ve LSPosed günlüğüne `Coloriser17` etiketiyle yazılır.
- Tüm kanca çalışmaları hata yakalama ile korunur; amaç SystemUI'yi çökertmemek ve kullanıcıya her zaman geri dönüş yolu bırakmaktır.
- Ayarlar `coloriser17` adlı `SharedPreferences` grubunda tutulur; kancalar bu grubu LSPosed uzak tercihleri üzerinden okur ve değişiklikleri saniyede bir tazeleyerek canlı uygular.

### Kurulum

1. APK'yı [Releases](https://github.com/tr1ckyv2/coloriser17/releases) sayfasından indir; henüz yayın yoksa aşağıdaki komutla kendin derle.
2. APK'yı cihaza kur ve uygulamayı bir kez aç.
3. LSPosed yöneticisinde **Coloriser 17** modülünü etkinleştir ve kapsam olarak yalnızca **SystemUI** (`com.android.systemui`) seç.
4. Telefonu yeniden başlat veya SystemUI'yi yeniden başlat.
5. Ayarlardan istemediğin özellikleri kapat. Çoğu değişiklik anında görünür; gizlenen görünümler, tümünü temizle düğmesi, tüm köşe ayarları (döşemeler, 2x1 kartlar, parlaklık ve ses kaydırıcıları), bulanıklık ve cam tonu ayar kapanınca canlı geri döner.

**Geri dönüş:** Bir ayar SystemUI'yi bozarsa LSPosed yöneticisinden modülü kapat, ana anahtarı kapat veya güvenli modda cihazı açıp modülü devre dışı bırak. Bu proje genç bir modüldür; ilk kurulumdan önce verilerini yedeklemen önerilir.

### Derleme

Gereksinimler: JDK 17+ (JDK 21 veya 25 önerilir), Android SDK Platform 37 (`platforms;android-37.0`) ve Build Tools 36.0.0. Gradle Wrapper 9.3.1 ve Android Gradle Plugin 9.1.0 kullanılır.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Windows'ta:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

APK çıktısı: `app/build/outputs/apk/debug/app-debug.apk`

`local.properties` içine `sdk.dir=<Android SDK yolu>` yazmayı unutma. `app/libs/api-101.0.0.jar` yalnızca derleme sırasında kullanılır (`compileOnly`); çalışma zamanında API'yi LSPosed sağlar.

### Doğrulama durumu

- `v0.1.0`: `:app:assembleDebug`, `:app:lintDebug` (0 sorun) ve 9 JVM birim testi (`IosTextTest`, `BatteryGeometryTest`, `SettingsKeysTest`, `FeatureCatalogTest`) ile doğrulanır. APK'da yalnızca modül sınıfları bulunur; `libxposed` API'si ve Kotlin çalışma zamanı pakete girmez.
- Temel görsel özellikler (durum çubuğu saati, iOS pil, Wi-Fi simgesi, bildirim merkezi cam kartları ve saati, kontrol merkezi köşeleri ve mavi vurgu, 12/24 saat ve gece modu kontrolleri) fiziksel bir ColorOS 17 cihazında doğrulandı.
- Kanca hedefleri, ColorOS 17 üzerinde çalışan açık kaynak modüllerin (aşağıdaki teşekkür listesi) sınıf adlarına ve yöntem imzalarına dayanır.
- ColorOS yapıları cihaz, bölge ve OTA'ya göre değişebilir. Bir özellik etki etmezse LSPosed günlüğünde `Coloriser17` satırlarına bak veya SystemUI'yi yeniden başlat.
- Canlı geri yükleme yolları (gizlenen görünümler, tümünü temizle, köşe yarıçapı: kaydırıcı / döşeme / 2x1 kart, bulanıklık ve cam tonu) kodda `ON-DEVICE CHECK` ile işaretlendi; cihaz üzerinde henüz doğrulanmadı.
- Android 17 (API 37) SDK stub'larına (`platforms;android-37.0`) karşı derlenir; kanca hedefleri ColorOS 17 referans kaynaklarındaki sınıf, yöntem ve alan imzalarıyla karşılaştırıldı.

### Yol haritası

- Durum çubuğu için iOS bildirim noktaları ve daha fazla ayrıntı.
- Fluid Cloud / kamera çentiği için Dynamic Island görünümü ve kapsül efektleri.
- Yuvarlatılmış bildirim kartları ve iOS tarzı bildirim üst bilgileri.
- Son uygulamalar (recents) kartları, ses paneli ve güç menüsü düzenlemeleri.
- Kilit ekranı saat boyutu, tarih biçimi ve duvar kağıdı bulanıklığı.
- Her ayar için canlı önizleme ve SystemUI yeniden başlatma düğmesi.

### Proje yapısı

| Yol | İçerik |
| --- | --- |
| `app/src/main/java/dev/coloriser17/ColoriserModule.java` | libxposed API 101 giriş noktası, SystemUI kapsamı. |
| `app/src/main/java/dev/coloriser17/hooks/` | Durum çubuğu, pil, kontroller, bildirim ve gezinme kancaları. |
| `app/src/main/java/dev/coloriser17/xposed/` | Kanca geri çağrısı, yansıma yardımcıları ve SystemUI bağlamı. |
| `app/src/main/java/dev/coloriser17/ui/MainActivity.java` | iOS tarzı ayarlar ekranı ve dil seçici. |
| `app/src/main/java/dev/coloriser17/IosText.java`, `BatteryGeometry.java` | Birim testli saf yardımcılar. |
| `app/src/main/res/values*/strings.xml` | Arayüz metinleri: İngilizce (varsayılan), Basitleştirilmiş Çince (`zh-rCN`), Rusça (`ru`) ve Türkçe (`tr`). |
| `app/src/main/resources/META-INF/xposed/` | `module.prop`, `java_init.list`, `scope.list`. |

### Teşekkürler

ColorOS 17 SystemUI sınıf adları ve kanca yaklaşımları için incelenen açık kaynak projeler: [rikumi/coloros-mod](https://github.com/rikumi/coloros-mod) (GPL-3.0), [SANWU5/c17-statusbar](https://github.com/SANWU5/c17-statusbar) (GPL-3.0), [suqi8/OShin](https://github.com/suqi8/OShin) (AGPL-3.0), [MiToverG422/ONextBox](https://github.com/MiToverG422/ONextBox) (GPL-3.0), [DHD2280/Oxygen-Customizer](https://github.com/DHD2280/Oxygen-Customizer) (GPL-3.0), [MuYuanXing/FrostShade](https://github.com/MuYuanXing/FrostShade) (MPL-2.0), [Luckyumimi/Color-lyric](https://github.com/Luckyumimi/Color-lyric), [luckyzyx/LuckyTool](https://github.com/luckyzyx/LuckyTool) (GPL-3.0), [Zechariah0825/LuckyTool-Reborn](https://github.com/Zechariah0825/LuckyTool-Reborn) (GPL-3.0) ve [thesajidalam/coloroslab](https://github.com/thesajidalam/coloroslab) (MIT). Ayrıntılar için [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Lisans

Coloriser 17, [AGPL-3.0](LICENSE) lisansı altında yayımlanır. Üçüncü taraf bileşenlerin kendi lisansları saklıdır.
