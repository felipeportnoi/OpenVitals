package tech.mmarca.openvitals.domain.preferences

/**
 * The look of the app in the dark: page, cards, text, accent and fonts together. [AppColorTheme]
 * changes only the accent of the one chosen here, and [AppThemeMode.LIGHT] takes only its fonts.
 */
enum class AppVisualTheme {
    /** The look of DESIGN.md. */
    STANDARD,

    /** What [STANDARD] was before: whoever kept the default gets the new one. */
    CLASSIC,
    OLED,
    NIGHT,
    SOFT,
    SPORT,
    EDITORIAL,
    ;

    val storageValue: String get() = name

    companion object {
        /** A stored value this version does not know, or none, is [STANDARD]. */
        fun fromStorageValue(value: String?): AppVisualTheme =
            entries.firstOrNull { it.storageValue == value } ?: STANDARD
    }
}
