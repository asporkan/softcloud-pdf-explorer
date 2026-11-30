# PROGRESS — aktif ve sıradaki işler
> Format: `- [ ] @ajan · F<faz>-<no>. iş · (bekler: F1-2, …)`. Biten iş buradan silinir ve DONE.md'ye tek satır yazılır.

## Kalıcı teknik kurallar
- adb: `C:/Android/Sdk/platform-tools/adb.exe` (Git Bash'te `MSYS_NO_PATHCONV=1`); Linux'ta `adb` (`/usr/bin/adb`). Test cihazı Redmi K20 Pro / Android 16, 3 tuşlu gezinme: alt ~130 px gezinme çubuğu.
- Bulgu numaraları (B1–B27) 2026-11-26 QA raporundan; ayrıntı DONE/commit geçmişinde.
- Paralel çalışmada yeni metinler ajana ait ayrı kaynak dosyasına eklenir (`values/strings_<alan>.xml` + `values-tr/strings_<alan>.xml`); `strings.xml`'e yalnızca @content dokunur.

## Faz 3 — Yayın sonrası (0.6.1)
- [ ] @ana-denetleyici · F3-1. Play incelemesi sonucu takip: 0.6.2 (code 8) 2026-11-30'da %100 incelemeye gönderildi (Yayın özeti; red/uyarı gelirse çözüm)
- [ ] @ana-denetleyici · F3-2. 0.6.2 yayından 2–3 gün sonra Android vitals (S24 Ultra/Android 17 yorumundaki "ekran düşüyor" şikâyetinin raporda görünüp görünmediği dahil), (çökme/ANR artık raporlanıyor) ve lansman öncesi rapor (erişilebilirlik) kontrolü
- [ ] @content · F3-3a. PluralsCandidate: EN strings.xml'de 44 "%d + çoğul kelime" metni ("1 pages") → <plurals> + pluralStringResource (TR çoğulsuz kalır); lint 2026-12-01
- [ ] @ana-denetleyici · F3-3b. Reklam/ücretli özellik planı — kullanıcı kararıyla sonraya bırakıldı (2026-12-01); başlarken INTERNET izni, gizlilik metni ve Play veri güvenliği formu birlikte güncellenecek
- [ ] @android-dev · F3-3c. İzleme: edge-to-edge Play önerisi kullanıcı kararıyla olduğu gibi bırakıldı (2026-12-01, KNOWN_ISSUES). activity 1.14.0-alpha03 da aynı çağrıları yapıyor; kararlı activity/Material sürümleri bu çağrıları bırakınca yükselt ve Play önerisini yeniden kontrol et

## Faz 4 — Sonraki sürüm (0.6.2)
- [ ] @qa-tester · F4-5. Sonraki sürüm duman testinde Sayfa No "Sayfa X" / "X / Y" çıktısının TR cihazda Türkçe basıldığını doğrula (kod 2026-11-30'da düzeltildi)
- [ ] @devops · F4-6. Sonraki yayında sürüm adını koddan hesapla (`build.gradle.kts`: versionName = kod/100.(kod/10)%10.kod%10); code 9 → 0.0.9, CHANGELOG başlığı ve Play sürüm adı "9 (0.0.9)" (karar 2026-12-01)
