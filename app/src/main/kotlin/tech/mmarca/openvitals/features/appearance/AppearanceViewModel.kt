package tech.mmarca.openvitals.features.appearance

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.data.repository.PreferencesRepository
import tech.mmarca.openvitals.data.repository.contract.VisualThemePreferences
import tech.mmarca.openvitals.domain.preferences.AppColorTheme
import tech.mmarca.openvitals.domain.preferences.AppThemeMode
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

/** The look picker, on the last tab and in the display settings. */
@HiltViewModel
class AppearanceViewModel @Inject constructor(
    private val visualThemePreferences: VisualThemePreferences,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    val visualTheme: StateFlow<AppVisualTheme> = visualThemePreferences.visualThemeFlow

    /**
     * Shows [theme] as its card does: a light mode, a palette or the wallpaper's colours chosen
     * before would hide it. Any of them can still be chosen again on top of it.
     */
    fun select(theme: AppVisualTheme) {
        visualThemePreferences.setVisualTheme(theme)
        preferencesRepository.appThemeMode = AppThemeMode.DARK
        preferencesRepository.dynamicColor = false
        preferencesRepository.appColorTheme = AppColorTheme.DEFAULT
    }
}
