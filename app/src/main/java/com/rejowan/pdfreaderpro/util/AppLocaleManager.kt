package com.rejowan.pdfreaderpro.util

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.rejowan.pdfreaderpro.domain.model.AppLanguage
import com.rejowan.pdfreaderpro.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.first

object AppLocaleManager {

    fun apply(language: AppLanguage) {
        val locales = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            else -> LocaleListCompat.forLanguageTags(language.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    /**
     * Startup. On Android 13+ the system "App languages" setting is the source of truth, so the
     * stored choice follows it (re-applying the stored value would wipe a language picked there).
     * Older versions have no such setting; the stored choice is applied.
     */
    suspend fun restore(context: Context, preferencesRepository: PreferencesRepository) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            followSystem(context, preferencesRepository)
        } else {
            apply(preferencesRepository.preferences.first().appLanguage)
        }
    }

    /**
     * Android 13+: stores the language set in the system settings (no-op on older versions). The
     * framework LocaleManager is read directly: AppCompat reports an empty list until an activity
     * exists.
     */
    suspend fun followSystem(context: Context, preferencesRepository: PreferencesRepository) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val system = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return
        val current = fromLanguageTags(system.toLanguageTags())
        if (current != preferencesRepository.preferences.first().appLanguage) {
            preferencesRepository.setAppLanguage(current)
        }
    }

    private fun fromLanguageTags(tags: String): AppLanguage {
        if (tags.isBlank()) return AppLanguage.SYSTEM
        val first = tags.substringBefore(',')
        val language = first.substringBefore('-').lowercase()
        return AppLanguage.entries.firstOrNull { it != AppLanguage.SYSTEM && it.tag.substringBefore('-') == language }
            ?: AppLanguage.SYSTEM
    }
}
