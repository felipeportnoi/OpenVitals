package tech.mmarca.openvitals.features.journal

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.JournalImpact
import tech.mmarca.openvitals.domain.daily.JournalValue
import tech.mmarca.openvitals.domain.daily.journalImpacts
import tech.mmarca.openvitals.domain.daily.latestByDayAndFactor
import tech.mmarca.openvitals.domain.daily.resolveJournalValue

/** One question on the selected day: its value, and whether the user answered it by hand. */
@Immutable
data class JournalRow(
    val factor: JournalFactor,
    val value: JournalValue?,
)

@Immutable
data class JournalDisplay(
    val rows: List<JournalRow>,
    val impacts: List<JournalImpact>,
    /** Days with a recovery the next morning, over the whole window. */
    val daysWithRecovery: Int,
)

/** What the journal screen reads for its window, before any of it is combined. */
data class JournalInputs(
    val selectedDate: LocalDate,
    val windowDates: List<LocalDate>,
    val answers: List<JournalAnswer>,
    val detected: (LocalDate, JournalFactor) -> Boolean?,
    val recoveryByDate: Map<LocalDate, Int>,
)

/** The selected day's rows and the window's impacts: an answer by hand wins over a detected value. */
fun buildJournalDisplay(inputs: JournalInputs): JournalDisplay {
    val latest = inputs.answers.latestByDayAndFactor()
    val valueOf = { date: LocalDate, factor: JournalFactor ->
        resolveJournalValue(manual = latest[date to factor]?.value, detected = inputs.detected(date, factor))
    }
    return JournalDisplay(
        rows = JournalFactor.entries.map { JournalRow(it, valueOf(inputs.selectedDate, it)) },
        impacts = journalImpacts(inputs.windowDates, valueOf, inputs.recoveryByDate),
        daysWithRecovery = inputs.windowDates.count { inputs.recoveryByDate.containsKey(it.plusDays(1)) },
    )
}
