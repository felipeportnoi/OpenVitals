package tech.mmarca.openvitals.features.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

class StatsGroupsTest {

    /** A new dashboard tile must be placed in a group, or left out on purpose. */
    @Test fun `every tile is in exactly one group but for those left out on purpose`() {
        val grouped = StatsGroups.flatMap { it.metrics }

        assertThat(grouped).containsNoDuplicates()
        assertThat(grouped.toSet() + StatsExcludedWidgets).containsExactlyElementsIn(DashboardWidgetId.entries)
        assertThat(grouped.toSet().intersect(StatsExcludedWidgets)).isEmpty()
    }
}
