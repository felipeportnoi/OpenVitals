package tech.mmarca.openvitals.data.repository

import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.core.performance.DefaultDispatcherProvider
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.data.local.journal.JournalAnswerDao
import tech.mmarca.openvitals.data.local.journal.JournalAnswerEntity
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor

@Singleton
class JournalRepositoryImpl @Inject constructor(
    private val dao: JournalAnswerDao,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) : JournalRepository {

    override fun changes(): Flow<Unit> = dao.observeEdits().drop(1).map { }

    override suspend fun answersBetween(first: LocalDate, last: LocalDate): List<JournalAnswer> =
        withContext(dispatchers.io) {
            dao.between(first.toEpochDay(), last.toEpochDay()).mapNotNull { it.toAnswer() }
        }

    override suspend fun answer(date: LocalDate, factor: JournalFactor, value: Boolean?, now: Instant) =
        withContext(dispatchers.io) {
            val stored = dao.byKey(date.toEpochDay(), factor.storageKey)
            // Nothing to write when the answer is already that, or there is none to take back.
            if (stored?.answer == value && (stored != null || value == null)) return@withContext
            dao.replace(listOf(JournalAnswer(date, factor, value, now).toEntity()))
        }

    override suspend fun merge(answer: JournalAnswer): Boolean = withContext(dispatchers.io) {
        val stored = dao.byKey(answer.date.toEpochDay(), answer.factor.storageKey)
        if (stored != null && answer.updatedAt.toEpochMilli() <= stored.updatedAtMillis) return@withContext false
        dao.replace(listOf(answer.toEntity()))
        true
    }
}

/** Null for a question this build does not know, which a newer phone may have sent. */
internal fun JournalAnswerEntity.toAnswer(): JournalAnswer? =
    JournalFactor.fromStorageKey(factor)?.let { known ->
        JournalAnswer(LocalDate.ofEpochDay(epochDay), known, answer, Instant.ofEpochMilli(updatedAtMillis))
    }

internal fun JournalAnswer.toEntity(): JournalAnswerEntity =
    JournalAnswerEntity(date.toEpochDay(), factor.storageKey, value, updatedAt.toEpochMilli())
