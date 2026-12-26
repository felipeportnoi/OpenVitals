package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

/** The chosen look of the app. */
interface VisualThemePreferences {

    val visualThemeFlow: StateFlow<AppVisualTheme>

    fun setVisualTheme(theme: AppVisualTheme)
}
