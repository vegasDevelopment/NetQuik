# Netlify Uyumluluk (Android Studio projesi, web app)

Arayüzün tamamı **`app/src/main/assets/index.html`** dosyasındadır (Netlify tasarım sistemi:
Obsidian Monochrome, cam kartlar, DM Sans, Lucide ikonları, koyu/açık tema). Android uygulaması
bu sayfayı WebView içinde açar ve telefondaki gerçek verileri `window.NetlifyNative` köprüsüyle verir.

## Kurulum
1. Android Studio > **Open** > `NetlifyFit` klasörü; Gradle senkronizasyonunu bekle (JDK 17).
2. DM Sans fontunu `app/src/main/assets/fonts/dm_sans.ttf` olarak ekle (yoksa sistem fontu kullanılır).
3. Telefonu bağla ve **Run** de.

## Web arayüzünü geliştirme
`index.html` dosyasını Android Studio'da düzenle, yeniden çalıştır. Aynı dosyayı tarayıcıda açarsan
köprü olmadığı için **demo modu** çalışır (örnek veriyle tasarımı görürsün).

## Köprü (index.html'in kullandığı)
- `NetlifyNative.isDark()` : koyu tema mı
- `NetlifyNative.getDevice()` : telefon bilgisi JSON'u
- `NetlifyNative.requestScan()` : tarama başlatır; bitince `window.__netlifyOnScan(json)` çağrılır
- Geri tuşu: sayfadaki `window.__netlifyBack()` önce açık sheet'i kapatır

## Dosyalar
- `assets/index.html` : tüm arayüz
- `assets/known_apps.json` : bilinen oyunların tahmini ihtiyaç değerleri (düzenlenebilir)
- `data/` : telefon ve uygulama tarama, karar motoru (`Compat.kt`), JSON çıktısı (`ScanJson.kt`)
- `.github/workflows/android.yml` : GitHub'da debug APK derler (Artifacts > NetlifyFit-debug-apk)

## Notlar
- Sonuçlar tahmindir, gerçek benchmark değildir; oyunların sonradan indirdiği veri boyuta dahil değildir.
- Uygulamada INTERNET izni yoktur; sayfa yalnızca paketlenmiş dosyaları yükler.
- Uygulama listesi `<queries>` ile alınır, `QUERY_ALL_PACKAGES` gerekmez.
