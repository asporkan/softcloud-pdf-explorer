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
- [ ] @ana-denetleyici · F4-7. 0.0.9 (code 9) 2026-12-01 17:28'de %100 üretim olarak incelemeye gönderildi (gönderim #21). Kalan: onay/red takibi, yayından 2–3 gün sonra Android vitals; yayınlanınca müşteriye yanıt (TODO-Faruk)

## Faz 5 — Mağaza ve kalite (2026-12-01 envanterinden)
- [ ] @ana-denetleyici · F5-2b. Mağaza açıklamasındaki Sıkıştır satırı güncellendi (store/listing, "kayıpsız" → "üç seviye; görseller küçültülür"); F5-2 içeren sürüm yayınlanınca Play TR/EN tam açıklamaya işlenecek
- [ ] @ana-denetleyici · F5-3b. Lisans metinleri: uygulama lisans adı + bağlantı gösteriyor, metin göstermiyor; BSD/MIT/EDL/Liberation koşulları ikili dağıtımda bildirim + metin istiyor, `packaging` META-INF/LICENSE.md'yi atıyor, PDF.js lisans dosyaları assets'te yok. Gömülü üçüncü taraf bildirim metni eklensin mi + Foxit font lisansı ve GPL/AGPL birleşimi insan incelemesi (AGENTS.md "verification required") — kullanıcı kararı
- [ ] @android-dev · F5-7. Not/vurgulama özelliği (karar 2026-12-01: annotations tablosu kalır, şimdilik özellik yok); ileride PDF.js'in vurgulama/çizim düzenleyicisi temel alınarak tasarlanacak
- [ ] @ana-denetleyici · F5-6b. 4 yeni dil için mağaza: store/listing/{es,de,pt-BR,hi}.txt hazır; o dillerde 8'er ekran görüntüsü + öne çıkan görsel (store/_work: örnek PDF'ler ve frames.py başlıkları hazır), sürüm yayınlanınca Play'e yükleme (kullanıcı onayıyla). Çevirilerin ana dili konuşan biri tarafından gözden geçirilmesi önerilir (özellikle DE başlık "PDFs bearbeiten")
