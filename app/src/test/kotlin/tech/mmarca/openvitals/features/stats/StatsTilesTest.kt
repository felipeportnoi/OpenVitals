package tech.mmarca.openvitals.features.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.preferences.UnitSystem
import tech.mmarca.openvitals.features.dashboard.DashboardDailyGoals
import tech.mmarca.openvitals.features.dashboard.DashboardPresentationMapper
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

class StatsTilesTest {

    private val units = UnitFormatter(unitSystemProvider = { UnitSystem.METRIC })
    private val tiles = StatsGroups.flatMap { it.entries }.filterIsInstance<StatEntry.Tile>().map { it.widget }

    private fun values(data: DashboardData): Map<DashboardWidgetId, String> {
        val models = DashboardPresentationMapper.build(data, DashboardDailyGoals(), units, DateTimeFormatterProvider()).widgets
        return tiles.mapNotNull { widget -> tileValue(widget, data, models[widget], units)?.let { widget to it } }.toMap()
    }

    @Test fun `a day with nothing recorded shows no zero as a reading`() {
        assertThat(values(DashboardData(date = LocalDate.now()))).isEmpty()
    }

    @Test fun `what was recorded has a value`() {
        val data = DashboardData(date = LocalDate.now(), hydrationLiters = 1.5, bodyFatPercent = 15.0, bmi = 22.0, avgHeartRateBpm = 70)
        assertThat(values(data).keys).containsExactly(
            DashboardWidgetId.HYDRATION, DashboardWidgetId.BODY_FAT, DashboardWidgetId.BMI, DashboardWidgetId.AVG_HEART_RATE,
        )
    }

    @Test fun `only a figure with a reference that fits the user is rated`() {
        val data = DashboardData(date = LocalDate.now(), hydrationLiters = 1.5, bodyFatPercent = 15.0, bmi = 22.0)
        val man = NormProfile(age = 25, sex = BiologicalSex.MALE)

        assertThat(tileRating(DashboardWidgetId.BMI, data, man)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(tileRating(DashboardWidgetId.BODY_FAT, data, man)).isEqualTo(RatingLevel.GREAT)
        assertThat(tileRating(DashboardWidgetId.BODY_FAT, data, NormProfile(age = null, sex = null))).isNull()
        assertThat(tileRating(DashboardWidgetId.HYDRATION, data, man)).isNull()
        assertThat(tileRating(DashboardWidgetId.VO2_MAX, data, man)).isNull()
    }
}
