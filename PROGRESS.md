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
- [ ] @qa-tester · F4-5. Sonraki sürüm duman testinde Sayfa No "Sayfa X" / "X / Y" çıktısının TR cihazda Türkçe basıldığını doğrula (kod 2026-11-30'da düzeltildi)
- [ ] @devops · F4-6. Sonraki yayında sürüm adını koddan hesapla (`build.gradle.kts`: versionName = kod/100.(kod/10)%10.kod%10); code 9 → 0.0.9, CHANGELOG başlığı ve Play sürüm adı "9 (0.0.9)" (karar 2026-12-01)
- [ ] @devops · F4-7. 0.0.9 (code 9) yayını: büyük PDF parça parça okuma (0e06dec) + Görsellerden PDF (84a2908) + Unreleased'daki yer imi/sayfa no düzeltmeleri; duman testi (F4-5 dahil), imzalı AAB, Play'e yükleme kullanıcı onayıyla · (bekler: F4-6)

## Faz 5 — Mağaza ve kalite (2026-12-01 envanterinden)
- [ ] @ana-denetleyici · F5-1. Mağaza sayfası yenileme: metinler, TR/EN 8'er ekran görüntüsü, öne çıkan görsel ve 512 ikon `store/` altında hazır (b9bef6e); tanıtım videoları `store/_work/out/{tr,en}/promo_*.mp4` (YouTube'a kullanıcı yükler, bağlantı Play'e eklenir). Kalan: Play Console'a yükleme (kullanıcı onayıyla), Play'deki uygulama ikonu eskiyse yenisiyle değiştir
- [ ] @android-dev · F5-2. Sıkıştır'da Düşük/Orta/Yüksek seviye hiçbir şeyi değiştirmiyor: compressPdf `quality`'yi yok sayıyor, yalnızca kayıpsız akış sıkıştırması yapıyor (PdfToolsRepositoryImpl.compressPdf). Ya görüntü küçültme/yeniden sıkıştırma ile seviyeleri gerçek yap ya da seçimi arayüzden kaldır
- [ ] @content · F5-3. Lisans uyumu: Açık Kaynak Lisansları listesinde iText 9.6.0 (AGPL), Coil ve Reorderable yok; listeye ekle ve AGPL/GPLv3 uyumunu AGENTS.md "License & Compliance"e göre kontrol et
- [ ] @content · F5-4. Uygulama içi metin düzeltmeleri: arama ipucu "klasör adıyla ara" yanlış (arama yalnızca dosya adında); onboarding'deki "reklamsız" ifadesi ileride reklam planıyla çelişir
- [ ] @android-dev · F5-5. Ulaşılamayan kod: tam ekran (ToggleFullScreen), okuyucu ayar paneli (ShowSettingsPanel), "Son açılanları temizle", görsel sıralama (ImageToPdf moveImage), açıklama/vurgulama (AnnotationDao) — ya arayüze bağla ya da kaldır
- [ ] @content · F5-6. Almanca arayüz (müşteri isteği 2026-12-01; kullanıcı: acil değil). Ayarlar > Dil listesine eklenir; values-de tüm anahtarlarla, Play listesi de Almanca olabilir
