# PDF Explorer

Google Play'deki `com.softcloud.pdfexplorer` uygulaması: Android için çevrimdışı PDF okuyucu ve düzenleyici (görüntüleme, 12 PDF aracı, son açılanlar, favoriler, yer imleri). PdfReaderPro'nun GPL fork'u, mevcut Play uygulamasının yerine aynı imzayla güncelleme olarak yayınlanır. Başarı: kullanıcı şikâyeti olmayan, çökmesiz ve Play politikalarına uyumlu sürümler.
**Tek gerçek kaynak:** [AGENTS.md](../AGENTS.md) (mimari, kodlama kuralları, lisans). Detaylar oradan okunur, buraya kopyalanmaz.

## Hedef
- Çökme ve ANR olmadan, Android 7–16 arasında (minSdk 24, targetSdk 36) dosya işlemlerinin doğru çalışması.
- Her sürüm bağlı cihazda duman testinden geçer; Play'e yalnızca imzalı AAB gider.
- Arayüz TR + EN (ve mevcut diğer diller); anahtar setleri eşit kalır.

## Yığın
Kotlin · Jetpack Compose · Material 3 · Koin · Room · DataStore · PDF.js (WebView) · iText · Gradle KTS (sürümler `gradle/libs.versions.toml`) · Dağıtım: Google Play (AAB), GitHub kaynak deposu.

## Kırmızı çizgiler — asla
- Sır içeren dosyalar (`keystore.properties`, `*.jks`, `local.properties`, şifre) repoya girmez ve MD dosyalarına yazılmaz.
- `applicationId`, namespace ve imza yapılandırması ayrı bir görev olmadan değiştirilmez.
- Lisans dışı bağımlılık eklenmez (bkz. AGENTS.md "License & Compliance"); yeni paket önce kullanıcıya sorulur.
- Kullanıcının cihazındaki gerçek dosyalar testte silinmez; test dosyaları `qa_` önekiyle açılır.

## Kararlar (brief'i geçersiz kılar)
- 2026-11-26: Arayüz TR+EN; tek kaynak AGENTS.md; ekip android-dev/qa-tester/devops/content, Dengeli profil, her faz sonunda durulur.
- 2026-11-26: `.claude/` repoya dahil (yalnızca `settings.local.json` hariç).
- 2026-11-26: Git: `origin` = GitHub (yalnızca kullanıcı isteyince push; 2026-11-26'da v0.6.1 gönderildi), `usb` = USB bare depo (Windows `D:\Git\pdf-explorer.git`, Linux `/run/media/faruk/GIT/pdf-explorer.git`; post-commit otomatik push).
- 2026-11-26: Sıradaki sürüm 0.6.1 (versionCode 7); B1–B27 bulgularının tüm paketleri (P1–P4) bu sürüme dahil.
- 2026-11-26: Son Açılanlar kalıcıdır (yeniden başlatmada korunur). Araç çıktıları: ilk kayıtta klasör sorulur, sonra sormadan oraya kaydedilir; araç ekranında "Kayıt yeri · Değiştir" her zaman görünür, Ayarlar'da değiştirme ve "her seferinde sor" seçeneği vardır; geçersiz klasörde yeniden sorulur.
- 2026-11-26: INTERNET izni şimdilik kaldırılır (uygulama tamamen çevrimdışı). İleride reklam ve ücretli özellik gelecek; o zaman yeniden eklenir, gizlilik metni ve Play veri güvenliği formu güncellenir.
- 2026-11-26: İmzalama: kökteki git dışı `keystore.properties` → `C:/Workspace/Android/pdf/keystore/pdf_explorer.jks`, alias `key0` (şifreler yalnızca o dosyada).
- 2026-11-26: Play "Reklam içerir" beyanı reklam gelecek olduğu için olduğu gibi kalır.
- 2026-11-26: Çökmeler yutulmaz; sisteme iletilir (Play vitals), sonraki açılışta kullanıcıya kısa bilgi verilir.
- 2026-11-26: R8 daraltması bir şeyi bozarsa geniş kurala dönülmez; eksik sınıf için dar keep kuralı eklenir.
- 2026-11-26: Ana ekranda liste/ızgara için tek görünüm düğmesi. Ayarlar'da kayıt klasörü "Sıfırla" her şeyi varsayılana alır.
- 2026-11-26: Koyu temada koyu zemin üstündeki yazı/simge açık renk olur; renkler `presentation/theme/` token'larından gelir, bileşende sabit `Color(0xFF…)` kullanılmaz.
- 2026-11-30: Büyük işlemde öngörülebilir bellek sınırı (ör. birleştirmede `OutOfMemoryError`) çökme yerine yerelleştirilmiş "Yetersiz bellek" mesajı olarak gösterilir; "çökmeler yutulmaz" kuralının tek istisnasıdır.
- 2026-11-30: PDF kopyala/taşı (F4-3): hedef uygulamanın kendi klasör gezgininden seçilir (Yeni klasör dahil); işlem tek dosya menüsünde ve çoklu seçim çubuğunda; hedefte aynı ad varsa sorulur (İkisini de tut → "ad (1).pdf" / Değiştir / Atla, çoklu işlemde tümüne uygula). Taşıma ve yeniden adlandırma Son Açılanlar, Favoriler, yer imleri ve notların yolunu birlikte günceller.
- 2026-12-01: Sürüm adı sürüm kodundan türetilir: `kod/100 . (kod/10)%10 . kod%10` (9 → 0.0.9, 10 → 0.1.0, 100 → 1.0.0); `build.gradle.kts` adı koddan hesaplar, elle yazılmaz. İlk uygulama sonraki yayında (code 9 = 0.0.9); incelemedeki 8 (0.6.2) değişmez.
- 2026-12-01: Play "Play ile koru" olduğu gibi kalır (İyi koruma: otomatik koruma + Play App Signing açık); riskli cihaz yükleme engeli açılmaz, Play Integrity API reklam/ücretli plan (INTERNET + sunucu) gelince değerlendirilir.
- 2026-12-01: Sıkıştır'da Düşük/Orta/Yüksek gerçek olur (F5-2): PDF içindeki görseller seviyeye göre küçültülüp JPEG'e çevrilir; metin/vektöre dokunulmaz.
- 2026-12-01: Yeni arayüz dilleri: İspanyolca, Almanca, Portekizce (Brezilya), Hintçe (Play kullanıcı dağılımı: Hindistan %25, İspanya %16, Meksika %9). Dil seçicide her dil kendi adıyla görünür. Play mağaza girişi bu dillerde metin + ekran görüntüsü + öne çıkan görselle hazırlanır. Çeviri kontrolü: `python3 tools/validate_translations.py`.
- 2026-12-02: Görsellerden PDF'te sıkıştırma düzeyi seçilir (Yok/Düşük/Orta/Yüksek; Sıkıştır'ın 200/150/100 dpi seviyeleri), varsayılan Yok (görseller olduğu gibi).

## Yerel araçlar
- **Windows:** Android SDK `C:\Users\DEV-PC\AppData\Local\Android\Sdk` (Gradle); adb `C:/Android/Sdk/platform-tools/adb.exe`.
- **Linux:** Android SDK `~/Android/Sdk` (cmdline-tools/latest, platform-36, build-tools 36.0.0); Gradle komutlarından önce `export ANDROID_HOME=~/Android/Sdk` (`local.properties` Windows yolunu gösterir, değiştirilmez); adb `/usr/bin/adb`; Python `python3`.
  - `gradlew` CRLF olduğu için Linux'ta çalışmaz; yerine `java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain <görev>`.
  - İmzalı release: `keystore.properties` içindeki `storeFile` Windows yoludur; Linux'ta anahtar deposu `/home/faruk/Masaüstü/Projeler/Android/pdf/keystore/pdf_explorer.jks`. Yol `-Pandroid.injected.signing.store.file=…`, şifre/alias `-Pandroid.injected.signing.{store.password,key.alias,key.password}` ile verilir; değerler `keystore.properties`'ten okunur, ekrana/dosyaya yazılmaz.
  - Çalışma dizinindeki satır sonu (CRLF/LF) farkları içerik değişikliği değildir; commit'e yalnızca o işin dosyaları girer, düzenlenen dosya HEAD'deki satır sonuna uydurulur.
  - `usb` remote'u Linux'ta `/run/media/faruk/GIT/pdf-explorer.git` (USB takılı olmalı); `post-commit` hook'u çalıştırılabilir, her commit'te oraya push eder. GitHub için `gh` (`~/.local/bin/gh`, `asporkan`) git kimliği olarak ayarlı (`gh auth setup-git`).
- Build: `./gradlew :app:assembleDebug` · Test: `./gradlew :app:testDebugUnitTest` · Yayın: `./gradlew :app:bundleRelease` (Linux'ta yukarıdaki wrapper komutuyla).
- Çeviri doğrulama: `python tools/_validate_tr_strings.py` (Linux'ta `python3`).
- Test cihazı: Redmi K20 Pro, Android 16 (USB, `ac7dc2c9`).
- Skill'ler: `android-permissions-security`, `play-policy-insights`, `r8-analyzer` (android/skills, `skills-lock.json`).

## Ajan ekibi (`.claude/agents/`)
Ana denetleyici Claude'dur. Kullanıcı "sen <ajan>sın, başla" derse o ajan görevsiz başlatılır ve PROGRESS.md'den kendine ait (`@ajan`) ilk açık işi alır. "<ajan>, şunu yap" denirse ajan o görevle başlatılır.
android-dev (sonnet/high) · qa-tester (sonnet/low) · devops (haiku/medium) · content (sonnet/medium)
**Tek komut: `/ekip`.** Ekip PROGRESS'teki bağımlılık sırasıyla paralel çalışır ve her faz sonunda durur.
Rapor formatı: **Yapılan / Doğrulama / Eksik-riskler / Önerilen sonraki adım / DONE satırı önerisi / Kullanıcıya soru**.

## Çalışma kuralları
- **Onaysız kurulum yok:** skill, plugin, MCP, yazılım ve yığında olmayan paketler önce kullanıcıya sunulur (`find-skills` tablosu: kaynak, kurulum, yıldız, güvenlik notu). Toplu paket kurulmaz.
- **Hafıza hijyeni:** [PROGRESS.md](../PROGRESS.md) yalnızca aktif/sıradaki işler; biten ve doğrulanan iş silinir, [DONE.md](../DONE.md)'ye tek satır yazılır. Kullanıcıdan beklenenler [TODO-Faruk.md](../TODO-Faruk.md). Geçici dosyalar (ekran görüntüsü, logcat dökümü, test PDF'i) iş bitince silinir.
- **Git:** Her biten ve doğrulanan iş tek commit; mesaj Türkçe `<alan>: <ne yapıldı>`. Commit öncesi `git status` ile sır kontrolü. GitHub'a push yalnızca kullanıcı isterse.
- **Paralel ajanlar:** Aynı dosyaya dokunan iki iş aynı anda başlatılmaz. Ajanlar `git stash`, `checkout`, `reset` kullanmaz; commit'te yalnızca o işin dosyaları stage edilir.
- **Kullanıcıya sorma:** Kullanıcının kararlarında varsayım yapılmaz; engelleyen soru varsa o iş bekletilir.
- **Rapor:** Her faz sonunda kısa durum raporu; ham ajan çıktısı aktarılmaz.
- **Yayın:** Play Console'a yükleme kullanıcı onayıyla yapılır; her yayından önce hangi build'in (sürüm, dosya yolu) yükleneceği söylenir.
