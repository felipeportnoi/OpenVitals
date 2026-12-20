package tech.mmarca.openvitals.features.areas

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.domain.model.DashboardData

class AreaDisplayTest {

    private val youngMan = NormProfile(age = 19, sex = BiologicalSex.MALE)
    private val today = LocalDate.of(2026, 12, 20)

    @Test fun `heart tab rates resting heart rate and VO2 max against young men`() {
        val data = DashboardData(date = today, restingHeartRateBpm = 58, latestVo2Max = 44.0, hrvRmssdMs = 60.0)

        val cards = buildAreaDisplay(AreaTab.HEART_RECOVERY, data, youngMan).cards.associateBy { it.metric }

        val rhr = cards.getValue(AreaMetric.RESTING_HEART_RATE)
        assertThat(rhr.rating?.level).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(rhr.comparisonRes).isEqualTo(R.string.area_compare_men_young)
        assertThat(rhr.tipRes).isEqualTo(R.string.area_tip_rhr_good)
        assertThat(cards.getValue(AreaMetric.VO2_MAX).rating?.level).isEqualTo(RatingLevel.OK)
        assertThat(cards.getValue(AreaMetric.HRV).rating).isNull()
        assertThat(cards.getValue(AreaMetric.SPO2).value).isNull()
    }

    @Test fun `an age-dependent metric without a profile asks for one`() {
        val data = DashboardData(date = today, restingHeartRateBpm = 58)

        val card = buildAreaDisplay(AreaTab.HEART_RECOVERY, data, NormProfile(null, null)).cards.first()

        assertThat(card.needsProfile).isTrue()
        assertThat(card.rating).isNull()
    }

    @Test fun `weight is rated through its BMI and steps through the step classes`() {
        val data = DashboardData(date = today, weightKg = 70.0, bmi = 22.0, steps = 4_000)

        val body = buildAreaDisplay(AreaTab.BODY_NUTRITION, data, youngMan).cards.first()
        val steps = buildAreaDisplay(AreaTab.ACTIVITY, data, youngMan).cards.first()

        assertThat(body.secondary).isEqualTo(22.0)
        assertThat(body.rating?.level).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(steps.rating?.level).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(steps.tipRes).isEqualTo(R.string.area_tip_steps_bad)
    }

    @Test fun `each tab shows at most four main metrics`() {
        AreaTab.entries.forEach { assertThat(it.metrics.size).isAtMost(4) }
    }

    @Test fun `age comes from the birth year`() {
        assertThat(normProfileOf(BodyProfile(birthYear = 2007, sex = BiologicalSex.MALE), today))
            .isEqualTo(youngMan)
    }

    @Test fun `the marker sits inside its band and stops at the edges`() {
        val scale = buildAreaDisplay(AreaTab.ACTIVITY, DashboardData(date = today, steps = 8_750), youngMan)
            .cards.first().rating!!.scale

        assertThat(scale.positionOf(8_750.0)).isWithin(1e-4f).of(0.5f)
        assertThat(scale.positionOf(0.0)).isEqualTo(0f)
        assertThat(scale.positionOf(1e6)).isEqualTo(1f)
        assertThat(scale.bandLevels().first()).isEqualTo(RatingLevel.VERY_POOR)
    }
}
