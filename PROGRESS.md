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
- [ ] @ana-denetleyici · F4-8. 0.1.0 (code 10) + 5 yeni mağaza dili + TR/EN açıklama 2026-12-01 ~22:50'de tek gönderimde incelemeye gönderildi (8 değişiklik). Kalan: onay/red takibi, yayından 2–3 gün sonra Android vitals; yayınlanınca müşteriye "Almanca geldi" yanıtı (TODO-Faruk)

## Faz 5 — Mağaza ve kalite (2026-12-01 envanterinden)
- [ ] @ana-denetleyici · F5-3b. Lisans metinleri: uygulama lisans adı + bağlantı gösteriyor, metin göstermiyor; BSD/MIT/EDL/Liberation koşulları ikili dağıtımda bildirim + metin istiyor, `packaging` META-INF/LICENSE.md'yi atıyor, PDF.js lisans dosyaları assets'te yok. Gömülü üçüncü taraf bildirim metni eklensin mi + Foxit font lisansı ve GPL/AGPL birleşimi insan incelemesi (AGENTS.md "verification required") — kullanıcı kararı
- [ ] @android-dev · F5-7. Not/vurgulama özelliği (karar 2026-12-01: annotations tablosu kalır, şimdilik özellik yok); ileride PDF.js'in vurgulama/çizim düzenleyicisi temel alınarak tasarlanacak
- [ ] @android-dev · F5-8. Dil hatası (0.0.9'dan beri): Android 13+'te telefonun "Uygulama dilleri" ayarından seçilen dil her soğuk açılışta MyApplication'ın kayıtlı tercihi (Sistem) yeniden uygulamasıyla siliniyor; uygulama içi seçici etkilenmiyor. Öneri: API 33+'ta açılışta apply yerine kayıtlı tercihi AppCompatDelegate.getApplicationLocales() ile eşitle
- [ ] @android-dev · F5-9. Alt gezinme (QA B1): DE "Werkzeuge" ve PT "Ferramentas" seçili sekmede FAB altında kısmen kesiliyor, "Einstellungen"/"Configurações" kenara çok yakın; tek satır/ellipsis veya kısa etiket
- [ ] @content · F5-10. Yeni 4 dilin (uygulama + mağaza) ana dili konuşan biri tarafından gözden geçirilmesi (özellikle DE başlık "PDFs bearbeiten"); store/_work/gen_docs.py Hintçe örnek PDF'in metin katmanında NUL karakter var (yalnızca örnek dosya)
