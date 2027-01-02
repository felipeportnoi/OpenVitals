package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow

/** The user's arrangement of the statistics tab, by the statistics' stored names. */
data class StoredStatsLayout(
    val featured: List<String>,
    /** Every statistic there was when it was stored, in order; one that is missing is newer. */
    val order: List<String>,
    val hidden: List<String>,
)

interface StatsLayoutPreferences {

    /** Null until the user changes the page. */
    val statsLayoutFlow: StateFlow<StoredStatsLayout?>

    /** What the user had put first on the older page; null when they never chose. */
    val legacyPick: Set<String>?

    fun setStatsLayout(layout: StoredStatsLayout)
}
