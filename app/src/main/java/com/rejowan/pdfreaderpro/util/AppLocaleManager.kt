package com.rejowan.pdfreaderpro.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.rejowan.pdfreaderpro.domain.model.AppLanguage

object AppLocaleManager {

    fun apply(language: AppLanguage) {
        val locales = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            else -> LocaleListCompat.forLanguageTags(language.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun currentFromDelegate(): AppLanguage {
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (tags.isBlank()) return AppLanguage.SYSTEM
        val first = tags.substringBefore(',')
        val language = first.substringBefore('-').lowercase()
        return AppLanguage.entries.firstOrNull { it != AppLanguage.SYSTEM && it.tag.substringBefore('-') == language }
            ?: AppLanguage.SYSTEM
    }
}
