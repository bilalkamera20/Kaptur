# KAPTUR Kokpit — Tam Paket (v3 Canlı Sürüm)

**Renault Captur 2024 E-Tech Esprit Alpine** (Flame Red gövde + Diamond Black tavan)
için hazırlanmış Android Auto / Android Automotive kokpit teması paketi.

## İçindekiler

| Dosya / Klasör | Açıklama |
|---|---|
| `kaptur_kokpit_v3.html` | Canlı tema v3 (tarayıcıda açıp test edebilirsiniz) |
| `app/src/main/assets/kaptur_kokpit.html` | Uygulamanın WebView içinde çalıştırdığı aynı tema |
| `app/src/main/res/values/colors.xml` | 7 temanın renk paleti (ARGB) |
| `app/src/main/res/values/themes.xml` | Material 3 tema tanımları (`Theme.Kaptur.*`) |
| `app/src/main/res/values/strings.xml`, `dimens.xml` | Metinler ve ölçüler |
| `app/src/main/res/drawable/` | Kart, buton, bayrak şeridi ve ikonlar (vector) |
| `app/src/main/res/layout/activity_main.xml` | WebView ana ekran |
| `app/src/main/res/layout/layout_cockpit_native.xml` | Yerel (native) kart düzeni örneği |
| `app/src/main/java/com/kaptur/cockpit/MainActivity.kt` | Tam ekran WebView + izinler + dosya seçici + köprü |
| `app/src/main/java/com/kaptur/cockpit/KapturTheme.kt` | Tema yöneticisi (kalıcı seçim) |
| `app/src/main/java/com/kaptur/cockpit/ObdManager.kt` | **OBD-II (ELM327 Bluetooth) köprüsü** |
| `app/build.gradle.kts`, `settings.gradle.kts` | Gradle proje ayarları |
| `docs/RENK_PALETI.md` | Renk tablosu |

## Temadaki kartlar (1. temanın tamamı korunmuştur)

Medya Gösterim Alanı · Navigasyon · TV · Radyo · YouTube · YouTube Müzik ·
IPTV · Medya · Hava • Denizli · Namaz Vakitleri

Sol menü: Ana Menü, Radyo, TV, Navigasyon, Medya, Ayarlar, mikrofon, güç.

## v3 — Canlı Özellikler

- **GPS hızı:** "GPS Hızı" butonu ile `navigator.geolocation.watchPosition`
  (Android'de uygulama açılışta konum izni ister; WebView onayı otomatik verilir).
- **Canlı hava durumu:** Open-Meteo (anahtarsız) — şehir arama + anlık sıcaklık/durum.
- **Canlı namaz vakitleri:** Aladhan API (şehir + tarih) — internet yoksa yedek değerler.
- **TV:** HLS.js ile canlı yayın listesi (örnek TRT kanalları; bazı yayınlar ağa göre değişebilir). TV/IPTV listesinde kanal seçilince görüntü liste ekranındaki oynatıcıda da görünür; liste kapatılınca yayın ana sayfa Medya alanında sürer.
- **IPTV:** Kendi M3U listenizin URL'sini girip kanal listesini içe aktarma.
- **YouTube / YouTube Music:** Gömülü oynatıcılar.
- **Medya:** Cihazdan video/ses dosyası seçip oynatma (Android dosya seçici köprüsü dahil).
- **Radyo listesi:** Kokpit/WebView’de istasyon seçilince liste ekranında frekans, animasyonlu ses görselleştiricisi ve ses kontrolleri görünür; kapatılınca radyo arkada çalmaya devam eder.
- **Android Auto / araç ekranı:** Radyo sekmesi [Radio Browser Türkiye M3U](https://all.api.radio-browser.info/m3u/stations/search?countrycode=TR&order=votes&reverse=true&hidebroken=true&limit=950) kaynağını; TV sekmesi [Mola TV M3U](https://raw.githubusercontent.com/vavvmola/tv/refs/heads/main/mola.m3u) kaynağını kullanır. Uzun listeler araç ekranında sayfa/kategori olarak gösterilir; ses odağı Media3 oturumuna verilir, PLS/M3U radyo akışları çözümlenir. TV görüntüsü Android Auto’da gösterilmez, desteklenen kanalların sesi çalar.
- **Sesli asistan:** Web Speech API (Türkçe) + hazır komut butonları (cihaz desteklemezse butonlar çalışır).
- **Ana sayfa fotoğrafı:** Ayarlar → "Ana Sayfa Fotoğrafı"ndan sevdiğiniz bir resmi (aile, arabanız…) seçin; ana sayfa Medya alanında sol sütunun tamamında, yumuşak kenar geçişli (filigran) ve yuvarlatılmış geniş bir alanda görünür; radyo çalarken fotoğraf ön plana çıkar. Fotoğraf cihazda saklanır, "Fotoğraf Yazısı" ile altına yazı eklenebilir, anahtardan göster/gizle yapılır, "Kaldır" ile silinir. TV açıkken kart gizlenir.
- **Ayarlar:** Tema, MULTI-SENSE modu, görünüm (Otomatik/Yatay/Dikey — Otomatik ekranın en-boy oranına göre seçer), şehir, GPS, ambiyans, açılış ekranı — `localStorage` ile kalıcı.
- **OLED bekleme:** Saat modu + güç butonu ile ekran uyku.
- **APK XML:** "APK XML" butonundan `kaptur_colors.xml` indirme / panoya kopyalama.
- **OBD-II:** ELM327 Bluetooth adaptörü bağlıysa gerçek hız, devir (RPM), hararet,
  motor yükü, gaz, emme basıncı okunur (`ObdManager.kt`). Adaptör yoksa arayüz
  "OBD bağlı değil — simülasyon" der; simülasyon ve gerçek veri karıştırılmaz.

> İnternet gereksinimi: Hava durumu, namaz vakitleri, TV/IPTV/YouTube için internet
> gerekir. İnternet yokken arayüz, GPS ve yerel medya yine çalışır; canlı servisler
> hata mesajıyla sınırlanır, namaz kartında yedek değerler gösterilir.

## Captur'a özel özellikler

- **Alpine Kırmızı** varsayılan tema + Alpine "A" logosu + mavi-beyaz-kırmızı bayrak şeridi
- **MULTI-SENSE** sürüş modları: ECO / CONFORT / SPORT / PERSO (hızlanma tepkisi ve azami demo hızı değişir)
- Hibrit sensörler: MULTI-SENSE, vites, menzil, tüketim (lt/100 km), hibrit batarya %
- F1 vites ışığı (165 km/s'de yanmaya başlar, Captur azami hızı 180 km/s'ye göre ayarlı)
- 10.4" dikey OpenR Link ekranı için "Dikey 10.4″ (Captur Ekranı)" görünümü
- Kontak açılış animasyonu, sesli asistan küresi, OLED saat bekleme modu, ön cam HUD çipi, canlı pusula
- 7 ambiyans teması: Alpine Kırmızı, Bakır Altın, Turkuaz Nitro, Kızıl Sport, Elektrik Mavisi, Neon Mor, Zümrüt

## Android Studio'da kullanma

1. Android Studio'yu açın → **Open** → bu klasörü (`KapturKokpitPaketi`) seçin.
2. Gradle senkronizasyonunu bekleyin (ilk seferde internet gerekir).
3. **Run ▶** ile telefonunuzda / emülatörde çalıştırın.
4. Uygulama Alpine Kırmızı tema ile açılır; HTML içindeki tema butonlarından
   temayı değiştirirseniz seçim kaydedilir ve bir sonraki açılışta aynı tema gelir.

Hazır APK: `app-debug.apk` (bu pakete dahil) — telefona kurup doğrudan deneyebilirsiniz.

### Kendi projenize ekleme

Sadece şu dosyaları kendi projenizin `app/src/main/` altına kopyalayın:

- `res/values/colors.xml`, `res/values/themes.xml`
- `res/drawable/` altındaki `bg_*.xml` ve ikonlar (isteğe bağlı)
- `assets/kaptur_kokpit.html` ve `MainActivity.kt` / `KapturTheme.kt` / `ObdManager.kt` (WebView yolu için)

Manifest'te tema: `android:theme="@style/Theme.Kaptur.Alpine"`

## İzinler

Uygulama açılışta şunları ister: Mikrofon (sesli asistan), Konum (GPS hızı),
Bluetooth (OBD-II). İzin vermezseniz ilgili özellikler sınırlı çalışır; uygulama yine açılır.

## Notlar

- Hız/menzil/batarya/tüketim kartlarındaki değerler **simülasyondur** (demo sürüş).
  Gerçek araç verisi yalnızca ELM327 OBD-II adaptörü bağlandığında gelir.
- Android Auto canlı listeleri uzak M3U kaynaklarından alınır ve ağ yoksa son başarılı indirme yerel önbellekten gösterilir; akış sağlayıcıları adres veya erişim kurallarını değiştirebilir.
- Güvenlik: Sürüş sırasında ekrana bakmayın; sesli asistanı kullanın.
