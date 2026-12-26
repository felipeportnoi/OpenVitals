package tech.mmarca.openvitals.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.data.repository.contract.VisualThemePreferences
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

/** In the app's preferences file, so a backup carries it. */
@Singleton
class VisualThemePreferencesStore internal constructor(
    private val prefs: SharedPreferences,
) : VisualThemePreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val theme = MutableStateFlow(AppVisualTheme.fromStorageValue(prefs.getString(KEY, null)))

    override val visualThemeFlow: StateFlow<AppVisualTheme> = theme.asStateFlow()

    @Synchronized
    override fun setVisualTheme(theme: AppVisualTheme) {
        prefs.edit { putString(KEY, theme.storageValue) }
        this.theme.value = theme
    }

    private companion object {
        const val KEY = "app_visual_theme"
    }
}
