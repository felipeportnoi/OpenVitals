package tech.mmarca.openvitals.domain.preferences

import androidx.core.os.LocaleListCompat

class AppLanguage private constructor(
    val languageTag: String?,
    val name: String,
) {
    val storageValue: String = languageTag ?: name

    fun toLocaleListCompat(): LocaleListCompat =
        if (languageTag == null) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }

    override fun equals(other: Any?): Boolean =
        this === other ||
            other is AppLanguage &&
            languageTag == other.languageTag &&
            name == other.name

    override fun hashCode(): Int =
        31 * (languageTag?.hashCode() ?: 0) + name.hashCode()

    override fun toString(): String =
        "AppLanguage(languageTag=$languageTag, name=$name)"

    companion object {
        val SYSTEM = AppLanguage(null, "SYSTEM")
        val ENGLISH = AppLanguage("en", "ENGLISH")
        val PORTUGUESE = AppLanguage("pt", "PORTUGUESE")

        private val knownByLegacyName = listOf(
            SYSTEM,
            ENGLISH,
            PORTUGUESE,
        ).associateBy { it.name }

        private val knownByLanguageTag = listOf(
            ENGLISH,
            PORTUGUESE,
        ).associateBy { checkNotNull(it.languageTag) }

        /**
         * Languages this fork no longer ships (it keeps English and Brazilian Portuguese).
         * A stored choice of one, by legacy name or tag, falls back to the device setting.
         */
        private val retiredStorageValues = setOf(
            "SPANISH", "GERMAN", "ITALIAN", "ESTONIAN",
            "es", "de", "it", "et", "ar", "cs", "el", "fi", "fr", "gl",
            "iw", "he", "ja", "nl", "pl", "ru", "uk", "zh-CN",
        )

        fun fromStorageValue(value: String?): AppLanguage =
            value
                ?.takeUnless { stored -> stored in retiredStorageValues }
                ?.let { stored -> knownByLegacyName[stored] ?: forLanguageTag(stored) }
                ?: SYSTEM

        fun forLanguageTag(languageTag: String): AppLanguage =
            knownByLanguageTag[languageTag] ?: AppLanguage(languageTag, languageTag)

        fun pickerOptions(languageTags: Iterable<String>): List<AppLanguage> =
            listOf(SYSTEM) + languageTags
                .map { tag -> tag.trim() }
                .filter { tag -> tag.isNotEmpty() }
                .distinct()
                .map(::forLanguageTag)
    }
}
