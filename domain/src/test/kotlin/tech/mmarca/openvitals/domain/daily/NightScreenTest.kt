package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

class NightScreenTest {

    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 14)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).toInstant(zone)

    private fun on(time: Instant) = ScreenStateChange(time, interactive = true)
    private fun off(time: Instant) = ScreenStateChange(time, interactive = false)

    private fun sleep(start: Instant, hours: Long = 8) = SleepData(
        id = start.toString(),
        startTime = start,
        endTime = start.plusSeconds(hours * 3600),
        durationMs = hours * 3_600_000L,
        source = "test",
    )

    /** Sleep at 23:00 on [day], with the screen on for [minutes] from 22:10. */
    private fun minutesBeforeSleep(minutes: Long): Map<LocalDate, Long> {
        val screenOn = at(day, 22, 10)
        return nightScreenMinutesByEvening(
            sleepSessions = listOf(sleep(at(day, 23))),
            changes = listOf(off(at(day, 18)), on(screenOn), off(screenOn.plus(Duration.ofMinutes(minutes)))),
            zone = zone,
        )
    }

    @Test fun `thirty minutes of screen make a screen night, twenty-nine do not`() {
        val detectAt30 = detectJournalFactors(emptyList(), emptyList(), zone, minutesBeforeSleep(30))
        val detectAt29 = detectJournalFactors(emptyList(), emptyList(), zone, minutesBeforeSleep(29))
        assertThat(detectAt30(day, JournalFactor.NIGHT_SCREEN)).isTrue()
        assertThat(detectAt29(day, JournalFactor.NIGHT_SCREEN)).isFalse()
        assertThat(NightScreenMinutes).isEqualTo(30L)
        assertThat(isNightScreen(NightScreenMinutes - 1)).isFalse()
    }

    @Test fun `a sleep starting after midnight belongs to the evening before`() {
        val start = at(day.plusDays(1), 0, 30)
        assertThat(journalEveningOf(start, zone)).isEqualTo(day)
        assertThat(journalEveningOf(at(day, 21), zone)).isEqualTo(day)
        val minutes = nightScreenMinutesByEvening(
            sleepSessions = listOf(sleep(start)),
            changes = listOf(on(at(day, 23, 40)), off(at(day.plusDays(1), 0, 20))),
            zone = zone,
        )
        assertThat(minutes).containsExactly(day, 40L)
    }

    @Test fun `no sleep means nothing is detected`() {
        val minutes = nightScreenMinutesByEvening(emptyList(), listOf(on(at(day, 22))), zone)
        assertThat(minutes).isEmpty()
        val detect = detectJournalFactors(emptyList(), emptyList(), zone, minutes)
        assertThat(detect(day, JournalFactor.NIGHT_SCREEN)).isNull()
    }

    @Test fun `no screen events near the night means nothing is detected`() {
        val minutes = nightScreenMinutesByEvening(listOf(sleep(at(day, 23))), listOf(on(at(day, 2))), zone)
        assertThat(minutes).isEmpty()
    }

    @Test fun `a screen already on when the window opens counts from the window start`() {
        // On since 21:00, off at 22:20: twenty minutes fall inside 22:00 to 23:00.
        val fromLookback = screenOnDuration(listOf(on(at(day, 21)), off(at(day, 22, 20))), at(day, 22), at(day, 23))
        assertThat(fromLookback).isEqualTo(Duration.ofMinutes(20))
        // No change before the window, but the first inside turns it off: it was on.
        val inferred = screenOnDuration(listOf(off(at(day, 22, 5))), at(day, 22), at(day, 23))
        assertThat(inferred).isEqualTo(Duration.ofMinutes(5))
        // Still on when sleep starts: clipped at the window end.
        val stillOn = screenOnDuration(listOf(on(at(day, 22, 50))), at(day, 22), at(day, 23))
        assertThat(stillOn).isEqualTo(Duration.ofMinutes(10))
    }
}
