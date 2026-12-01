package com.rejowan.pdfreaderpro.domain.model

data class AppPreferences(
    // App settings
    val isFirstLaunch: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val defaultViewMode: ViewMode = ViewMode.LIST,
    val defaultSortOption: SortOption = SortOption.NAME_ASC,
    val rememberPasswords: Boolean = true,
    val showToolsTab: Boolean = true,

    // Reader settings (global)
    val readerBrightness: Float = -1f, // -1 = system default, 0-1 = custom
    val readerScrollMode: ScrollMode = ScrollMode.VERTICAL,
    val readerAutoHideToolbar: Boolean = false,
    val readerQuickZoomPreset: QuickZoomPreset = QuickZoomPreset.FIT_WIDTH,
    val readerDoubleTapZoom: Float = 2.0f,
    val readerKeepScreenOn: Boolean = false,
    val readerTheme: ReadingTheme = ReadingTheme.LIGHT,
    val readerSnapToPages: Boolean = false,
    val readerScreenOrientation: ScreenOrientation = ScreenOrientation.AUTO
)

enum class ThemeMode {
    LIGHT,
    DARK,
    BLACK,
    SYSTEM
}

/** App UI language; SYSTEM follows the device locale list. */
/**
 * App languages. [nativeName] is shown untranslated so people can find their own language whatever
 * the current one is. The order is the order of the language picker.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    SYSTEM("", ""),
    ENGLISH("en", "English"),
    TURKISH("tr", "Türkçe"),
    SPANISH("es", "Español"),
    GERMAN("de", "Deutsch"),
    PORTUGUESE_BR("pt-BR", "Português (Brasil)"),
    HINDI("hi", "हिन्दी")
}

enum class ScrollMode {
    VERTICAL,
    HORIZONTAL
}

enum class QuickZoomPreset {
    FIT_PAGE,
    FIT_WIDTH,
    ACTUAL_SIZE // 100%
}

enum class ReadingTheme {
    LIGHT,
    SEPIA,
    DARK,
    BLACK // AMOLED
}

enum class ScreenOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}
