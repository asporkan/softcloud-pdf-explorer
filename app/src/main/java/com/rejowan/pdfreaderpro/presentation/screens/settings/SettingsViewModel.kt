package com.rejowan.pdfreaderpro.presentation.screens.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rejowan.pdfreaderpro.domain.model.AppLanguage
import com.rejowan.pdfreaderpro.domain.model.AppPreferences
import com.rejowan.pdfreaderpro.domain.model.QuickZoomPreset
import com.rejowan.pdfreaderpro.domain.model.ReadingTheme
import com.rejowan.pdfreaderpro.domain.model.ScreenOrientation
import com.rejowan.pdfreaderpro.domain.model.ScrollMode
import com.rejowan.pdfreaderpro.domain.model.ThemeMode
import com.rejowan.pdfreaderpro.domain.repository.PreferencesRepository
import com.rejowan.pdfreaderpro.domain.repository.RecentRepository
import com.rejowan.pdfreaderpro.util.AppLocaleManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val recentRepository: RecentRepository,
    application: Application
) : ViewModel() {

    init {
        // The language may have been changed in the system settings while the app was running
        viewModelScope.launch { AppLocaleManager.followSystem(application, preferencesRepository) }
    }

    /** Empties the Recent list (and the reading progress kept with it); the PDF files stay. */
    fun clearRecentFiles(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            recentRepository.clearAllRecent()
            onDone()
        }
    }

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setAppLanguage(language)
            AppLocaleManager.apply(language)
        }
    }

    fun setShowToolsTab(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowToolsTab(enabled)
        }
    }

    fun setReaderBrightness(brightness: Float) {
        viewModelScope.launch {
            preferencesRepository.setReaderBrightness(brightness)
        }
    }

    fun setReaderScrollMode(mode: ScrollMode) {
        viewModelScope.launch {
            preferencesRepository.setReaderScrollMode(mode)
        }
    }

    fun setReaderAutoHideToolbar(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReaderAutoHideToolbar(enabled)
        }
    }

    fun setReaderQuickZoomPreset(preset: QuickZoomPreset) {
        viewModelScope.launch {
            preferencesRepository.setReaderQuickZoomPreset(preset)
        }
    }

    fun setReaderDoubleTapZoom(zoom: Float) {
        viewModelScope.launch {
            preferencesRepository.setReaderDoubleTapZoom(zoom)
        }
    }

    fun setReaderKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReaderKeepScreenOn(enabled)
        }
    }

    fun setReaderTheme(theme: ReadingTheme) {
        viewModelScope.launch {
            preferencesRepository.setReaderTheme(theme)
        }
    }

    fun setReaderSnapToPages(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReaderSnapToPages(enabled)
        }
    }

    fun setReaderScreenOrientation(orientation: ScreenOrientation) {
        viewModelScope.launch {
            preferencesRepository.setReaderScreenOrientation(orientation)
        }
    }
}
