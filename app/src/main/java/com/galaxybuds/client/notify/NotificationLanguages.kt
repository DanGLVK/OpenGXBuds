package com.galaxybuds.client.notify

import java.util.Locale

/** A language the user can pin for an app's notifications. */
data class LanguageOption(val tag: String, val label: String)

/**
 * Languages offered as per-app pins. Detection covers far more than this, but
 * manual overrides are only useful for languages people recognise, so a short
 * fixed list keeps the picker readable. Display names are resolved once at
 * class load rather than on every recomposition.
 */
object NotificationLanguages {
    val COMMON: List<LanguageOption> = listOf(
        "en", "es", "pt-BR", "fr", "de", "it", "nl", "pl", "ru", "uk",
        "tr", "ar", "he", "fa", "hi", "bn", "ta", "te", "th", "vi",
        "id", "ms", "ja", "ko", "zh-CN", "zh-TW", "sv", "da", "nb", "fi",
        "cs", "sk", "hu", "ro", "el", "bg", "hr", "sr", "sl", "lt",
        "lv", "et",
    ).map { tag -> LanguageOption(tag, displayName(tag)) }

    fun displayName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        val localized = if (locale.country.isNotEmpty()) {
            locale.getDisplayName(Locale.getDefault())
        } else {
            locale.getDisplayLanguage(Locale.getDefault())
        }
        val native = locale.getDisplayLanguage(locale)
        return if (native.isNotBlank() && !native.equals(localized, ignoreCase = true)) {
            "$localized ($native)"
        } else {
            localized
        }
    }
}
