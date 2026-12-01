<div align="center">
  <img src="store/icon_512.png" alt="PDF Explorer logo" width="120" height="120">

<h2>PDF Explorer</h2>
<h3>Read, edit and organize PDFs on Android</h3>

  <p>
    A privacy-focused PDF app built with Jetpack Compose and Material 3. View, edit and manage PDFs with 12 tools.
  </p>

[![Android](https://img.shields.io/badge/Platform-Android-green.svg?style=flat)](https://www.android.com/)
[![API](https://img.shields.io/badge/API-24%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=24)
[![License](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-100%25-purple.svg)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Latest-blue.svg)](https://developer.android.com/jetpack/compose)
</div>

---

## Features

- **PDF Viewing** - Smooth rendering with zoom, scroll, and page navigation
- **12 PDF Tools** - Merge, split, compress, rotate, reorder, remove pages, add page numbers, watermark, lock/unlock, PDF to images, images to PDF
- **Bookmarks** - Save and manage bookmarks within documents
- **Table of Contents** - Navigate using document outlines
- **Search** - Full-text search within documents
- **Auto-Scroll** - Hands-free reading with adjustable speed
- **File Management** - Browse, search, sort, and organize PDFs
- **Recent & Favorites** - Quick access to your files
- **Material 3 Design** - Modern UI with dark mode and dynamic colors
- **Private** - Documents are processed on the device, no account needed

---

## Download

<a href="https://play.google.com/store/apps/details?id=com.softcloud.pdfexplorer">Get PDF Explorer on Google Play</a>

---

## Screenshots

| | | | |
|---|---|---|---|
| ![Screenshot 1](store/screenshots/en/01.jpg) | ![Screenshot 2](store/screenshots/en/02.jpg) | ![Screenshot 3](store/screenshots/en/03.jpg) | ![Screenshot 4](store/screenshots/en/04.jpg) |
| ![Screenshot 5](store/screenshots/en/05.jpg) | ![Screenshot 6](store/screenshots/en/06.jpg) | ![Screenshot 7](store/screenshots/en/07.jpg) | ![Screenshot 8](store/screenshots/en/08.jpg) |

Turkish screenshots, feature graphics and the store listing texts are in [`store/`](store/).

---

## Architecture

PDF Reader Pro follows **Clean Architecture** principles with **MVVM** pattern:

```
app/
├── data/                      # Data layer
│   ├── local/
│   │   ├── database/          # Room database
│   │   └── preferences/       # DataStore preferences
│   └── repository/            # Repository implementations
│
├── domain/                    # Domain layer
│   ├── model/                 # Domain models
│   └── repository/            # Repository interfaces
│
├── presentation/              # Presentation layer (UI)
│   ├── components/            # Reusable Compose components
│   ├── navigation/            # Navigation graph
│   ├── screens/               # UI screens
│   │   ├── home/              # Home with file browser
│   │   ├── reader/            # PDF reader
│   │   ├── tools/             # PDF tools
│   │   └── settings/          # Settings
│   └── theme/                 # Material 3 theming
│
├── di/                        # Koin dependency injection
└── util/                      # Utilities
```

### Tech Stack

- **UI Framework**: Jetpack Compose (100% Compose UI)
- **Language**: Kotlin (100%)
- **Architecture**: MVVM + Clean Architecture
- **Dependency Injection**: Koin
- **Database**: Room
- **Async**: Kotlin Coroutines + StateFlow
- **Navigation**: Jetpack Navigation Compose
- **PDF Rendering**: Custom PDF.js WebView
- **PDF Processing**: iText 7
- **Image Loading**: Coil
- **Data Storage**: DataStore Preferences

---

## Requirements

- **Minimum SDK**: API 24 (Android 7.0 Nougat)
- **Target SDK**: API 36 (Android 16)
- **Compile SDK**: API 36
- **Gradle**: 9.4.0
- **AGP**: 9.1.0
- **Kotlin**: 2.3.10
- **Java**: 21

### Permissions

- `READ_EXTERNAL_STORAGE` / `READ_MEDIA_DOCUMENTS` - Access PDF files
- `WRITE_EXTERNAL_STORAGE` - Save processed PDFs (Android 9 and below)
- `INTERNET` - Optional, only for in-app update checks

**Note:** This app does not collect or transmit any user data.

---

## Build & Run

To build and run the project, follow these steps:

1. Clone the repository:
   ```bash
   git clone https://github.com/asporkan/softcloud-pdf-explorer.git
   ```
2. Open the project in Android Studio.
3. Sync the project with Gradle files.
4. Connect your Android device or start an emulator.
5. Click on the "Run" button in Android Studio to build and run the app.

---

## Testing

```bash
# Run unit tests
./gradlew test

# Run instrumented tests
./gradlew connectedAndroidTest
```

---

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines.

### Quick Start

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## License

```
Copyright (C) 2024-2026 K M Rejowan Ahmmed

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.
```

> **Warning**
> This is a copyleft license. Any derivative work must also be open source under the same license.

---

## Community

- [Issues](https://github.com/asporkan/softcloud-pdf-explorer/issues) - Report bugs, request features

---

## Origin

PDF Explorer is a fork of [PdfReaderPro](https://github.com/ahmmedrejowan/PdfReaderPro) by **K M Rejowan Ahmmed**, released under the GNU GPL v3. The original copyright notice above is kept as the license requires.

---

## Acknowledgments

- [PDF.js](https://mozilla.github.io/pdf.js/) - Mozilla's PDF rendering library
- [iText](https://itextpdf.com/) - PDF processing library
- [Jetpack Compose](https://developer.android.com/jetpack/compose) - Modern Android UI toolkit
- [Material Design 3](https://m3.material.io/) - Design system
- [Koin](https://insert-koin.io/) - Dependency injection framework
- [Coil](https://coil-kt.github.io/coil/) - Image loading library

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for the version history.
