package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.insights.StrengthAnalysis
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData

class DailyHistoryTest {

    private val today = LocalDate.of(2026, 12, 20)
    private val noon = Instant.parse("2026-12-20T12:00:00Z")

    private fun build(
        heartRate: List<HeartRateSample> = emptyList(),
        workouts: List<ExerciseData> = emptyList(),
        sleep: List<SleepData> = emptyList(),
        steps: Map<LocalDate, Long> = emptyMap(),
    ) = buildDailyHistory(
        DailyHistoryInputs(
            dates = listOf(today.minusDays(1), today),
            vitals = { DayVitals(restingHeartRateBpm = 50, strainRestingBpm = 50.0) },
            skinTemperature = mapOf(today to -0.2),
            steps = steps,
            workouts = workouts,
            sleepSessions = sleep,
            heartRate = heartRate,
            heartScale = HeartScale(190, listOf(50, 100, 120, 150, 180)),
            sleepGoal = Duration.ofHours(8),
            zone = ZoneOffset.UTC,
        ),
    ).last().metrics

    @Test fun `zone minutes and strength land on their day`() {
        val samples = (0L..30L).map { HeartRateSample(noon.plusSeconds(it * 60), if (it < 10) 155 else 110, "test") }
        val lifting = ExerciseData(
            id = "w",
            title = null,
            exerciseType = StrengthAnalysis.EXERCISE_TYPES.first(),
            startTime = noon,
            endTime = noon.plusSeconds(1800),
            durationMs = 1_800_000,
            source = "test",
        )
        val day = build(heartRate = samples, workouts = listOf(lifting, lifting.copy(exerciseType = 0)))
        assertThat(day[DailyMetric.HIGH_ZONES]).isWithin(0.6).of(10.0)
        assertThat(day[DailyMetric.MODERATE_ZONES]).isWithin(0.6).of(20.0)
        assertThat(day[DailyMetric.STRENGTH_TIME]).isEqualTo(30.0)
    }

    @Test fun `nothing recorded is missing and not zero, but a temperature below its baseline is a value`() {
        val day = build(steps = mapOf(today to 0L))
        assertThat(day[DailyMetric.STEPS]).isNull()
        assertThat(day[DailyMetric.STRAIN]).isNull()
        assertThat(day[DailyMetric.SLEEP_SCORE]).isNull()
        assertThat(day[DailyMetric.SKIN_TEMPERATURE]).isEqualTo(-0.2)
    }

    @Test fun `a night gives its hours, need share and mark`() {
        val end = Instant.parse("2026-12-20T07:00:00Z")
        val day = build(
            sleep = listOf(SleepData("n", end.minusSeconds(6 * 3600), end, 6 * 3_600_000L, "test")),
        )
        assertThat(day[DailyMetric.SLEEP_TIME]).isEqualTo(360.0)
        assertThat(day[DailyMetric.SLEEP_VS_NEED]).isEqualTo(75.0)
        assertThat(day[DailyMetric.SLEEP_SCORE]).isNotNull()
    }
}
