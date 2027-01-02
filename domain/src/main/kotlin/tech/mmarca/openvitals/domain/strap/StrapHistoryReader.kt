package tech.mmarca.openvitals.domain.strap

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import org.openstrap.protocol.history.ActivityLayout
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.GdspClient
import org.openstrap.protocol.history.GdspFetch
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.HistoryRecord
import org.openstrap.protocol.history.HistoryTypeSpecs
import org.openstrap.protocol.history.ParseContext
import org.openstrap.protocol.history.ParseResult
import org.openstrap.protocol.history.PreviousChunk
import org.openstrap.protocol.history.WorkoutDetail
import org.openstrap.protocol.history.WorkoutFetch
import org.openstrap.protocol.history.WorkoutSummary

/** What the app reads from the Helio Strap; anything else it holds is left alone. */
val StrapTypes: List<HistoryDataType> = listOf(
    HistoryDataType.ACTIVITY,
    HistoryDataType.SLEEP_RESULT,
    HistoryDataType.HRV_RMSSD,
    HistoryDataType.RESTING_HEART_RATE,
    HistoryDataType.SPO2_SINGLE,
    HistoryDataType.SLEEP_BREATH_RATE,
    HistoryDataType.SPORT_SUMMARY,
)

/** Read after [StrapTypes], once each: whatever goes wrong with one of these, the types above are kept. */
val StrapExtraTypes: List<HistoryDataType> = listOf(
    HistoryDataType.STRESS_ALL_DAY,
    HistoryDataType.BODY_TEMPERATURE_ALL_DAY,
    HistoryDataType.SPO2_OSA,
    HistoryDataType.PAI,
)

/** Read last, and only from a strap that says it has them. */
val StrapAnnouncedTypes: List<HistoryDataType> = listOf(
    HistoryDataType.SPO2_OSA_EVENT,
    HistoryDataType.SPO2_OSA_EVENT_ALT,
    HistoryDataType.RECOVERY_HEART_RATE,
)

data class StrapWorkout(val summary: WorkoutSummary, val detail: WorkoutDetail?)

/** How full the strap's battery was when it was asked. */
data class StrapBattery(val percent: Int, val isCharging: Boolean, val at: Instant)

/** One pass over the strap's history. A type in [failed] may still have given some of its records. */
class StrapReadings(
    val records: List<HistoryRecord>,
    val workouts: List<StrapWorkout>,
    /** For each type read whole, the time its next read starts from, in epoch seconds. */
    val nextStart: Map<HistoryDataType, Long>,
    val failed: Set<HistoryDataType>,
    /** Null when the strap did not say. */
    val battery: StrapBattery? = null,
    /** The codes of what the strap says it can give; null when it did not say. */
    val announced: Set<Int>? = null,
)

/**
 * Asks the strap for what it recorded, type by type. It only asks: the strap keeps what it sent
 * (the answer `03 01` closes a transfer and deletes nothing), so a second read gives the same records.
 */
class StrapHistoryReader(
    private val client: GdspClient,
    private val zone: ZoneId,
    private val now: () -> Long,
    private val onType: (HistoryDataType) -> Unit = {},
) {
    private val records = mutableListOf<HistoryRecord>()
    private val workouts = mutableListOf<StrapWorkout>()
    private val nextStart = mutableMapOf<HistoryDataType, Long>()
    private val failed = mutableSetOf<HistoryDataType>()

    /** [since] gives the time each type is read from, in epoch seconds; [skip] is left for another read. */
    suspend fun read(skip: Set<HistoryDataType> = emptySet(), since: (HistoryDataType) -> Long): StrapReadings {
        for (type in StrapTypes - skip) {
            onType(type)
            val start = since(type)
            val whole = if (type == HistoryDataType.SPORT_SUMMARY) readWorkouts(start) else readType(type, start)
            if (!whole) failed += type
        }
        // Asks only what the strap can give, as Zepp does first. Null when it does not say.
        val announced = client.queryVersion()?.supportedTypes()
        for (type in StrapExtraTypes + announcedAmong(announced) - skip) {
            val whole = try {
                onType(type)
                readType(type, since(type), tries = 1)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!whole) failed += type
        }
        return StrapReadings(records.toList(), workouts.toList(), nextStart.toMap(), failed.toSet(), announced = announced)
    }

    /** The two kinds of oxygen drop are the same drops: one is enough. */
    private fun announcedAmong(announced: Set<Int>?): List<HistoryDataType> {
        val given = StrapAnnouncedTypes.filter { it.code in announced.orEmpty() }
        return if (HistoryDataType.SPO2_OSA_EVENT in given) given - HistoryDataType.SPO2_OSA_EVENT_ALT else given
    }

    /** False when the strap stopped answering part way or sent what cannot be read. */
    private suspend fun readType(type: HistoryDataType, start: Long, tries: Int = Tries): Boolean {
        val parser = checkNotNull(HistoryTypeSpecs.forCode(type.code)?.parser)
        val got = mutableListOf<HistoryRecord>()
        var cursor = start
        var previous: PreviousChunk? = null
        var triesLeft = tries
        var whole = true
        while (true) {
            val chunk = when (val fetch = client.fetch(type.code, cursor, zone, previous)) {
                GdspFetch.Empty -> break
                is GdspFetch.Failed -> {
                    // A cyclic answer only says there is nothing newer than what was read.
                    if (fetch.cyclic) break
                    if (--triesLeft > 0 && !fetch.fastRecharge) continue
                    whole = false
                    break
                }
                is GdspFetch.Chunk -> fetch
            }
            val size = if (type == HistoryDataType.ACTIVITY) ActivityLayout.recordSize(chunk.payload, chunk.sizeField, null) else MinRecordSize
            val parsed = parser.parse(chunk.payload, ParseContext(chunk.headerTime, activityRecordSize = size))
            if (parsed !is ParseResult.Success) {
                whole = false
                break
            }
            got += parsed.records
            val next = nextCursor(type, chunk.headerTime, parsed) ?: break
            if (next <= cursor) break
            previous = PreviousChunk(cursor, chunk.headerTime)
            cursor = next
        }
        val kept = got.filter { it.timestamp in FirstValid..now() + ClockSlack && !(it is ActivitySample && it.isBlank) }
        records += kept
        if (whole) nextStart[type] = kept.maxOfOrNull { it.timestamp } ?: start
        return whole
    }

    private fun nextCursor(type: HistoryDataType, headerTime: Long, parsed: ParseResult.Success<HistoryRecord>): Long? {
        val last = parsed.records.maxOfOrNull { it.timestamp } ?: return null
        return when (type) {
            // Minutes the strap has not written yet count too.
            HistoryDataType.ACTIVITY -> headerTime + parsed.records.size * Minute
            HistoryDataType.SLEEP_RESULT, HistoryDataType.HRV_RMSSD -> last + Minute
            HistoryDataType.SPO2_SINGLE -> last + Minute / 2
            else -> parsed.nextCursor
        }
    }

    /** Each workout is its summary and its heart rate, asked for from the same time. */
    private suspend fun readWorkouts(start: Long): Boolean {
        var cursor = start
        var whole = true
        while (true) {
            val next = when (val fetch = client.fetchWorkout(cursor, zone)) {
                WorkoutFetch.None -> break
                is WorkoutFetch.Failed -> {
                    whole = false
                    break
                }
                is WorkoutFetch.Unreadable -> {
                    whole = false
                    fetch.nextCursor
                }
                is WorkoutFetch.Workout -> {
                    if (fetch.summary.timestamp in FirstValid..now() + ClockSlack) {
                        workouts += StrapWorkout(fetch.summary, fetch.detail)
                    }
                    if (fetch.retryDetail) whole = false
                    fetch.nextCursor
                }
            }
            if (next <= cursor) break
            cursor = next
        }
        if (whole) nextStart[HistoryDataType.SPORT_SUMMARY] = cursor
        return whole
    }

    private companion object {
        const val Tries = 3
        const val Minute = 60L
        const val MinRecordSize = 4

        /** 2024-01-01: anything older comes from a strap whose clock was never set. */
        const val FirstValid = 1_704_067_200L
        const val ClockSlack = 120L
    }
}
