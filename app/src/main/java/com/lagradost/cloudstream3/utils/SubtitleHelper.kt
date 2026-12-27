package com.lagradost.cloudstream3.utils

import java.util.Locale

/**
 * Compatibility implementation of `com.lagradost.cloudstream3.utils.SubtitleHelper`
 * backed by the JVM's built-in [Locale] registry (no hardcoded language tables required).
 */
object SubtitleHelper {
    private val knownCodes = Locale.getISOLanguages().toList()

    fun fromLanguageToTwoLetters(input: String, looseCheck: Boolean = false): String? {
        val clean = input.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return null
        if (clean.length == 2 && clean in knownCodes) return clean
        if (clean.length == 3) {
            knownCodes.firstOrNull { Locale(it).isO3Language.equals(clean, ignoreCase = true) }?.let { return it }
        }
        val exact = knownCodes.firstOrNull { code ->
            val loc = Locale(code)
            loc.getDisplayLanguage(Locale.ENGLISH).equals(clean, ignoreCase = true) ||
                loc.getDisplayLanguage(loc).equals(clean, ignoreCase = true)
        }
        if (exact != null || !looseCheck) return exact
        return knownCodes.firstOrNull { code ->
            val name = Locale(code).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT)
            clean.contains(name) || name.contains(clean)
        }
    }

    fun fromLanguageToThreeLetters(input: String): String? {
        val two = fromLanguageToTwoLetters(input, looseCheck = true) ?: return null
        return runCatching { Locale(two).isO3Language.takeIf { it.length == 3 } }.getOrNull()
    }

    fun fromLanguageToTagIETF(languageName: String?, halfMatch: Boolean? = false): String? {
        if (languageName.isNullOrBlank()) return null
        return fromLanguageToTwoLetters(languageName, looseCheck = halfMatch == true)
    }

    fun fromCodeToLangTagIETF(languageCode: String?): String? {
        if (languageCode.isNullOrBlank()) return null
        val clean = languageCode.trim().replace('_', '-').lowercase(Locale.ROOT)
        val primary = clean.substringBefore('-')
        val two = fromLanguageToTwoLetters(primary, looseCheck = false) ?: return null
        val region = clean.substringAfter('-', "").takeIf { it.length == 2 }
        return if (region != null) "$two-${region.uppercase(Locale.ROOT)}" else two
    }

    fun fromTwoLettersToLanguage(input: String): String? {
        val clean = input.trim().lowercase(Locale.ROOT)
        if (clean.length != 2) return null
        return Locale(clean).getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && !it.equals(clean, true) }
    }

    fun fromThreeLettersToLanguage(input: String): String? {
        val two = fromLanguageToTwoLetters(input, looseCheck = false) ?: return null
        return fromTwoLettersToLanguage(two)
    }

    fun fromTagToEnglishLanguageName(tag: String?): String? {
        if (tag.isNullOrBlank()) return null
        val loc = Locale.forLanguageTag(tag.replace('_', '-'))
        return loc.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() }
    }

    fun getFlagFromIso(iso: String?): String? {
        if (iso.isNullOrBlank()) return null
        val region = iso.trim().replace('_', '-').substringAfterLast('-').uppercase(Locale.ROOT)
        if (region.length != 2 || !region.all { it in 'A'..'Z' }) return null
        val first = Character.codePointAt(region, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(region, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
