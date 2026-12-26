package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

class DayPlanTest {

    private val today = LocalDate.of(2026, 12, 20)

    @Test fun `the zone goal adds seven days up and an unknown goal does not lower the percent`() {
        val days = (0L..8L).map { DailyMetricValues(today.minusDays(it), mapOf(DailyMetric.HIGH_ZONES to 10.0)) }
        val day = days.first().copy(values = days.first().values + (DailyMetric.STEPS to 4_000.0))
        val plan = dayPlan(day, days, Duration.ofHours(8), stepsGoal = 8_000.0, nightScreen = null)
        val zones = plan.goals.single { it.kind == PlanGoalKind.HIGH_ZONES }
        assertThat(zones.value).isEqualTo(70.0)
        assertThat(zones.done).isFalse()
        // 70 of 75 minutes and half the steps; sleep and screen unknown.
        assertThat(plan.percent).isEqualTo(71)
    }

    @Test fun `a night on the phone fails the screen goal`() {
        val day = DailyMetricValues(today)
        fun screen(value: Boolean) = dayPlan(day, listOf(day), Duration.ofHours(8), 8_000.0, value).goals.last()
        assertThat(screen(true).done).isFalse()
        assertThat(screen(false).done).isTrue()
    }

    private val now = Instant.parse("2026-12-20T15:00:00Z")

    private fun night(date: LocalDate, wake: LocalTime) = date.atTime(wake).toInstant(ZoneOffset.UTC).let { end ->
        SleepData(id = "$date", startTime = end.minusSeconds(8 * 3600), endTime = end, durationMs = 8 * 3_600_000L, source = "test")
    }

    private fun tonight(alarm: Instant?, nights: List<SleepData>) =
        tonightSleep(now, alarm, nights, Duration.ofHours(8), todayStrain = null, zone = ZoneOffset.UTC)

    @Test fun `without an alarm the bedtime comes from the usual wake time`() {
        val nights = listOf(night(today, LocalTime.of(7, 0)), night(today.minusDays(1), LocalTime.of(6, 0)))
        val sleep = tonight(null, nights)!!
        assertThat(sleep.wakeTime).isEqualTo(LocalTime.of(6, 30))
        assertThat(sleep.bedtime).isEqualTo(LocalTime.of(22, 30))
        assertThat(sleep.wakeIsAlarm).isFalse()
    }

    @Test fun `tomorrow's alarm sets the wake time and a later one does not`() {
        val nights = listOf(night(today, LocalTime.of(7, 0)))
        val tomorrow = tonight(Instant.parse("2026-12-21T06:00:00Z"), nights)!!
        assertThat(tomorrow.wakeIsAlarm).isTrue()
        assertThat(tomorrow.bedtime).isEqualTo(LocalTime.of(22, 0))
        assertThat(tonight(Instant.parse("2026-12-22T06:00:00Z"), nights)!!.wakeIsAlarm).isFalse()
        assertThat(tonight(null, emptyList())).isNull()
    }
}
