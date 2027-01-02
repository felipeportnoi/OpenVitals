package tech.mmarca.openvitals.features.stats

import androidx.compose.runtime.Immutable
import tech.mmarca.openvitals.data.repository.contract.StoredStatsLayout
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

/**
 * How the user arranged the statistics. Each one is in a single place: among the [featured], in its section, or
 * turned off. [sections] keeps the order of every statistic, so one that comes back is where it was.
 */
@Immutable
data class StatsLayout(
    val featured: List<StatEntry>,
    val sections: Map<StatsSection, List<StatEntry>>,
    val hidden: Set<StatEntry>,
) {
    /** What a section shows: neither what is featured above it nor what is off. */
    fun shownIn(section: StatsSection): List<StatEntry> = sections.getValue(section).filter { it !in featured && it !in hidden }

    fun hiddenIn(section: StatsSection): List<StatEntry> = sections.getValue(section).filter { it in hidden }

    val shown: List<StatEntry> get() = featured + StatsSection.entries.flatMap(::shownIn)

    fun withShown(entry: StatEntry, isShown: Boolean): StatsLayout =
        if (isShown) copy(hidden = hidden - entry) else copy(featured = featured - entry, hidden = hidden + entry)

    /** Featuring a statistic that is off turns it on. */
    fun withFeatured(entry: StatEntry, isFeatured: Boolean): StatsLayout = when {
        !isFeatured -> copy(featured = featured - entry)
        entry in featured -> this
        else -> copy(featured = featured + entry, hidden = hidden - entry)
    }

    /** Puts [entry] where [target] is, when both are in the same list on screen. */
    fun moved(entry: StatEntry, target: StatEntry): StatsLayout {
        if (entry in featured && target in featured) return copy(featured = featured.moved(entry, target))
        val section = StatsSection.entries.firstOrNull { entry in shownIn(it) && target in shownIn(it) } ?: return this
        return copy(sections = sections + (section to sections.getValue(section).moved(entry, target)))
    }

    fun stored() = StoredStatsLayout(
        featured = featured.map { it.id },
        order = StatsSection.entries.flatMap { sections.getValue(it) }.map { it.id },
        hidden = hidden.map { it.id },
    )

    companion object {
        /** The layout before the user changes it, led by [featured]. */
        fun default(featured: List<StatEntry> = DefaultFeatured) =
            StatsLayout(featured, StatsCatalog, AllStats.toSet() - DefaultShown - featured.toSet())

        /**
         * The user's layout. Without one, the figures they had put first on the older page ([legacyPick]) stay
         * first. A name this version does not know is skipped; a statistic newer than the layout is where and
         * as it is by default.
         */
        fun of(stored: StoredStatsLayout?, legacyPick: Set<String>?): StatsLayout {
            if (stored == null) {
                return if (legacyPick == null) default() else default(DailyMetric.entries.filter { it.name in legacyPick }.map(StatEntry::Daily))
            }
            val position = stored.order.withIndex().associate { (index, id) -> id to index }
            val featured = stored.featured.distinct().mapNotNull { id -> AllStats.firstOrNull { it.id == id } }
            val sections = StatsCatalog.mapValues { (_, catalog) ->
                val ordered = catalog.filter { it.id in position }.sortedBy { position.getValue(it.id) }.toMutableList()
                catalog.forEachIndexed { index, entry ->
                    if (entry !in ordered) ordered.add(if (index == 0) 0 else ordered.indexOf(catalog[index - 1]) + 1, entry)
                }
                ordered.toList()
            }
            val hidden = AllStats.filter { if (it.id in position) it.id in stored.hidden else it !in DefaultShown }
            return StatsLayout(featured, sections, hidden.toSet() - featured.toSet())
        }
    }
}

private fun List<StatEntry>.moved(entry: StatEntry, target: StatEntry): List<StatEntry> {
    val to = indexOf(target)
    return (this - entry).toMutableList().apply { add(to, entry) }
}

internal val AllStats: List<StatEntry> = StatsCatalog.values.flatten()

private val DefaultFeatured: List<StatEntry> = listOf(
    StatEntry.Daily(DailyMetric.SLEEP_TIME),
    StatEntry.Daily(DailyMetric.HRV),
    StatEntry.Daily(DailyMetric.RESTING_HEART_RATE),
    StatEntry.Daily(DailyMetric.STEPS),
)

/** What is on before the user changes it: few, and the ones most days have. */
private val DefaultShown: Set<StatEntry> = setOf(
    DailyMetric.SLEEP_SCORE,
    DailyMetric.SLEEP_TIME,
    DailyMetric.RESTORATIVE_SLEEP,
    DailyMetric.SLEEP_CONSISTENCY,
    DailyMetric.RECOVERY,
    DailyMetric.HRV,
    DailyMetric.RESTING_HEART_RATE,
    DailyMetric.OXYGEN_SATURATION,
    DailyMetric.RESPIRATORY_RATE,
    DailyMetric.SKIN_TEMPERATURE,
    DailyMetric.STRAIN,
    DailyMetric.STEPS,
    DailyMetric.CALORIES,
).map(StatEntry::Daily).toSet() + StatEntry.Stress + setOf(
    DashboardWidgetId.WORKOUT,
    DashboardWidgetId.WEEKLY_CARDIO_LOAD,
    DashboardWidgetId.DISTANCE,
    DashboardWidgetId.WEIGHT,
    DashboardWidgetId.BODY_FAT,
    DashboardWidgetId.CALORIES_IN,
    DashboardWidgetId.PROTEIN,
    DashboardWidgetId.HYDRATION,
).map(StatEntry::Tile) + StrapFigure.entries.map(StatEntry::Strap)
