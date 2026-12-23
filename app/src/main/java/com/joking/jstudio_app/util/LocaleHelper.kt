package com.joking.jstudio_app.util

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LocaleHelper {

    fun localeListFor(language: String): LocaleListCompat = when (language) {
        "zh" -> LocaleListCompat.forLanguageTags("zh")
        "en" -> LocaleListCompat.forLanguageTags("en")
        else -> LocaleListCompat.getEmptyLocaleList()
    }

    fun languageFor(locales: LocaleListCompat): String {
        if (locales.isEmpty) return "system"
        return when (locales[0]?.language?.lowercase()) {
            "zh" -> "zh"
            "en" -> "en"
            else -> "system"
        }
    }

    fun currentLanguage(context: Context): String =
        languageFor(AppCompatDelegate.getApplicationLocales())

    fun setAppLocale(language: String, activity: Activity? = null) {
        AppCompatDelegate.setApplicationLocales(localeListFor(language))
        activity?.recreate()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("locale_cache", Context.MODE_PRIVATE)

    fun cacheLanguage(context: Context, language: String) {
        prefs(context).edit().putString(KEY_LANGUAGE_CACHE, language).apply()
    }

    fun cachedLanguage(context: Context): String? =
        prefs(context).getString(KEY_LANGUAGE_CACHE, null)

    private const val KEY_LANGUAGE_CACHE = "app_language_cache"
}
