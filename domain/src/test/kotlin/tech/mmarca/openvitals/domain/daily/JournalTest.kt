package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test

class JournalTest {

    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 14)

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(hour, 0).toInstant(zone)

    @Test fun `a workout is detected on the day it starts and its absence counts as none`() {
        val detect = detectJournalFactors(listOf(at(day, 18)), emptyList(), zone)
        assertThat(detect(day, JournalFactor.WORKOUT)).isTrue()
        assertThat(detect(day.plusDays(1), JournalFactor.WORKOUT)).isFalse()
    }

    @Test fun `late caffeine needs a drink logged, only morning drinks mean none, no drinks mean unknown`() {
        val detect = detectJournalFactors(
            workoutStarts = emptyList(),
            caffeineTimes = listOf(at(day, 8), at(day, 15), at(day.plusDays(1), 9)),
            zone = zone,
        )
        assertThat(detect(day, JournalFactor.LATE_CAFFEINE)).isTrue()
        assertThat(detect(day.plusDays(1), JournalFactor.LATE_CAFFEINE)).isFalse()
        assertThat(detect(day.plusDays(2), JournalFactor.LATE_CAFFEINE)).isNull()
        assertThat(detect(day, JournalFactor.NIGHT_SCREEN)).isNull()
    }

    @Test fun `an answer by hand wins over a detected value, and a taken-back answer falls back`() {
        assertThat(resolveJournalValue(manual = false, detected = true))
            .isEqualTo(JournalValue(false, JournalSource.MANUAL))
        assertThat(resolveJournalValue(manual = null, detected = true))
            .isEqualTo(JournalValue(true, JournalSource.DETECTED))
        assertThat(resolveJournalValue(manual = null, detected = null)).isNull()
    }

    @Test fun `the newest answer per day and factor is kept`() {
        val old = JournalAnswer(day, JournalFactor.ALCOHOL, true, Instant.ofEpochSecond(1))
        val new = old.copy(value = null, updatedAt = Instant.ofEpochSecond(2))
        assertThat(listOf(new, old).latestByDayAndFactor()).containsExactly(day to JournalFactor.ALCOHOL, new)
    }

    @Test fun `impacts compare the next morning's recovery and need three days a side`() {
        val dates = (0L until 8L).map { day.plusDays(it) }
        // Screens on the first four nights, followed by low mornings.
        val values = { date: LocalDate, factor: JournalFactor ->
            if (factor == JournalFactor.NIGHT_SCREEN) {
                JournalValue(dates.indexOf(date) < 4, JournalSource.MANUAL)
            } else if (factor == JournalFactor.ALCOHOL && date == day) {
                JournalValue(true, JournalSource.MANUAL)
            } else {
                null
            }
        }
        val recovery = dates.associate { date -> date.plusDays(1) to if (dates.indexOf(date) < 4) 40 else 70 }

        val impacts = journalImpacts(dates, values, recovery).associateBy { it.factor }

        val screen = impacts.getValue(JournalFactor.NIGHT_SCREEN)
        assertThat(screen.daysWith).isEqualTo(4)
        assertThat(screen.daysWithout).isEqualTo(4)
        assertThat(screen.differencePoints).isEqualTo(-30)
        val alcohol = impacts.getValue(JournalFactor.ALCOHOL)
        assertThat(alcohol.daysWith).isEqualTo(1)
        assertThat(alcohol.differencePoints).isNull()
    }

    @Test fun `storage keys round trip`() {
        JournalFactor.entries.forEach { assertThat(JournalFactor.fromStorageKey(it.storageKey)).isEqualTo(it) }
        assertThat(JournalFactor.fromStorageKey("unknown")).isNull()
    }
}
