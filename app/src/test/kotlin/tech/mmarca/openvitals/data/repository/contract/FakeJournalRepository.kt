package tech.mmarca.openvitals.data.repository.contract

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor

/** In-memory journal answers, with the real one's rules: one per day and question, a merge keeps the newer edit. */
class FakeJournalRepository : JournalRepository {
    val stored = mutableMapOf<Pair<LocalDate, JournalFactor>, JournalAnswer>()
    private val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    override fun changes(): Flow<Unit> = changed

    override suspend fun answersBetween(first: LocalDate, last: LocalDate): List<JournalAnswer> =
        stored.values.filter { !it.date.isBefore(first) && !it.date.isAfter(last) }.sortedBy { it.date }

    override suspend fun answer(date: LocalDate, factor: JournalFactor, value: Boolean?, now: Instant) {
        stored[date to factor] = JournalAnswer(date, factor, value, now)
        changed.tryEmit(Unit)
    }

    override suspend fun merge(answer: JournalAnswer): Boolean {
        val current = stored[answer.date to answer.factor]
        if (current != null && !answer.updatedAt.isAfter(current.updatedAt)) return false
        stored[answer.date to answer.factor] = answer
        changed.tryEmit(Unit)
        return true
    }
}
