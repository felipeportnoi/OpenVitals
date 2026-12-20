package tech.mmarca.openvitals.features.devicesync.store

import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.features.devicesync.protocol.SyncItem
import tech.mmarca.openvitals.features.devicesync.protocol.SyncRecordStore

/** The wire type name of the journal's answers (workout, late caffeine, night screen, alcohol). */
object JournalAnswerSyncTypes {
    const val ANSWER = "JournalAnswer"
    val all: List<String> = listOf(ANSWER)
}

/**
 * The journal's answers, between two phones and into a backup. They are the app's own (Room), so
 * no grant is needed. The newer edit wins per day and question; a taken-back answer travels as
 * such, so the other phone takes it back too. Only the days of the chosen range travel.
 */
class JournalAnswerSyncStore(
    private val repository: JournalRepository,
    windowStart: Instant,
    windowEnd: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
) : SyncRecordStore {

    private val firstDay: LocalDate = windowStart.atZone(zone).toLocalDate()
    private val lastDay: LocalDate = windowEnd.atZone(zone).toLocalDate()

    override fun readKeys(types: Set<String>): Flow<String> = flow {
        if (JournalAnswerSyncTypes.ANSWER in types) answersInWindow().forEach { emit(journalAnswerKey(it)) }
    }

    override fun readItemChunks(types: Set<String>, chunkSize: Int): Flow<List<SyncItem>> = flow {
        if (JournalAnswerSyncTypes.ANSWER !in types) return@flow
        answersInWindow()
            .map { SyncItem(journalAnswerKey(it), JournalAnswerSyncTypes.ANSWER, encodeJournalAnswer(it)) }
            .chunked(chunkSize.coerceAtLeast(1))
            .forEach { emit(it) }
    }

    override fun accepts(item: SyncItem): Boolean =
        item.recordType == JournalAnswerSyncTypes.ANSWER &&
            decodeJournalAnswer(item.payload)?.let { !it.date.isBefore(firstDay) && !it.date.isAfter(lastDay) } ?: true

    override suspend fun writeItems(items: List<SyncItem>): Set<String> {
        val written = mutableSetOf<String>()
        var unreadable = 0
        for (item in items) {
            try {
                val answer = decodeJournalAnswer(item.payload)
                if (answer == null) unreadable++ else if (repository.merge(answer)) written += item.key
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                Log.w(TAG, "write failed for ${item.recordType}: ${failure::class.java.simpleName}")
            }
        }
        if (unreadable > 0) Log.w(TAG, "skipped $unreadable journal answers this build cannot read")
        return written
    }

    private suspend fun answersInWindow(): List<JournalAnswer> = repository.answersBetween(firstDay, lastDay)

    private companion object {
        const val TAG = "DeviceSync"
    }
}

/** One key per edit: the same answer at the same edit is the same item on both phones. */
internal fun journalAnswerKey(answer: JournalAnswer): String =
    fingerprintOf(listOf("journal-answer", answer.date.toEpochDay(), answer.factor.storageKey, answer.updatedAt.toEpochMilli()))

internal fun encodeJournalAnswer(answer: JournalAnswer): ByteArray = buildJsonObject {
    put("day", answer.date.toEpochDay())
    put("factor", answer.factor.storageKey)
    put("value", answer.value)
    put("updatedAt", answer.updatedAt.toEpochMilli())
}.toString().toByteArray(Charsets.UTF_8)

/** Null for a payload this build cannot read, such as a question a newer build added; the caller skips it. */
internal fun decodeJournalAnswer(payload: ByteArray): JournalAnswer? {
    val json = runCatching { AnswerJson.parseToJsonElement(payload.toString(Charsets.UTF_8)).jsonObject }.getOrNull() ?: return null
    val day = json.long("day") ?: return null
    val updatedAt = json.long("updatedAt") ?: return null
    val factor = (json["factor"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.let(JournalFactor::fromStorageKey) ?: return null
    val value = when (val raw = json["value"]) {
        null -> return null
        is JsonNull -> null
        is JsonPrimitive -> raw.takeIf { !it.isString }?.booleanOrNull ?: return null
        else -> return null
    }
    return JournalAnswer(LocalDate.ofEpochDay(day), factor, value, Instant.ofEpochMilli(updatedAt))
}

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toLongOrNull()

private val AnswerJson = Json { ignoreUnknownKeys = true }
