# PROGRESS — aktif ve sıradaki işler
> Format: `- [ ] @ajan · F<faz>-<no>. iş · (bekler: F1-2, …)`. Biten iş buradan silinir ve DONE.md'ye tek satır yazılır.

## Kalıcı teknik kurallar
- adb: `C:/Android/Sdk/platform-tools/adb.exe` (Git Bash'te `MSYS_NO_PATHCONV=1`); Linux'ta `adb` (`/usr/bin/adb`). Test cihazı Redmi K20 Pro / Android 16, 3 tuşlu gezinme: alt ~130 px gezinme çubuğu.
- Bulgu numaraları (B1–B27) 2026-11-26 QA raporundan; ayrıntı DONE/commit geçmişinde.
- Paralel çalışmada yeni metinler ajana ait ayrı kaynak dosyasına eklenir (`values/strings_<alan>.xml` + `values-tr/strings_<alan>.xml`); `strings.xml`'e yalnızca @content dokunur.

## Faz 3 — Yayın sonrası (0.6.1)
- [ ] @ana-denetleyici · F3-1. Play incelemesi sonucu takip: 0.6.2 (code 8) 2026-11-30'da %100 incelemeye gönderildi (Yayın özeti; red/uyarı gelirse çözüm)
- [ ] @ana-denetleyici · F3-2. 0.6.2 yayından 2–3 gün sonra Android vitals (S24 Ultra/Android 17 yorumundaki "ekran düşüyor" şikâyetinin raporda görünüp görünmediği dahil), (çökme/ANR artık raporlanıyor) ve lansman öncesi rapor (erişilebilirlik) kontrolü
- [ ] @ana-denetleyici · F3-3b. Reklam/ücretli özellik planı — kullanıcı kararıyla sonraya bırakıldı (2026-12-01); başlarken INTERNET izni, gizlilik metni ve Play veri güvenliği formu birlikte güncellenecek
- [ ] @android-dev · F3-3c. İzleme: edge-to-edge Play önerisi kullanıcı kararıyla olduğu gibi bırakıldı (2026-12-01, KNOWN_ISSUES). activity 1.14.0-alpha03 da aynı çağrıları yapıyor; kararlı activity/Material sürümleri bu çağrıları bırakınca yükselt ve Play önerisini yeniden kontrol et

## Faz 4 — Sonraki sürüm (0.6.2)
- [ ] @devops · F4-7. 0.0.9 (code 9) yayını: imzalı AAB hazır (app/build/outputs/bundle/release/app-release.aab), duman testi geçti; Play'e yükleme kullanıcı onayı bekliyor, sonra %100 yayın ve 2–3 gün sonra vitals

## Faz 5 — Mağaza ve kalite (2026-12-01 envanterinden)
- [ ] @ana-denetleyici · F5-1. Mağaza sayfası yenileme: TR/EN metin, 8'er ekran görüntüsü ve öne çıkan görsel 2026-12-01'de Play'de incelemeye gönderildi (9 değişiklik; ikon zaten yeni logo). Kalan: inceleme sonucu takip; kullanıcı videoları (`store/_work/out/{tr,en}/promo_*.mp4`) YouTube'a yükleyince bağlantıyı TR/EN mağaza girişine ekle ve yeniden gönder
- [ ] @android-dev · F5-2. Sıkıştır'da Düşük/Orta/Yüksek seviye hiçbir şeyi değiştirmiyor: compressPdf `quality`'yi yok sayıyor, yalnızca kayıpsız akış sıkıştırması yapıyor (PdfToolsRepositoryImpl.compressPdf). Ya görüntü küçültme/yeniden sıkıştırma ile seviyeleri gerçek yap ya da seçimi arayüzden kaldır
- [ ] @content · F5-3. Lisans uyumu: Açık Kaynak Lisansları listesinde iText 9.6.0 (AGPL), Coil ve Reorderable yok; listeye ekle ve AGPL/GPLv3 uyumunu AGENTS.md "License & Compliance"e göre kontrol et
- [ ] @content · F5-4. Uygulama içi metin düzeltmeleri: arama ipucu "klasör adıyla ara" yanlış (arama yalnızca dosya adında); onboarding'deki "reklamsız" ifadesi ileride reklam planıyla çelişir
- [ ] @android-dev · F5-5. Ulaşılamayan kod: tam ekran (ToggleFullScreen), okuyucu ayar paneli (ShowSettingsPanel), "Son açılanları temizle", görsel sıralama (ImageToPdf moveImage), açıklama/vurgulama (AnnotationDao) — ya arayüze bağla ya da kaldır
- [ ] @content · F5-6. Almanca arayüz (müşteri isteği 2026-12-01; kullanıcı: acil değil). Ayarlar > Dil listesine eklenir; values-de tüm anahtarlarla, Play listesi de Almanca olabilir
