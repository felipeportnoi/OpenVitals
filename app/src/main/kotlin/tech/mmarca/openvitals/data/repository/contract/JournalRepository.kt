package tech.mmarca.openvitals.data.repository.contract

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor

/** The journal's answers, one per day and question. They live in Room: they are the app's own. */
interface JournalRepository {
    /** Emits after every change, whoever made it: the screen or a sync. */
    fun changes(): Flow<Unit>

    /** Every answer from [first] to [last], both included, taken-back ones too. */
    suspend fun answersBetween(first: LocalDate, last: LocalDate): List<JournalAnswer>

    /** Records [value] as the answer to [factor] on [date]; null takes the answer back. */
    suspend fun answer(date: LocalDate, factor: JournalFactor, value: Boolean?, now: Instant)

    /** Takes another phone's [answer] when it is the newer edit of its day and question, and says whether it did. */
    suspend fun merge(answer: JournalAnswer): Boolean
}
