package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

class TonightSleepTest {

    private val today = LocalDate.of(2026, 12, 20)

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
