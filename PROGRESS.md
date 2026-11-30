# PROGRESS — aktif ve sıradaki işler
> Format: `- [ ] @ajan · F<faz>-<no>. iş · (bekler: F1-2, …)`. Biten iş buradan silinir ve DONE.md'ye tek satır yazılır.

## Kalıcı teknik kurallar
- adb: `C:/Android/Sdk/platform-tools/adb.exe` (Git Bash'te `MSYS_NO_PATHCONV=1`); Linux'ta `adb` (`/usr/bin/adb`). Test cihazı Redmi K20 Pro / Android 16, 3 tuşlu gezinme: alt ~130 px gezinme çubuğu.
- Bulgu numaraları (B1–B27) 2026-11-26 QA raporundan; ayrıntı DONE/commit geçmişinde.
- Paralel çalışmada yeni metinler ajana ait ayrı kaynak dosyasına eklenir (`values/strings_<alan>.xml` + `values-tr/strings_<alan>.xml`); `strings.xml`'e yalnızca @content dokunur.

## Faz 3 — Yayın sonrası (0.6.1)
- [ ] @ana-denetleyici · F3-1. Play incelemesi sonucu takip: 0.6.2 (code 8) 2026-11-30'da %100 incelemeye gönderildi (Yayın özeti; red/uyarı gelirse çözüm)
- [ ] @ana-denetleyici · F3-2. 0.6.2 yayından 2–3 gün sonra Android vitals (S24 Ultra/Android 17 yorumundaki "ekran düşüyor" şikâyetinin raporda görünüp görünmediği dahil), (çökme/ANR artık raporlanıyor) ve lansman öncesi rapor (erişilebilirlik) kontrolü
- [ ] @android-dev · F3-3. Sonraki sürüm adayları: Checkbox satırları toggleable, PageScrubber tutamaç boyutu, lint uyarıları (PluralsCandidate, StaticFieldLeak, TrustAllX509TrustManager incelemesi), reklam/ücretli özellik planı; Play önerisi: uçtan uca (edge-to-edge) ekran için sonlandırılmış API/parametre kullanımı (0.6.1 sürüm kontrol panelinde 2 öneri)

## Faz 4 — Sonraki sürüm (0.6.2)
- [ ] @android-dev · F4-4. Yer imleri tek dosya araçlarında korunsun (Döndür, Sırala, Sıkıştır, Filigran, Sayfa No, Sayfa Sil/Çıkar, Böl) — şu an çıktıda yer imi yok, Birleştir koruyor (kullanıcı kararı 2026-11-30). copyPagesFlushing partileriyle yer imi ağacının tekrarlanmadığı ve silinen/başka parçaya düşen sayfaların hedeflerinin düştüğü testle doğrulanmalı
- [ ] @qa-tester · F4-5. Sonraki sürüm duman testinde Sayfa No "Sayfa X" / "X / Y" çıktısının TR cihazda Türkçe basıldığını doğrula (kod 2026-11-30'da düzeltildi)
