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
import tech.mmarca.openvitals.data.repository.contract.DefaultPanelMetrics
import tech.mmarca.openvitals.data.repository.contract.TodayPanelPreferences
import tech.mmarca.openvitals.domain.daily.DailyMetric

/** In the app's preferences file, so a backup carries it. A stored name this version does not know is skipped. */
@Singleton
class TodayPanelPreferencesStore internal constructor(
    private val prefs: SharedPreferences,
) : TodayPanelPreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val metrics = MutableStateFlow(read())

    override val panelMetricsFlow: StateFlow<Set<DailyMetric>> = metrics.asStateFlow()

    @Synchronized
    override fun setPanelMetrics(metrics: Set<DailyMetric>) {
        prefs.edit { putStringSet(KEY, metrics.map { it.name }.toSet()) }
        this.metrics.value = metrics
    }

    private fun read(): Set<DailyMetric> {
        val stored = prefs.getStringSet(KEY, null) ?: return DefaultPanelMetrics
        return DailyMetric.entries.filter { it.name in stored }.toSet()
    }

    private companion object {
        const val KEY = "today_panel_metrics"
    }
}
