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
- [ ] @ana-denetleyici · F4-8. 0.1.0 (code 10) yayında (2026-12-01 23:10). Kalan: 2026-12-04 civarı Android vitals kontrolü (çökme/ANR)
- [ ] @ana-denetleyici · F4-9. 0.1.1 (code 11) yayında (2026-12-02 11:00). Kalan: 2026-12-05 civarı Android vitals kontrolü (çökme/ANR)
- [ ] @ana-denetleyici · F4-10. 0.1.2 (code 12; F5-12 Görsellerden PDF sıkıştırma) hazır: app/build/outputs/bundle/release/app-release.aab (imza 7082…6b04). Kalan: kullanıcı AAB'yi yükler → 7 dilde sürüm notu, üretim %100, incelemeye gönderim, onay takibi

## Faz 5 — Mağaza ve kalite (2026-12-01 envanterinden)
- [ ] @ana-denetleyici · F5-3b. Lisans metinleri: uygulama lisans adı + bağlantı gösteriyor, metin göstermiyor; BSD/MIT/EDL/Liberation koşulları ikili dağıtımda bildirim + metin istiyor, `packaging` META-INF/LICENSE.md'yi atıyor, PDF.js lisans dosyaları assets'te yok. Gömülü üçüncü taraf bildirim metni eklensin mi + Foxit font lisansı ve GPL/AGPL birleşimi insan incelemesi (AGENTS.md "verification required") — kullanıcı kararı
- [ ] @android-dev · F5-7. Not/vurgulama özelliği (karar 2026-12-01: annotations tablosu kalır, şimdilik özellik yok); ileride PDF.js'in vurgulama/çizim düzenleyicisi temel alınarak tasarlanacak
- [ ] @content · F5-10. Yeni 4 dilin (uygulama + mağaza) ana dili konuşan biri tarafından gözden geçirilmesi (özellikle DE başlık "PDFs bearbeiten"); store/_work/gen_docs.py Hintçe örnek PDF'in metin katmanında NUL karakter var (yalnızca örnek dosya)
- [ ] @android-dev · F5-11. Büyük taranmış PDF'te sayfa geç çiziliyor (müşteri, Kuran 606 sayfa, 2026-12-02 videosu: sayfa başı 3–8+ sn; rakip uygulama <1 sn). Redmi K20 Pro ölçümü: JPEG görselli sayfa ~0,15 sn, JPEG2000 (JPX) görselli sayfa 1,5–1,75 sn (PDF.js openjpeg WASM, tam çözünürlük, tek worker sırayla); JPX yarım çözünürlük 0,8–0,9 sn (yakınlaştırmada bulanık). 2026-12-02 müşteri yanıtı: görseller JPEG, PDF bizim Görsellerden PDF aracıyla yapılmış (sayfa başı ~3,8 MB), telefon Samsung S24 Ultra / Android 17 → JPX nedeni geçersiz, yavaşlık başka yerde; kullanıcı kararıyla hız ayrıca test edilecek (benzer boyutta JPEG'li 600 sayfalık qa PDF ile)
- [ ] @ana-denetleyici · F5-13. Harici USB/SSD desteği (müşteri isteği, 2026-12-02): Android USB diskleri uygulamalara yol olarak göstermiyor, yalnızca SAF klasör izniyle (kitaplık, okuyucu, araçlar uyarlanmalı; birkaç günlük iş). Ayrıca yolu olmayan content URI ile açılan PDF önbelleğe tamamen kopyalanıyor (util/FileOperations.kt) — 2,3 GB'ta çok yavaş. Yapılıp yapılmayacağı kullanıcı kararı
