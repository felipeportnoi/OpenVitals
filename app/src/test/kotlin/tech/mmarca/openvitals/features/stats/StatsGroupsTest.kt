package tech.mmarca.openvitals.features.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

class StatsGroupsTest {

    /** A new dashboard tile must be placed in a group, or left out on purpose. */
    @Test fun `every tile is in exactly one group but for those left out on purpose`() {
        val entries = StatsGroups.flatMap { it.entries }
        val grouped = entries.filterIsInstance<StatEntry.Tile>().map { it.widget } +
            StatsGroups.flatMap { it.links } +
            DailyMetric.entries.mapNotNull { it.detailWidget }

        assertThat(grouped).containsNoDuplicates()
        assertThat(grouped.toSet() + StatsExcludedWidgets).containsExactlyElementsIn(DashboardWidgetId.entries)
        assertThat(grouped.toSet().intersect(StatsExcludedWidgets)).isEmpty()
        assertThat(entries.filterIsInstance<StatEntry.Daily>().map { it.metric }).containsExactlyElementsIn(DailyMetric.entries)
    }

    @Test fun `a figure the user puts first leaves its group, and none is lost`() {
        val (picked, groups) = statsSections(setOf(DailyMetric.STEPS, DailyMetric.HRV))

        assertThat(picked).containsExactly(StatEntry.Daily(DailyMetric.HRV), StatEntry.Daily(DailyMetric.STEPS)).inOrder()
        assertThat(picked + groups.flatMap { it.entries }).containsExactlyElementsIn(StatsGroups.flatMap { it.entries })
    }
}
