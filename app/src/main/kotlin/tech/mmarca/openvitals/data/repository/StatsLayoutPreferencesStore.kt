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
import tech.mmarca.openvitals.data.repository.contract.StatsLayoutPreferences
import tech.mmarca.openvitals.data.repository.contract.StoredStatsLayout

/** In the app's preferences file, so a backup carries it. The older page's pick is read and left as it is. */
@Singleton
class StatsLayoutPreferencesStore internal constructor(
    private val prefs: SharedPreferences,
) : StatsLayoutPreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val layout = MutableStateFlow(read())

    override val statsLayoutFlow: StateFlow<StoredStatsLayout?> = layout.asStateFlow()

    override val legacyPick: Set<String>? get() = prefs.getStringSet(LEGACY_KEY, null)?.toSet()

    @Synchronized
    override fun setStatsLayout(layout: StoredStatsLayout) {
        prefs.edit { putString(KEY, listOf(layout.featured, layout.order, layout.hidden).joinToString("\n") { it.joinToString(",") }) }
        this.layout.value = layout
    }

    private fun read(): StoredStatsLayout? {
        val lists = prefs.getString(KEY, null)?.split("\n")?.map { line -> line.split(",").filter(String::isNotEmpty) } ?: return null
        if (lists.size != 3) return null
        return StoredStatsLayout(featured = lists[0], order = lists[1], hidden = lists[2])
    }

    private companion object {
        const val KEY = "stats_layout"
        const val LEGACY_KEY = "today_panel_metrics"
    }
}
