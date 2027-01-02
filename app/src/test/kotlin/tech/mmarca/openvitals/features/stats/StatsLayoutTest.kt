package tech.mmarca.openvitals.features.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.data.repository.contract.StoredStatsLayout
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

class StatsLayoutTest {

    private val steps = StatEntry.Daily(DailyMetric.STEPS)
    private val hrv = StatEntry.Daily(DailyMetric.HRV)
    private val score = StatEntry.Daily(DailyMetric.SLEEP_SCORE)
    private val consistency = StatEntry.Daily(DailyMetric.SLEEP_CONSISTENCY)
    private val floors = StatEntry.Tile(DashboardWidgetId.FLOORS)

    private fun StatsLayout.readBack() = StatsLayout.of(stored(), legacyPick = null)

    /** A new dashboard tile must be placed in a section, or left out on purpose. */
    @Test fun `every tile is in exactly one section but for those left out on purpose`() {
        val placed = AllStats.mapNotNull {
            when (it) {
                is StatEntry.Tile -> it.widget
                is StatEntry.Link -> it.widget
                else -> null
            }
        } + DailyMetric.entries.mapNotNull { it.detailWidget }

        assertThat(placed).containsNoDuplicates()
        assertThat(placed + StatsExcludedWidgets).containsExactlyElementsIn(DashboardWidgetId.entries)
        assertThat(AllStats.filterIsInstance<StatEntry.Daily>().map { it.metric }).containsExactlyElementsIn(DailyMetric.entries)
        assertThat(AllStats.map { it.id }).containsNoDuplicates()
    }

    @Test fun `no statistic shows twice, whatever is featured`() {
        for (layout in listOf(StatsLayout.default(), StatsLayout.of(null, setOf("HRV", "STEPS")), StatsLayout.default().withFeatured(floors, true))) {
            assertThat(layout.shown).containsNoDuplicates()
            assertThat(layout.shown + StatsSection.entries.flatMap(layout::hiddenIn)).containsExactlyElementsIn(AllStats)
        }
    }

    @Test fun `what the user had put first stays first, until they change the page`() {
        assertThat(StatsLayout.of(null, setOf("STEPS", "HRV", "GONE")).featured).containsExactly(hrv, steps).inOrder()
        assertThat(StatsLayout.of(null, emptySet()).featured).isEmpty()
        assertThat(StatsLayout.of(StatsLayout.default().stored(), setOf("HIGH_ZONES"))).isEqualTo(StatsLayout.default())
    }

    @Test fun `turned off it leaves the page, and comes back where it was`() {
        val before = StatsLayout.default()
        val off = before.withShown(consistency, false)

        assertThat(off.shown).doesNotContain(consistency)
        assertThat(off.hiddenIn(StatsSection.SLEEP)).contains(consistency)
        assertThat(off.withShown(consistency, true)).isEqualTo(before)
        assertThat(before.withShown(hrv, false).featured).doesNotContain(hrv)
    }

    @Test fun `a section with everything off shows nothing`() {
        val layout = StatsCatalog.getValue(StatsSection.BODY).fold(StatsLayout.default()) { it, entry -> it.withShown(entry, false) }
        assertThat(layout.shownIn(StatsSection.BODY)).isEmpty()
    }

    @Test fun `featuring what is off turns it on`() {
        val layout = StatsLayout.default().withFeatured(floors, true)
        assertThat(layout.featured.last()).isEqualTo(floors)
        assertThat(layout.hidden).doesNotContain(floors)
    }

    @Test fun `a move changes the order in its own list alone, and is kept`() {
        val layout = StatsLayout.default().moved(consistency, score).moved(steps, hrv)

        assertThat(layout.shownIn(StatsSection.SLEEP).first()).isEqualTo(consistency)
        assertThat(layout.featured.indexOf(steps)).isLessThan(layout.featured.indexOf(hrv))
        assertThat(layout.moved(consistency, hrv)).isEqualTo(layout)
        assertThat(layout.readBack()).isEqualTo(layout)
    }

    @Test fun `a statistic newer than the stored layout comes as it is by default`() {
        val stored = StatsLayout.default().moved(consistency, score).stored()
        val older = StoredStatsLayout(
            featured = stored.featured + "NO_LONGER_HERE",
            order = stored.order - setOf(score.id, floors.id),
            hidden = stored.hidden - floors.id,
        )
        val layout = StatsLayout.of(older, legacyPick = null)

        assertThat(layout.shownIn(StatsSection.SLEEP)).contains(score)
        assertThat(layout.hidden).contains(floors)
        assertThat(layout.sections.values.flatten()).containsExactlyElementsIn(AllStats)
    }

    @Test fun `only the tiles that are on are read`() {
        val layout = StatsLayout.default()
        assertThat(tileMetrics(layout.shown).size).isLessThan(tileMetrics(AllStats).size)
        assertThat(tileMetrics(layout.withFeatured(floors, true).shown) - tileMetrics(layout.shown)).hasSize(1)
    }
}
