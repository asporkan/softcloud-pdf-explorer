# Changelog

All notable changes to PDF Reader Pro will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

---

## [0.1.2] - 2026-12-02

### Changed
- In-app changelog lists this release (0.1.1 keeps its own entry)

### Added
- Images to PDF: compression level (None, Low, Medium, High). The levels match Compress: pictures are scaled to at most 200, 150 or 100 dpi on the page and saved as JPEG; None keeps them as they are (default). Small graphics that already fit stay lossless, and a JPEG is kept as is when the smaller copy would save less than 10%

---

## [0.1.1] - 2026-12-02

### Changed
- In-app changelog lists this release (0.1.0 keeps its own entry)

### Fixed
- Android 13+: a language chosen in the system "App languages" setting is kept (every start reset it to the language stored in the app)
- Bottom bar labels stay on one line and shrink to fit on narrow screens or with large font sizes (German "Einstellungen", Portuguese "Configurações" no longer touch the edge or wrap under the circle)

---

## [0.1.0] - 2026-12-01

### Changed
- In-app changelog lists this release (0.0.9 keeps its own entry)
- Store listing in Spanish (Spain, Latin America), German, Portuguese (Brazil) and Hindi with localized screenshots and feature graphic; English and Turkish descriptions list the new Compress levels and interface languages

### Added
- Spanish, German, Portuguese (Brazil) and Hindi interface; the language picker shows each language in its own name
- Settings → Clear recent files (with confirmation; files, favorites and bookmarks stay)
- Images to PDF: long-press and drag a picture to change the page order

### Removed
- Unused reader code: a full-screen mode and a side settings panel that nothing opened (their options are in Display settings)

### Fixed
- Search now also matches the folder name, as its "Search by folder" tip says (it only looked at file names)
- Welcome screen and About text no longer say "ad-free" / "offline-first"
- Open source licenses: Bouncy Castle was labelled MIT (it is the Bouncy Castle Licence); the list now also names the libraries iText and Coil bring in (Jackson, Woodstox, Stax2, Santuario xmlsec, Commons Codec, Jakarta XML Binding, SLF4J, OkHttp/Okio, Stately, Accompanist) and the files bundled with PDF.js (OpenJPEG, qcms, ICC profile, Liberation and Foxit fonts)
- Compress: the Low / Medium / High level changed nothing (only lossless stream compression ran); images are now scaled to 200 / 150 / 100 dpi and re-encoded as JPEG (quality 85 / 75 / 60). Text, vector drawings, transparent and palette images stay untouched, and an image is replaced only when it gets at least 10% smaller. A 97 MB 20-page scan becomes 10.1 / 4.5 / 1.9 MB

---

## [0.0.9] - 2026-12-01

### Changed
- Version names are now derived from the build number (9 → 0.0.9, 10 → 0.1.0); this release follows 0.6.2
- In-app changelog lists this release

### Fixed
- Large PDFs (hundreds of pages, several hundred MB) opened slowly because the reader loaded the whole file first; it now reads only the parts it shows, so they open in seconds and use far less memory (also past 2 GB)
- A PDF opened from another app ("Open with", Share) was first copied whole into the app cache and read two more times; with all-files access it is now opened in place, otherwise copied once
- Images to PDF ran out of memory on large PNG scans and could not read WebP/HEIC; such images are now downsized to fit memory and stored as JPEG, while JPEG photos still go in unchanged
- Images to PDF ignored the photo orientation, so portrait photos came out sideways (in the PDF and in the thumbnails)
- Images to PDF: two images with the same name from different folders overwrote each other, copies of picked images piled up in the app cache, and a failed image showed a raw English error
- Rotate, Reorder, Compress, Watermark, Page numbers, Remove/Extract pages and Split dropped the PDF's bookmarks (table of contents); the bookmark tree is now kept with its pages, order, view and style, and bookmarks of removed pages are left out
- Page numbers "Page X" and "X of Y" were stamped in English in every language; they now use the app language like the preview

---

## [0.6.2] - 2026-11-30

### Added
- Copy and Move PDFs to another folder from the file menu or the multi-select bar (customer request): in-app folder browser with internal storage, SD card/USB and "New folder"; name conflicts ask Keep both / Replace / Skip, with "apply to the rest"

### Fixed
- Merging many large PDFs (e.g. 20 files / 500 scanned pages) crashed with out-of-memory (customer report); merge now writes pages to disk as it goes
- Same out-of-memory crash on large files in Rotate, Reorder, Compress, Extract/Remove pages, Watermark, Page numbers, Split and Images → PDF; a file too large for memory now shows "Not enough memory" instead of closing the app
- A failed merge left an empty output file and hundreds of MB of temporary copies in the cache
- Renaming a PDF lost its bookmarks and notes
- Tool errors showed raw English library messages; they are now localized

### Changed
- Image watermark embeds the image once instead of on every page/tile (smaller output)
- PDF → Images caps very large pages (posters) at 4096 px

---

## [0.6.1] - 2026-11-26

### Fixed
- Deleting a PDF did nothing: the confirm button cancelled its own delete action (customer report)
- "Delete" in the file menu sat under the navigation bar on 3-button navigation
- Deleted or renamed files stayed in search results and opened an error screen
- Files created by tools did not appear in the list until a manual refresh
- Recent files were wiped on restart when storage access was briefly unavailable
- Unlock with a wrong password left an empty output file behind
- PDF.js showed a second, English password dialog behind the app's own
- In-document search counter showed "2/1" for a single match
- Page bubble overlapped the reader toolbar; reader "Retry" button did nothing
- Saving PDF attachments failed on Android 10+ (now uses MediaStore Downloads)
- File Info sheet crashed (nested scrolling)
- Watermark and page numbers dropped Turkish characters (İ, Ş, Ğ …); a Unicode system font is embedded
- Crashes were swallowed by a custom handler, so Android vitals never saw them and the app could freeze

### Changed
- Dark theme: icons and text on tinted backgrounds now use light, high-contrast colors (WCAG ≥ 4.5:1)
- Bottom sheets open fully; touch targets are at least 48 dp; settings switches are single accessible rows
- Tools remember the last output folder ("Save to: … · Change"); Settings has a default folder option
- Single list/grid toggle so Home tabs fit; sizes use the locale's decimal separator
- PDF→Images and Split support a file name prefix
- Turkish translations completed; "şifre" used consistently

### Removed
- INTERNET permission (the app is fully offline); legacy storage permissions limited to old Android versions
- Unused code, resources, 425 unused strings and the Lottie dependency

### Build
- R8 rules narrowed (iText names kept, DI registrations kept), en/tr locale filter: AAB 23.1 → ~17.9 MB
- Native debug symbols (SYMBOL_TABLE) packaged for Play

---

## [0.6] - 2026-07-15

### Added
- In-app language selector (System default, English, Turkish)
- SAF overwrite writes back to the original document URI
- Save As uses the system Create Document picker (or folder tree for Split / PDF→Images)

### Fixed
- Large PDFs showed "0 pages" in Reorder / Remove Pages (PdfRenderer page count)
- Loading state briefly flashed the empty "Select PDF" screen
- Reorder / Remove truncated large PDFs to 100 thumbnails and broke save order
- iText XMP parse crash on Android (`Unknown` / `0.0`) when saving PDFs with metadata
- Success Done / Open could double-navigate and leave a white screen
- Save As / Overwrite inconsistent across Merge, Compress, Rotate, and other tools
- Split / PDF→Images failed writing into the chosen folder (incorrect tree URI parent for SAF create)
- Compress showed unreliable size estimates; estimates removed in favor of level-only UI
- Pull-to-refresh inside folder detail did not re-scan MediaStore
- Turkish Home tabs overlapped the List/Grid toggle
- Folder detail forgot List/Grid mode after leaving the folder
- Password-protected PDFs silently failed back to Select PDF in editing tools
- Incorrect password strings not localized to “Yanlış parola.”

### Changed
- Lighter UI animation timings for smoother low-end device performance
- All PDF tools share CreateDocument / OpenDocumentTree Save As instead of Documents/PdfExplorer
- Compress UI shows level choices only (no pre-compress size estimates)
---

## [0.5] - 2026-07-14

### Changed
- New PDF Explorer app icon and adaptive launcher assets (WebP mipmaps)
- Added monochrome layer for Android 13+ themed icons
- Launcher background color updated to SoftCloud branding (`#fafafa`)

---

## [2.2.0] - 2026-04-23

### Added
- **AMOLED Black Theme** - True-black variant under Appearance → Theme for OLED displays
- **Customizable Double-Tap Zoom** - Slider in Settings and the reader's zoom sheet sets the zoom level (1.1×–5×) applied on double-tap
- **Focal-Point Double-Tap** - Double-tap now zooms around the tapped location instead of anchoring to the top-left; zoom-out preserves the focal point as well
- **Hide Tools Tab** - Setting to remove the Tools tab from the bottom navigation for a reader-only experience

### Changed
- **Reader Sheet Typography** - Section headers and chip labels enlarged for legibility; More Options rows given more breathing room (closes #44)
- **Reader Chrome Theming** - Top bar, floating control bar, and sidebar now follow the active Material color scheme (fixes reader chrome not adopting Dark/Black themes)
- **Home Bottom Navigation** - Selected/unselected text colors now follow the app theme instead of the system theme (fixes invisible text in Black theme)

### Fixed
- **Remember Password** - Saved password is now auto-submitted on next open of a locked PDF; stale entries are cleaned up on silent-attempt failure (closes #43)

---

## [2.1.3] - 2026-03-24

### Fixed
- F-Droid build compatibility (removed JVM toolchain requirement)

---

## [2.1.2] - 2026-03-24

### Fixed
- Build compatibility with standard OpenJDK (removed JetBrains JDK requirement)

---

## [2.1.1] - 2026-03-24

### Added
- F-Droid metadata and fastlane structure for app store listing

---

## [2.1.0] - 2026-03-23

### Added
- **Horizontal Page Scrubber** - Page scrubber now adapts to scroll direction; horizontal scrubber appears above the bottom bar in horizontal scroll mode (closes #16)
- **Global Snap to Pages Setting** - Persist snap-to-pages preference across sessions
- **Global Screen Orientation Setting** - Lock screen to auto/portrait/landscape from settings

### Changed
- Simplified view mode options by removing unsupported spread modes and page alignment
- Streamlined reader settings UI in ViewModeSheet

### Fixed
- Fixed GitHub release workflow permissions for APK uploads

---

## [2.0.0] - 2026-03-07

### Added
- **Complete UI Rewrite** - Rebuilt entirely with Jetpack Compose and Material 3
- Comprehensive error handling with user-friendly messages
- Storage space pre-flight checks before file operations
- Retry functionality for recoverable errors
- Database indexes for improved query performance
- **PDF Tools Suite**
  - Merge multiple PDFs with page selection
  - Split PDFs by page ranges
  - Compress PDFs with quality options
  - Rotate pages (90°, 180°, 270°)
  - Reorder pages with drag-and-drop
  - Remove unwanted pages
  - Add page numbers with customizable styles
  - Add text or image watermarks
  - Password protect PDFs (lock)
  - Remove password protection (unlock)
  - Convert PDF to images
  - Convert images to PDF
- **Enhanced Reader**
  - Auto-scroll with adjustable speed
  - Page scrubber for quick navigation
  - Display options (single page, continuous scroll)
  - Zoom controls with pinch-to-zoom
  - Night mode / sepia mode
- **Bookmarks** - Save and manage bookmarks within documents
- **Table of Contents** - Navigate using document outline
- **Attachments** - View and download PDF attachments
- **Search** - Full-text search within documents
- **Responsive Layouts** - Optimized for phones, tablets, portrait, and landscape
- **Dynamic Colors** - Material You color theming on Android 12+
- **In-App Updates** - Check for and download updates from GitHub

### Changed
- **Architecture** - Migrated to Clean Architecture with MVVM
- **PDF Engine** - Replaced AndroidPdfViewer with custom PDF.js WebView
- **Database** - Migrated from SQLite to Room
- **Preferences** - Migrated from SharedPreferences to DataStore
- **DI Framework** - Updated Koin configuration with lazy singletons
- **Minimum SDK** - Raised to API 24 (Android 7.0)
- **Target SDK** - Updated to API 35 (Android 15)
- Optimized app startup time with deferred initialization
- Improved WebView memory management for large PDFs

### Fixed
- Fixed recomposition issues with stable keys in lazy lists
- Fixed input validation for passwords and filenames
- Fixed keyboard handling with proper IME actions across all text fields
- Fixed accessibility with content descriptions on all interactive elements

### Removed
- Legacy XML layouts (replaced with Compose)
- Java code (now 100% Kotlin)
- AndroidPdfViewer dependency

### Security
- Encrypted password storage using DataStore
- ProGuard/R8 obfuscation enabled
- No external network calls except for update checks
- FileProvider for secure file sharing

---

## [1.0.0] - 2024-01-15

### Added
- Initial release
- Basic PDF viewing functionality
- File browser with list/grid views
- Recent files tracking
- Favorites management
- Light/Dark theme support
- Search functionality

---

## Version History

| Version | Release Date | Highlights |
|---------|--------------|------------|
| 2.1.0 | 2026-03-23 | Horizontal scrubber, global settings |
| 2.0.0 | 2026-03-07 | Complete Compose rewrite, PDF tools |
| 1.0.0 | 2024-01-15 | Initial release |

---

[Unreleased]: https://github.com/ahmmedrejowan/PdfReaderPro/compare/v2.1.0...HEAD
[2.1.0]: https://github.com/ahmmedrejowan/PdfReaderPro/compare/v2.0.0...v2.1.0
[2.0.0]: https://github.com/ahmmedrejowan/PdfReaderPro/compare/v1.0.0...v2.0.0
[1.0.0]: https://github.com/ahmmedrejowan/PdfReaderPro/releases/tag/v1.0.0
