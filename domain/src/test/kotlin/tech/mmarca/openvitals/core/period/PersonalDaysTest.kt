package tech.mmarca.openvitals.core.period

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.domain.daily.personalDays

/** When a day begins, for nights begun at any hour and for none. */
class PersonalDaysTest {

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val monday = LocalDate.of(2026, 9, 14)
    private val tuesday = monday.plusDays(1)
    private val afterwards = at("2026-09-30T12:00")

    private fun at(text: String, zone: ZoneId = this.zone): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun sleep(from: String, to: String, zone: ZoneId = this.zone) = SleepData(
        id = from,
        startTime = at(from, zone),
        endTime = at(to, zone),
        durationMs = Duration.between(at(from, zone), at(to, zone)).toMillis(),
        stages = emptyList(),
        source = "test",
    )

    /** Monday's night is always there: sleep is tracked. */
    private fun days(vararg sessions: SleepData, turn: DayTurn = DayTurn.WHEN_I_SLEEP) =
        personalDays(listOf(sleep("2026-09-13T23:00", "2026-09-14T07:00")) + sessions, turn, zone)

    private fun startOfTuesday(vararg sessions: SleepData) = days(*sessions).startOf(tuesday, zone, afterwards)

    @Test
    fun `a day begins at midnight for who sleeps before it`() {
        assertThat(startOfTuesday(sleep("2026-09-14T23:00", "2026-09-15T07:00"))).isEqualTo(at("2026-09-15T00:00"))
    }

    @Test
    fun `a day begins with the night, at the whole hour after it`() {
        assertThat(startOfTuesday(sleep("2026-09-15T00:30", "2026-09-15T08:00"))).isEqualTo(at("2026-09-15T01:00"))
        assertThat(startOfTuesday(sleep("2026-09-15T03:00", "2026-09-15T10:00"))).isEqualTo(at("2026-09-15T03:00"))
        assertThat(startOfTuesday(sleep("2026-09-15T05:00", "2026-09-15T11:00"))).isEqualTo(at("2026-09-15T05:00"))
    }

    @Test
    fun `a day begins at six at the latest, slept or not`() {
        assertThat(startOfTuesday(sleep("2026-09-15T07:00", "2026-09-15T14:00"))).isEqualTo(at("2026-09-15T06:00"))
        assertThat(startOfTuesday()).isEqualTo(at("2026-09-15T06:00"))
    }

    @Test
    fun `days nobody tracked sleep on go from midnight to midnight`() {
        val later = monday.plusDays(10)
        assertThat(days().startOf(later, zone, afterwards)).isEqualTo(later.atStartOfDay(zone).toInstant())
        assertThat(PersonalDays().startOf(tuesday, zone, afterwards)).isEqualTo(at("2026-09-15T00:00"))
    }

    @Test
    fun `a nap after midnight does not turn the day`() {
        val nap = sleep("2026-09-15T00:10", "2026-09-15T00:50")
        assertThat(days(nap).today(at("2026-09-15T01:30"), zone)).isEqualTo(monday)
        assertThat(startOfTuesday(nap, sleep("2026-09-15T04:00", "2026-09-15T11:00"))).isEqualTo(at("2026-09-15T04:00"))
    }

    @Test
    fun `awake after midnight it is still yesterday, until six`() {
        val awake = days()
        assertThat(awake.today(at("2026-09-14T23:59"), zone)).isEqualTo(monday)
        assertThat(awake.today(at("2026-09-15T00:30"), zone)).isEqualTo(monday)
        assertThat(awake.today(at("2026-09-15T05:59"), zone)).isEqualTo(monday)
        assertThat(awake.today(at("2026-09-15T06:00"), zone)).isEqualTo(tuesday)
    }

    @Test
    fun `which day it is waits for the sleep in the small hours alone`() {
        assertThat(PersonalDays().isTodayUnknown(at("2026-09-15T00:30"), zone)).isTrue()
        assertThat(PersonalDays().isTodayUnknown(at("2026-09-15T06:00"), zone)).isFalse()
        assertThat(PersonalDays.Calendar.isTodayUnknown(at("2026-09-15T00:30"), zone)).isFalse()
        assertThat(days().isTodayUnknown(at("2026-09-15T00:30"), zone)).isFalse()
    }

    @Test
    fun `before midnight today ends at midnight`() {
        assertThat(days().endOf(monday, zone, at("2026-09-14T22:00"))).isEqualTo(at("2026-09-15T00:00"))
    }

    @Test
    fun `sleep that comes late or is corrected moves what came before it`() {
        val walk = at("2026-09-15T00:20")
        assertThat(days().dayOf(walk, zone, afterwards)).isEqualTo(monday)
        assertThat(days(sleep("2026-09-14T23:30", "2026-09-15T07:00")).dayOf(walk, zone, afterwards)).isEqualTo(tuesday)
        assertThat(days(sleep("2026-09-15T01:00", "2026-09-15T07:00")).dayOf(walk, zone, afterwards)).isEqualTo(monday)
    }

    @Test
    fun `at midnight by choice, whatever the sleep`() {
        val days = days(sleep("2026-09-15T03:00", "2026-09-15T10:00"), turn = DayTurn.AT_MIDNIGHT)
        assertThat(days.startOf(tuesday, zone, afterwards)).isEqualTo(at("2026-09-15T00:00"))
    }

    @Test
    fun `the same night turns the day elsewhere by the clock there`() {
        val night = sleep("2026-09-15T00:30", "2026-09-15T08:00")
        val lisbon = ZoneId.of("Europe/Lisbon")
        // Half past four in Lisbon.
        assertThat(days(night).startOf(tuesday, lisbon, afterwards)).isEqualTo(at("2026-09-15T05:00", lisbon))
    }

    @Test
    fun `every moment is in one day, through both changes of the clock`() {
        val newYork = ZoneId.of("America/New_York")
        for (change in listOf(LocalDate.of(2026, 3, 8), LocalDate.of(2026, 11, 1))) {
            val nights = (-3L..3L).associate { offset ->
                val day = change.plusDays(offset)
                day to day.atStartOfDay(newYork).toInstant().plus(Duration.ofMinutes(100 + 40 * offset))
            }
            val days = PersonalDays(nights)
            val now = change.plusDays(20).atStartOfDay(newYork).toInstant()
            val first = change.minusDays(3)
            val last = change.plusDays(2)
            val start = days.startOf(first, newYork, now)
            val end = days.endOf(last, newYork, now)
            val records = generateSequence(start) { it.plus(Duration.ofMinutes(7)) }.takeWhile { it < end }.toList()

            val byDay = records.groupingBy { days.dayOf(it, newYork, now) }.eachCount()

            assertThat(byDay.keys).containsExactlyElementsIn(generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList())
            assertThat(byDay.values.sum()).isEqualTo(records.size)
            byDay.forEach { (day, count) ->
                assertThat(count).isEqualTo(records.count { it >= days.startOf(day, newYork, now) && it < days.endOf(day, newYork, now) })
            }
        }
    }
}
