package tech.mmarca.openvitals.domain.daily

import tech.mmarca.healthcalculations.model.mergeSleepSessions
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

class SleepDaysTest {

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val day = LocalDate.of(2027, 1, 2)
    private val eve = day.minusDays(1)

    @Test fun `a night is the day's whatever the hour it began`() {
        val nights = listOf(
            sleep(eve, "19:00", day, "03:00"),
            sleep(eve, "23:00", day, "07:00"),
            sleep(day, "00:00", day, "08:00"),
            sleep(day, "03:00", day, "14:00"),
            sleep(day, "05:00", day, "12:30"),
            sleep(day, "10:40", day, "17:00"),
        )
        for (night in nights) {
            val days = sleepDays(listOf(night), zone)
            assertEquals(setOf(day), days.keys)
            assertEquals(night, days.getValue(day).night)
            assertTrue(days.getValue(day).naps.isEmpty())
        }
    }

    @Test fun `an afternoon nap and an evening one stay naps of their day`() {
        val night = sleep(eve, "23:30", day, "07:00")
        val lunch = sleep(day, "09:30", day, "10:20")
        val afternoon = sleep(day, "15:00", day, "16:30")
        val evening = sleep(day, "20:00", day, "20:45")
        val next = sleep(day, "22:45", day.plusDays(1), "06:30")

        val days = sleepDays(listOf(next, afternoon, night, evening, lunch), zone)

        assertEquals(night, days.getValue(day).night)
        assertEquals(listOf(lunch, afternoon, evening), days.getValue(day).naps)
        assertEquals(next, days.getValue(day.plusDays(1)).night)
        assertTrue(days.getValue(day.plusDays(1)).naps.isEmpty())
    }

    @Test fun `a night slept in two is one night`() {
        val first = sleep(eve, "23:00", day, "02:00")
        val second = sleep(day, "04:30", day, "08:00")

        val result = sleepDays(listOf(second, first), zone).getValue(day)

        assertEquals(first.startTime, result.night?.startTime)
        assertEquals(second.endTime, result.night?.endTime)
        assertEquals(Duration.ofMinutes(390).toMillis(), result.night?.durationMs)
        assertEquals("daily:$day", result.night?.id)
        assertEquals(listOf(first, second), result.nightSessions)
    }

    @Test fun `a night two apps wrote counts once`() {
        val one = sleep(eve, "22:00", day, "06:00")
        val other = sleep(eve, "22:05", day, "06:05").copy(source = "another app")

        val night = sleepDays(mergeSleepSessions(listOf(one, other)), zone).getValue(day).night

        assertEquals(Duration.ofHours(8).toMillis(), night?.durationMs)
    }

    @Test fun `going back to bed within the hour is the same night`() {
        val first = sleep(day, "05:00", day, "10:30")
        val second = sleep(day, "11:00", day, "12:00")

        assertEquals(second.endTime, sleepDays(listOf(first, second), zone).getValue(day).night?.endTime)
    }

    @Test fun `a day with too little sleep has no night, and its nap is kept`() {
        val nap = sleep(day, "15:00", day, "15:40")

        val result = sleepDays(listOf(nap), zone).getValue(day)

        assertNull(result.night)
        assertEquals(listOf(nap), result.naps)
        assertTrue(mainSleepPerNight(listOf(nap), zone).isEmpty())
        assertTrue(sleepDays(emptyList(), zone).isEmpty())
    }

    @Test fun `a night belongs to the day of the place it ended in`() {
        // Woke at 00:30 in Lisbon, 21:30 of the day before at home.
        val night = sleep(eve, "14:00", eve, "21:30").copy(endZoneOffset = ZoneOffset.UTC)

        assertEquals(setOf(day), sleepDays(listOf(night), zone).keys)
    }

    @Test fun `every session is in one day and once`() {
        val sessions = (0L..20L).flatMap { n ->
            val start = day.plusDays(n).atTime((n * 7 % 24).toInt(), 20).atZone(zone).toInstant()
            listOf(session(start, Duration.ofHours(4 + n % 5)), session(start.plus(Duration.ofHours(12)), Duration.ofMinutes(50)))
        }

        val filed = sleepDays(sessions, zone).values.flatMap { it.nightSessions + it.naps }

        assertEquals(sessions.sortedBy { it.startTime }, filed.sortedBy { it.startTime })
    }

    @Test fun `overnight readings start with the night, or at six the evening before`() {
        val night = sleep(day, "03:00", day, "11:00")

        assertEquals(night.startTime, nightStart(day, night, zone))
        assertEquals(at(eve, "18:00"), nightStart(day, null, zone))
    }

    private fun at(date: LocalDate, time: String): Instant = LocalDateTime.parse("${date}T$time").atZone(zone).toInstant()

    private fun sleep(from: LocalDate, start: String, to: LocalDate, end: String): SleepData =
        at(from, start).let { session(it, Duration.between(it, at(to, end))) }

    private fun session(start: Instant, length: Duration) = SleepData(
        id = start.toString(),
        startTime = start,
        endTime = start.plus(length),
        durationMs = length.toMillis(),
        source = "strap",
    )
}
