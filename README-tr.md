<p align="center">
  <img src="docs/logo.png" alt="Coloriser 17 logo" width="140">
</p>

<h1 align="center">Coloriser 17</h1>

---

<p align="center"><b>ColorOS 17 sistem arayüzüne iOS görünümü veren bir LSPosed modülü</b></p>

<p align="center">Durum çubuğu, kontrol merkezi, bildirim merkezi, kilit ekranı ve hareket çubuğu; hepsi ColorOS 17 için. Özellikler varsayılan olarak kapalıdır ve istediğinde açılır; yalnızca görünüm değişir, ColorOS davranışı korunur.</p>

<p align="center"><a href="README.md">English</a> | <a href="README-cn.md">简体中文</a> | <b>Türkçe</b></p>

<p align="center">
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/v/release/tr1ckyv2/coloriser17?style=flat&label=release&color=blue" alt="Latest release"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/releases"><img src="https://img.shields.io/github/downloads/tr1ckyv2/coloriser17/total?style=flat&label=GitHub%20download&color=blue" alt="GitHub downloads"></a>
  <a href="https://github.com/tr1ckyv2/coloriser17/stargazers"><img src="https://img.shields.io/github/stars/tr1ckyv2/coloriser17?style=flat&label=stars&color=yellow" alt="Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blueviolet?style=flat" alt="AGPL-3.0"></a>
  <a href="https://t.me/tr1ckyscrappylab"><img src="https://img.shields.io/badge/Telegram-channel-blue?style=flat&logo=telegram&logoColor=white" alt="Telegram channel"></a>
</p>

## Ekran görüntüleri

<p align="center">
  <img src="docs/screenshots/notification-center.png" alt="iOS 27 notification center" width="280">
  <img src="docs/screenshots/statusbar.png" alt="iOS status bar" width="420">
</p>

## Giriş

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
