package tech.mmarca.openvitals.domain.preferences

/**
 * The accent palette, chosen apart from [AppThemeMode]: each has a light and a dark scheme,
 * and AMOLED blacks out the dark one's surfaces. Dynamic color, when on, replaces it.
 */
enum class AppColorTheme {
    DEFAULT,
    OCEAN,
    FOREST,
    SUNSET,
    GRAPE,
    GRAPHITE,
    ;

    val storageValue: String get() = name

    companion object {
        /** A stored value this version does not know, or none, is [DEFAULT]. */
        fun fromStorageValue(value: String?): AppColorTheme =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}
