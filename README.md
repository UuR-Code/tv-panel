# TvPanel

Android TV'leri yerel ağ üzerinden yönetmek için iki küçük araç: bir **Android telefon uygulaması** ve tek dosyalık bir **Windows paneli**. Android uygulaması telefonun diline göre Türkçe ya da İngilizce açılır; Windows paneli Türkçedir.

*TvPanel is a remote and maintenance tool for Android TV (Android app + single-file Windows panel). The app is in English or Turkish, following the phone language; the Windows panel is in Turkish.*

**[APK'yı indir](../../releases/latest)**

<img src="docs/ekranlar/kumanda.png" alt="Kumanda ekranı" width="300">

## Android uygulaması

İki bağlantı yolu vardır:

| | ADB | Kodla eşleştirme |
|---|---|---|
| TV'de gereken ayar | Ağ üzerinden hata ayıklama açık | Yok |
| Kumanda, yazı ve link gönderme | ✓ | ✓ |
| Uygulama listesi, paket kapatma, araçlar | ✓ | ✗ |
| Yazıda Türkçe karakter | ✗ | ✓ |

- **Bağlantı:** ağda TV arama, kayıtlı TV'ler, markaya göre "ADB nasıl açılır?" rehberi
- **Kumanda:** gruplanmış tuşlar, dokunmatik alan, sık kullanılan uygulamalar, telefonun ses tuşlarıyla TV sesi
- **Sesli komut** (Kumanda sekmesi): "sesi aç", "kanal 24", "sonraki kanal", "YouTube aç" gibi; telefonun konuşma tanımasını kullanır, Türkçe ve İngilizce
- **Uygulama:** TV'deki uygulamaları listeleme ve açma
- **Paketler:** gereksiz sistem uygulamalarını kapatma ve geri açma
- **Araçlar:** TV bilgisi, ekran görüntüsü, boş alan, önbellek temizleme, APK kurma, yeniden başlatma
- Başka uygulamadan "Paylaş" ile TV'ye link gönderme
- Yeni sürüm çıkınca bildirim (açılışta GitHub'daki son sürüme bakar; başka bilgi göndermez)

Gereken: Android 8.0 veya üzeri telefon; TV ile aynı ağ.

### Kurulum

> `v0.1` kuruluysa önce onu silin: imza anahtarı değiştiği için üzerine kurulamaz.

1. [Releases](../../releases/latest) sayfasından `TvPanel.apk` dosyasını indirip telefona kurun (bilinmeyen kaynaklara izin vermeniz istenir).
2. TV açıkken **Bağlantı → TV ara** ile TV'nizi seçin.
3. ADB kapalıysa **Kodla eşleştir**'i seçip TV ekranındaki kodu girin.

## Windows paneli

`TvPanel/TvPanel.bat` dosyasını indirip çift tıklayın. Kurulum gerektirmez; gereken Android platform-tools'u ilk çalıştırmada Google'ın sunucusundan indirir ve yanındaki `data` klasörüne koyar. ADB gerektirir.

Sekmeler: Bilgi, Paketler, Hazır ayarlar, Ana ekran ve uygulamalar, Araçlar ve kumanda. Ana ekran değiştirmek için isterseniz [LtvLauncher](https://github.com/leanbitlab-org/LtvLauncher) indirip TV'ye kurabilir.

## ADB'yi açma (genel)

1. TV'de **Ayarlar → Hakkında → Yapı numarası** üzerine 7 kez basın.
2. **Geliştirici seçenekleri** içinden **USB / ağ üzerinden hata ayıklama**'yı açın.
3. İlk bağlantıda TV ekranında çıkan izin penceresini onaylayın.

Menü adları markaya göre değişir; bazı cihazlarda ağ üzerinden hata ayıklama hiç bulunmaz.

## Uyarılar

- Paket kapatmak TV'nin bazı özelliklerini bozabilir. Paketler silinmez, kapatılır ve geri açılabilir; yine de sorumluluk size aittir.
- Varsayılan ana ekranı, yerine geçecek bir ana ekran çalışmadan kapatmayın.
- ADB açık bir TV'ye aynı ağdaki başka cihazlar da bağlanmayı deneyebilir. İşiniz bitince kapatabilirsiniz.
- "Sony BRAVIA 2015 temizliği" listesi yalnızca KDL-50W807C (Android 7.0) için hazırlandı: [liste](docs/sony-bravia-disable-list.md).
- Kodla eşleştirme resmi olarak belgelenmemiş Android TV Remote protokolünü kullanır; her cihazda çalışacağı garanti değildir.

## Derleme

JDK 17, Android SDK 34 ve Gradle 8.9 ile:

```
gradle -p android assembleDebug
```

`JAVA_HOME` ve `ANDROID_HOME` tanımlı olmalıdır. APK `android/app/build/outputs/apk/debug/` altında oluşur. `android/derle.bat`, bu araçları proje kökündeki `araclar/` klasöründe arayan bir kısayoldur; bu klasör depoda yoktur.

## Yararlanılan projeler

- [dadb](https://github.com/mobile-dev-inc/dadb): Kotlin ADB istemcisi
- [androidtvremote2](https://github.com/tronikos/androidtvremote2): Android TV Remote protokolü için başvuru kaynağı
- [Clean Your TV](https://github.com/Gathin23/cleanyourtv): TV temizleme fikri ve örnek paket listeleri (Windows paneli bunları okuyabilir)
- [LtvLauncher](https://github.com/leanbitlab-org/LtvLauncher): alternatif ana ekran

## Lisans

[MIT](LICENSE)
