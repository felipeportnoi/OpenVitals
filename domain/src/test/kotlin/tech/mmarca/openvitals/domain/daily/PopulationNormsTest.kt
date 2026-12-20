package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.healthcalculations.preferences.BiologicalSex

class PopulationNormsTest {

    private val man19 = NormProfile(age = 19, sex = BiologicalSex.MALE)

    private fun level(metric: NormMetric, value: Double, profile: NormProfile = man19) =
        rateAgainstPopulation(metric, value, profile)?.level

    @Test fun `resting heart rate is better lower, on the YMCA bands for young men`() {
        assertThat(level(NormMetric.RESTING_HEART_RATE, 55.0)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(level(NormMetric.RESTING_HEART_RATE, 62.0)).isEqualTo(RatingLevel.GREAT)
        assertThat(level(NormMetric.RESTING_HEART_RATE, 72.0)).isEqualTo(RatingLevel.OK)
        assertThat(level(NormMetric.RESTING_HEART_RATE, 90.0)).isEqualTo(RatingLevel.VERY_POOR)
    }

    @Test fun `VO2 max is better higher`() {
        assertThat(level(NormMetric.VO2_MAX, 30.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.VO2_MAX, 44.0)).isEqualTo(RatingLevel.OK)
        assertThat(level(NormMetric.VO2_MAX, 55.0)).isEqualTo(RatingLevel.EXCELLENT)
    }

    @Test fun `folded scales have a healthy middle`() {
        assertThat(level(NormMetric.BMI, 22.0)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(level(NormMetric.BMI, 27.0)).isEqualTo(RatingLevel.POOR)
        assertThat(level(NormMetric.BMI, 16.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.SLEEP_HOURS, 8.0)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(level(NormMetric.SLEEP_HOURS, 10.5)).isEqualTo(RatingLevel.OK)
        assertThat(level(NormMetric.SLEEP_HOURS, 5.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.BODY_FAT_PERCENT, 12.0)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(level(NormMetric.SYSTOLIC_PRESSURE, 135.0)).isEqualTo(RatingLevel.POOR)
    }

    @Test fun `steps follow the Tudor-Locke classes`() {
        assertThat(level(NormMetric.DAILY_STEPS, 4_000.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.DAILY_STEPS, 10_000.0)).isEqualTo(RatingLevel.GREAT)
    }

    @Test fun `age and sex tables need a profile they cover`() {
        assertThat(level(NormMetric.VO2_MAX, 44.0, NormProfile(age = 45, sex = BiologicalSex.MALE))).isNull()
        assertThat(level(NormMetric.RESTING_HEART_RATE, 60.0, NormProfile(age = 19, sex = null))).isNull()
        assertThat(level(NormMetric.BODY_FAT_PERCENT, 12.0, NormProfile(age = null, sex = null))).isNull()
        assertThat(level(NormMetric.DAILY_STEPS, 9_000.0, NormProfile(age = null, sex = null))).isEqualTo(RatingLevel.OK)
    }
}
