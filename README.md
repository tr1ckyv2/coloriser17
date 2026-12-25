<p align="center">
  <img src="docs/logo.png" alt="Coloriser 17 logo" width="140">
</p>

<h1 align="center">Coloriser 17</h1>

---

<p align="center"><b>面向 ColorOS 17 的系统界面 iOS 化 Xposed 模块</b></p>

<p align="center">从状态栏、控制中心、通知中心到锁屏和手势条，全部为 ColorOS 17 打造；所有功能默认关闭、按需开启，只改外观，不改 ColorOS 原有行为。</p>

<p align="center"><b>简体中文</b> | <a href="#english">English</a> | <a href="#türkçe">Türkçe</a></p>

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

---

## English

<p align="center"><b>An LSPosed module that gives the ColorOS 17 system interface an iOS look</b></p>

<p align="center">Status bar, control center, notification center, lock screen and gesture bar, built for ColorOS 17. Every feature is off by default and turns on when you choose; only the look changes, ColorOS behavior stays.</p>

<p align="center"><a href="#coloriser-17">简体中文</a> | <b>English</b> | <a href="#türkçe">Türkçe</a></p>

Coloriser 17 connects to the **ColorOS 17** `com.android.systemui` process on OPPO / OnePlus / realme devices with [libxposed API 101](https://github.com/libxposed/api). The settings app has an iOS-style glass UI in English, Simplified Chinese, Russian and Turkish.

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

---

## Türkçe

<p align="center"><b>ColorOS 17 sistem arayüzüne iOS görünümü veren bir LSPosed modülü</b></p>

<p align="center">Durum çubuğu, kontrol merkezi, bildirim merkezi, kilit ekranı ve hareket çubuğu; hepsi ColorOS 17 için. Özellikler varsayılan olarak kapalıdır ve istediğinde açılır; yalnızca görünüm değişir, ColorOS davranışı korunur.</p>

<p align="center"><a href="#coloriser-17">简体中文</a> | <a href="#english">English</a> | <b>Türkçe</b></p>

Coloriser 17, OPPO / OnePlus / realme cihazlardaki **ColorOS 17** `com.android.systemui` sürecine [libxposed API 101](https://github.com/libxposed/api) ile bağlanır. ColorOS davranışını korur, yalnızca görünümü değiştirir. Ayarlar uygulaması cam efektli iOS arayüzüne ve English, 简体中文, Русский, Türkçe dillerine sahiptir.

> Bu proje Apple, OPPO, OnePlus veya realme ile ilişkili değildir. Apple, iOS, OPPO, OnePlus, realme ve ColorOS ilgili şirketlerin ticari markalarıdır.

## Özellikler (v1.0.0)

### Durum çubuğu
- **iOS 27 yerleşik simgeleri**: Wi-Fi, mobil sinyal, pil ve şarj şimşeği.
- **iOS saat biçimi**: `09:41 → 9:41`, daha kalın yazıyla.
- **Büyük 4G / 5G etiketi**: Apple yazı tipi ve isteğe bağlı özel kalınlık; küçük ağ yazısını ve veri oklarını gizler.
- **Pil**: pil içinde şimşek, Apple yazı tipi ve özel kalınlık.
- **Wi-Fi**: VPN anahtar rozetini Wi-Fi simgesine birleştirir.
- **Sinyal düzeni**: Wi-Fi, VPN ve büyük ağ etiketiyle tek sıra sinyal; Fluid Cloud çakışmasını önler.
- **Gizle**: operatör adı, ağ hızı ve soldaki uygulama bildirim simgeleri.
- **Bildirim simgesi oranı** saat boyutunu izler (%70–130).

### Saat ve simgeler
- **Saat yanı simgeleri**: Rahatsız etmeyin ayı, sessiz, titreşim, alarm, kulaklık, NFC ve Bluetooth. Aynı anda biri görünür.
- **iOS tarzı simgeler** ve **yumuşak geçiş animasyonu**.
- **Otomatik konum**: boş yer varsa saatin yanında konumu gösterir ve soldaki yinelenen simgeyi gizler.
- **Odak modu eşlemesi**: Uyku, Sürüş ve Oyun modlarını izler; zamanlanmış Rahatsız Etmeyin ayı gösterir.
- **Boşta simgesi**: kalp, yıldız, kişi, iş, uyku, sürüş, oyun veya uçak.
- **Renkli kapsüller**: kayıtta kırmızı, aramada yeşil, gezinmede mavi.

### Kontrol merkezi
- **Yuvarlak döşemeler ve kaydırıcılar**: döşemeler, 2x1 kartlar, parlaklık ve ses kaydırıcıları için 28dp köşe.
- **iOS mavi vurgu**: etkin döşemeler `#0A84FF` renginde.
- **Buzlu cam bulanıklığı**: bildirim paneli ve kontrol merkezi arka planı için.
- **Koyu buzlu cam** (deneysel, varsayılan kapalı).
- Kapatıldığında dördü de anında eski görünüme döner.

### Bildirimler ve kilit ekranı
- **iOS 27 bildirim merkezi**: parlak yuvarlak Liquid Glass kartlar, ortalanmış tarih ve saat, gizli ayarlar düğmesi ve açma okları; liste kaydırılırken panel kapanmaz, sona gelince kolayca kapanır.
- **Yuvarlak tümünü temizle düğmesi**.
- **Kilit ekranı ve ekran açıkken bildirimleri yukarı al**: alt boşluk ayarlanabilir (24–480dp).
- **iOS kilit saati**: kalın ve sıkı yazı tipi.

### Gezinme ve düzen
- **Tam ekran hareket çubuğu**: uzunluk (40–200dp) ve alt boşluk (0–12dp) ayarlanabilir; geniş, ortalanmış ana çubuk.
- **Düzen kaydırıcıları**: saat boyutu, kalınlığı ve boşlukları; genel simge boyutu; sinyal, 4G/5G, Wi-Fi ve pil için ayrı boyutlar; simge aralıkları ve boşlukları; 4G/5G ve pil yazı kalınlığı.

### Ayarlar uygulaması
- **Cam arayüz**: mavi-beyaz ve siyah-beyaz tema, canlı durum çubuğu önizlemesi, dil seçici (sistem varsayılanı, English, 简体中文, Русский, Türkçe).
- **Modül sayfaları**: Düzen, Simgeler, Hakkında. Hakkında sayfasından başlatıcı simgesi gizlenebilir; simge gizliyken modül ayarlarına LSPosed yöneticisinden ulaşılır.
- **Tanılama**: tek dokunuşla uyum raporu, yerel TXT ve ZIP dışa aktarma, kopyalama ve temizleme; SystemUI'yi yeniden başlatma; açılış koruması ve kanca yüklenmezse duraklatma uyarısı.
- **Güncelleme denetimi**: [GitHub Releases](https://github.com/tr1ckyv2/coloriser17/releases).
- **Telegram kanalı**: [t.me/tr1ckyscrappylab](https://t.me/tr1ckyscrappylab).

## Kurulum

1. APK'yı [Releases](https://github.com/tr1ckyv2/coloriser17/releases) sayfasından indir veya kaynaktan derle.
2. Kur ve uygulamayı bir kez aç.
3. LSPosed'de **Coloriser 17** modülünü aç ve kapsam olarak yalnızca **SystemUI** (`com.android.systemui`) seç.
4. Telefonu yeniden başlat veya SystemUI'yi yeniden başlat.
5. Özellikleri uygulamadan aç veya kapat. Çoğu değişiklik anında uygulanır; hareket çubuğu ve bazı saat değişiklikleri SystemUI yeniden başlatması ister.

**Geri alma:** Modülü LSPosed'de kapat, ana anahtarı kapat veya güvenli modu kullan. Bir özellik ROM'unda çalışmazsa LSPosed günlüğündeki `Coloriser17` satırlarına bak veya uygulamadaki Tanılama'yı kullan.

## Derleme

JDK 17+ (JDK 21 önerilir), Android SDK Platform 37 ve Build Tools 36.0.0 gerekir. Gradle Wrapper ve Android Gradle Plugin dahildir.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

APK çıktısı: `app/build/outputs/apk/debug/app-debug.apk`. `local.properties` içine `sdk.dir=<Android SDK yolu>` yaz. `app/libs/api-101.0.0.jar` yalnızca derleme içindir (`compileOnly`); API'yi çalışma anında LSPosed sağlar.

## Diğer projelerim

- [Kagami-mount-lab](https://github.com/tr1ckyv2/Kagami-mount-lab) — Kasumi Next, OverlayFS ve Magic Mount ile modül başına bağlama yapan bir KernelSU üst modülü. Sistem gerektirmeyen reklam engelleme, yerel modül tanılama ve çevrimdışı WebUI ekler.
- [trizygisk](https://github.com/tr1ckyv2/trizygisk) — Yakında çıkacak. `task_work` enjeksiyonuna dayalı bir Zygisk modülü.

## Teşekkürler ve lisans

ColorOS 17 kanca araştırması ve üçüncü taraf teşekkürleri [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) dosyasındadır. Coloriser 17, [AGPL-3.0](LICENSE) lisansı altında yayımlanır; üçüncü taraf bileşenler kendi lisanslarını korur.
