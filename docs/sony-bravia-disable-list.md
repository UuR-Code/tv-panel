# Sony BRAVIA 2015 (KDL-50W807C) — kapatma listesi

Android 7.0 (API 24). Hiçbir paket silinmez; `pm disable-user --user 0` ile kapatılır, `pm enable` ile geri açılır.
Önce mevcut paket durumunun yedeğini alın.

## A. Düşük risk (reklam / izleme / ölü uygulama) — önerilen

| Paket | Ne |
|---|---|
| tv.samba.ssm | Samba TV, izleme (ACR) |
| com.qterics.da.product | Veri analitiği |
| com.sony.dtv.sonyselect | Sony Select, öne çıkarılan uygulamalar |
| com.sony.dtv.recommendationservice | Öneri satırları |
| com.sony.dtv.watchtvrecommendation | Öneri |
| com.sony.dtv.woprecommendation | Öneri |
| com.sony.dtv.irbrecommendation | Öneri |
| com.sony.dtv.networkrecommendation | Öneri |
| com.sony.dtv.sonyshelf | Sony rafı |
| com.sony.dtv.shopsettings | Mağaza/demo ayarı |
| com.sony.dtv.demomode | Demo modu |
| com.google.android.feedback | Geri bildirim |
| com.google.android.tv.bugreportsender | Hata raporu |
| com.google.android.partnersetup | Ortak kurulum |
| com.google.android.music | Play Music (kapalı hizmet) |
| com.google.android.videos | Play Filmler |
| com.google.android.play.games | Play Games |
| com.google.android.inputmethod.japanese | Japonca klavye |
| com.opera.sdk.example | Örnek uygulama |

## B. Orta risk — isterseniz

| Paket | Ne |
|---|---|
| com.sony.dtv.da.service | Sony veri analitiği olabilir |
| com.sony.dtv.b2b.* (hotelmode, importexport, noderuntime*, prosettings, rs232csupport, vendorprotocol) | Otel/profesyonel mod |
| com.sony.dtv.youview, com.youview.tv.servicehost | İngiltere YouView |
| com.sony.dtv.hbbtvlauncher | HbbTV (yayın reklamları) |
| com.sony.dtv.osat.album / music / video | Sony medya oynatıcıları |
| com.sony.dtv.customersupport, smarthelp, imanual | Yardım / kılavuz |
| com.amazon.aiv.eu, com.amazon.amazonvideo.livingroom | Prime Video (kullanmıyorsanız) |
| com.google.android.backdrop | Ekran koruyucu (Ambient) |

## C. Dokunulmaz

Netflix, YouTube, Play Store, Google Play Hizmetleri, Chromecast (mediashell),
TV girişleri/tuner (tvinput, tvplayer), ayarlar, ekran yansıtma.

Varsayılan ana ekran (leanbacklauncher) yalnızca yerine başka bir ana ekran kurulu ve çalışıyorsa kapatılmalıdır.
