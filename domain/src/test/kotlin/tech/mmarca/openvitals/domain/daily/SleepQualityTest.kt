package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage

class SleepQualityTest {

    private val utc = ZoneOffset.UTC

    @Test fun `restorative share is deep plus REM over the time asleep`() {
        val start = Instant.parse("2026-12-19T23:00:00Z")
        val night = night(
            start,
            hours = 8,
            stages = listOf(
                SleepStage(start, start.plusSeconds(4 * 3600), SleepStage.STAGE_LIGHT),
                SleepStage(start.plusSeconds(4 * 3600), start.plusSeconds(5 * 3600), SleepStage.STAGE_DEEP),
                SleepStage(start.plusSeconds(5 * 3600), start.plusSeconds(7 * 3600), SleepStage.STAGE_REM),
                SleepStage(start.plusSeconds(7 * 3600), start.plusSeconds(8 * 3600), SleepStage.STAGE_AWAKE),
            ),
        )
        // 60 deep + 120 REM over 420 asleep; the awake hour does not count.
        assertThat(restorativeSleepPercent(night)).isWithin(1e-9).of(180.0 * 100 / 420)
    }

    @Test fun `a night without stages has no restorative share`() {
        val start = Instant.parse("2026-12-19T23:00:00Z")
        assertThat(restorativeSleepPercent(night(start, hours = 8))).isNull()
        val generic = night(start, 8, listOf(SleepStage(start, start.plusSeconds(8 * 3600), SleepStage.STAGE_SLEEPING)))
        assertThat(restorativeSleepPercent(generic)).isNull()
    }

    @Test fun `midpoints either side of midnight are close, not a day apart`() {
        // Midpoints alternate 23:45 and 00:15: 15 minutes either side of midnight.
        val nights = (0 until 6).map { day ->
            val start = Instant.parse("2026-12-10T19:45:00Z").plusSeconds(day * 86_400L + if (day % 2 == 0) 0 else 1800)
            night(start, hours = 8)
        }
        assertThat(sleepMidpointSpreadMinutes(nights, utc)).isWithin(1e-6).of(15.0)
    }

    @Test fun `the same midpoint every night has no spread`() {
        val nights = (0 until 7).map { night(Instant.parse("2026-12-10T23:00:00Z").plusSeconds(it * 86_400L), 7) }
        assertThat(sleepMidpointSpreadMinutes(nights, utc)).isWithin(1e-6).of(0.0)
    }

    @Test fun `fewer than four nights are too few`() {
        val nights = (0 until 3).map { night(Instant.parse("2026-12-10T23:00:00Z").plusSeconds(it * 86_400L), 7) }
        assertThat(sleepMidpointSpreadMinutes(nights, utc)).isNull()
    }

    @Test fun `figures take last night and the main sleep of each night`() {
        val sessions = (0 until 5).map { night(Instant.parse("2026-12-15T23:00:00Z").plusSeconds(it * 86_400L), 7) } +
            night(Instant.parse("2026-12-19T13:00:00Z"), hours = 1)
        val figures = sleepQualityFigures(sessions, LocalDate.of(2026, 12, 20), utc)
        assertThat(figures.hasLastNight).isTrue()
        assertThat(figures.restorativePercent).isNull()
        assertThat(figures.midpointSpreadMinutes).isWithin(1e-6).of(0.0)

        val noLastNight = sleepQualityFigures(sessions.dropLast(2), LocalDate.of(2026, 12, 20), utc)
        assertThat(noLastNight.hasLastNight).isFalse()
    }

    @Test fun `regularity is better lower and the restorative share better higher`() {
        fun level(metric: NormMetric, value: Double) =
            rateAgainstPopulation(metric, value, NormProfile(age = null, sex = null))?.level
        assertThat(level(NormMetric.SLEEP_REGULARITY, 20.0)).isEqualTo(RatingLevel.EXCELLENT)
        assertThat(level(NormMetric.SLEEP_REGULARITY, 50.0)).isEqualTo(RatingLevel.OK)
        assertThat(level(NormMetric.SLEEP_REGULARITY, 90.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.RESTORATIVE_SLEEP_PERCENT, 20.0)).isEqualTo(RatingLevel.VERY_POOR)
        assertThat(level(NormMetric.RESTORATIVE_SLEEP_PERCENT, 42.0)).isEqualTo(RatingLevel.GREAT)
    }

    private fun night(start: Instant, hours: Long, stages: List<SleepStage> = emptyList()) = SleepData(
        id = start.toString(),
        startTime = start,
        endTime = start.plusSeconds(hours * 3600),
        durationMs = hours * 3_600_000L,
        source = "test",
        stages = stages,
    )
}
