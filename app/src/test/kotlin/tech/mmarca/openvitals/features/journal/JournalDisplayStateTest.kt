package tech.mmarca.openvitals.features.journal

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import org.junit.Test
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.JournalSource
import tech.mmarca.openvitals.domain.daily.JournalValue

class JournalDisplayStateTest {

    private val day = LocalDate.of(2026, 12, 14)

    @Test fun `the day's rows take the newest answer by hand over what was detected`() {
        val display = buildJournalDisplay(
            JournalInputs(
                selectedDate = day,
                windowDates = listOf(day),
                answers = listOf(
                    JournalAnswer(day, JournalFactor.WORKOUT, false, Instant.ofEpochSecond(1)),
                    JournalAnswer(day, JournalFactor.ALCOHOL, true, Instant.ofEpochSecond(1)),
                    JournalAnswer(day, JournalFactor.ALCOHOL, null, Instant.ofEpochSecond(2)),
                ),
                detected = { _, factor -> if (factor == JournalFactor.WORKOUT) true else null },
                recoveryByDate = mapOf(day.plusDays(1) to 60),
            ),
        )

        val rows = display.rows.associate { it.factor to it.value }
        assertThat(rows[JournalFactor.WORKOUT]).isEqualTo(JournalValue(false, JournalSource.MANUAL))
        assertThat(rows[JournalFactor.ALCOHOL]).isNull()
        assertThat(rows[JournalFactor.LATE_CAFFEINE]).isNull()
        assertThat(display.daysWithRecovery).isEqualTo(1)
        assertThat(display.impacts.first { it.factor == JournalFactor.WORKOUT }.daysWithout).isEqualTo(1)
    }
}
