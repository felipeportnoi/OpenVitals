package tech.mmarca.openvitals.domain.strap

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.openstrap.protocol.ByteReader
import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.crypto.crc32
import org.openstrap.protocol.history.FetchCodec
import org.openstrap.protocol.history.GdspClient
import org.openstrap.protocol.history.GdspMessage
import org.openstrap.protocol.history.GdspTime
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.SleepResult
import org.openstrap.protocol.history.SleepStage
import org.openstrap.protocol.history.WorkoutDetail
import org.openstrap.protocol.history.WorkoutSummary

private val Start: Instant = Instant.parse("2026-12-30T10:00:00Z")

/** The strap's side of a history read, holding activity minutes: each START is answered from the time it asks for. */
private class SimulatedStrap(private val minutes: Int) {
    val control = Channel<GdspMessage>(Channel.UNLIMITED)
    val data = Channel<ByteArray>(Channel.UNLIMITED)
    val commands = mutableSetOf<Int>()
    val asked = mutableSetOf<Int>()

    /** What it says it has; null leaves the question unanswered. */
    var offers: List<HistoryDataType>? = null
    var silent = setOf<HistoryDataType>()
    private var pending = ByteArray(0)

    suspend fun send(bytes: ByteArray) {
        commands += bytes[0].toInt()
        when (bytes[0].toInt()) {
            FetchCodec.OP_START -> start(HistoryDataType.fromCode(bytes[1].toInt()), GdspTime.read(ByteReader(bytes, 2)).toEpochSecond())
            FetchCodec.OP_TRANSFER -> {
                pending.toList().chunked(19).forEachIndexed { i, part -> data.send(byteArrayOf(i.toByte()) + part.toByteArray()) }
                reply(ByteWriter().u8(0x10).u8(2).u8(1).u32(crc32(pending)).toByteArray())
            }
            FetchCodec.OP_QUERY_VERSION -> offers?.let { types ->
                reply(ByteWriter().u8(0x10).u8(0).u8(1).u8(2).u8(1).u16(types.size).apply { types.forEach { u8(it.code).u8(1) } }.toByteArray())
            }
            FetchCodec.OP_ACK -> reply(byteArrayOf(0x10, 3, 1))
        }
    }

    private suspend fun start(type: HistoryDataType?, since: Long) {
        type?.let { asked += it.code }
        if (type in silent) return
        val first = ((since - Start.epochSecond) / 60).coerceAtLeast(0).toInt()
        // Ten minutes at a time, so a longer history takes several rounds.
        val sent = if (type == HistoryDataType.ACTIVITY) (first until minutes).take(10) else emptyList()
        pending = ByteWriter().apply {
            sent.forEach { u8(1).u8(20).u8(if (it % 2 == 0) 100 else 0).u8(60 + it % 30).u32(0) }
        }.toByteArray()
        val header = ByteWriter().u8(0x10).u8(1).u8(1).u32(sent.size.toLong())
        GdspTime.of(Start.epochSecond + first * 60L, ZoneOffset.UTC).writeTo(header)
        reply(header.u8(0).toByteArray())
    }

    private suspend fun reply(bytes: ByteArray) = control.send(FetchCodec.parse(bytes))
}

class StrapHistoryReaderTest {

    private val now = Start.epochSecond + 24 * 3600

    private suspend fun SimulatedStrap.read(since: Long = Start.epochSecond) =
        StrapHistoryReader(GdspClient(::send, control, data), ZoneOffset.UTC, { now }).read { since }

    private fun recordsOf(readings: StrapReadings, version: Long = 1) = StrapRecords(ZoneOffset.UTC, version).of(readings)

    @Test fun `a day of minutes comes over whole, and is asked for with reading commands alone`() = runTest {
        val strap = SimulatedStrap(minutes = 95)
        val readings = strap.read()
        val records = recordsOf(readings)

        assertThat(readings.failed).isEmpty()
        assertThat(readings.records).hasSize(95)
        assertThat(records.filterIsInstance<StepsRecord>().sumOf { it.count }).isEqualTo(48 * 100)
        assertThat(records.filterIsInstance<HeartRateRecord>().sumOf { it.samples.size }).isEqualTo(95)
        assertThat(readings.nextStart[HistoryDataType.ACTIVITY]).isEqualTo(Start.epochSecond + 94 * 60)
        assertThat(strap.commands).containsExactly(FetchCodec.OP_START, FetchCodec.OP_TRANSFER, FetchCodec.OP_ACK, FetchCodec.OP_QUERY_VERSION)
        assertThat(readings.announced).isNull()
        assertThat(strap.asked).containsNoneIn(StrapAnnouncedTypes.map { it.code })
    }

    @Test fun `what not every strap has is asked only of one that says it does`() = runTest {
        val strap = SimulatedStrap(minutes = 5).apply {
            offers = listOf(HistoryDataType.ACTIVITY, HistoryDataType.SPO2_OSA_EVENT, HistoryDataType.SPO2_OSA_EVENT_ALT)
        }
        val readings = strap.read()

        assertThat(readings.announced).containsExactly(1, 39, 43)
        assertThat(strap.asked).contains(HistoryDataType.SPO2_OSA_EVENT.code)
        // The same drops over again, and a figure this strap does not have.
        assertThat(strap.asked).containsNoneOf(HistoryDataType.SPO2_OSA_EVENT_ALT.code, HistoryDataType.RECOVERY_HEART_RATE.code)
    }

    @Test fun `a second read from the hour replaces the same records`() = runTest {
        val before = recordsOf(SimulatedStrap(minutes = 50).read())
        val after = recordsOf(SimulatedStrap(minutes = 58).read(), version = 2)

        assertThat(after.map { it.metadata.clientRecordId }).containsAtLeastElementsIn(before.map { it.metadata.clientRecordId })
        assertThat(after.map { it.metadata.clientRecordId }).containsNoDuplicates()
        assertThat(after.map { it.metadata.clientRecordVersion }.toSet()).containsExactly(2L)
    }

    @Test fun `a type the strap does not answer is read again from the same time, and the others still come`() = runTest {
        val strap = SimulatedStrap(minutes = 20).apply { silent = setOf(HistoryDataType.HRV_RMSSD) }
        val readings = strap.read()

        assertThat(readings.failed).containsExactly(HistoryDataType.HRV_RMSSD)
        assertThat(readings.nextStart).doesNotContainKey(HistoryDataType.HRV_RMSSD)
        assertThat(readings.records).hasSize(20)
    }

    @Test fun `trouble with what is read last keeps everything before it`() = runTest {
        val strap = SimulatedStrap(minutes = 20)
        val readings = StrapHistoryReader(
            GdspClient(strap::send, strap.control, strap.data), ZoneOffset.UTC, { now },
            onType = { if (it in StrapExtraTypes) error("link lost") },
        ).read { Start.epochSecond }

        assertThat(readings.records).hasSize(20)
        assertThat(readings.failed).containsExactlyElementsIn(StrapExtraTypes)
        assertThat(readings.nextStart).containsKey(HistoryDataType.ACTIVITY)
    }

    @Test fun `a workout's own heart rate stands for the minutes it covers`() = runTest {
        val minutes = SimulatedStrap(minutes = 60).read()
        val track = Start.epochSecond + 600
        val summary = WorkoutSummary(track, 52, null, 1200, 1100, null, null, null, null, null, null, null, null, null)
        // The strap goes on for three minutes after the end.
        val beats = (0 until 1380).map { (track + it) * 1000 to 140 }
        val readings = StrapReadings(minutes.records, listOf(StrapWorkout(summary, WorkoutDetail(track, beats, emptyList()))), emptyMap(), emptySet())
        val records = recordsOf(readings)

        val workout = records.filterIsInstance<ExerciseSessionRecord>().single()
        assertThat(workout.exerciseType).isEqualTo(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING)
        assertThat(workout.endTime).isEqualTo(Start.plusSeconds(1800))
        assertThat(records.filterIsInstance<HeartRateRecord>().sumOf { it.samples.size }).isEqualTo(40 + 1200)
    }

    @Test fun `a night's stages keep their order and stay inside the night`() {
        // Minutes from the midnight before: 1380 is 23:00, 1440 the midnight of the day.
        val stages = listOf(SleepStage(1380, 1409, 4), SleepStage(1410, 1469, 5), SleepStage(1470, 1499, 8), SleepStage(1500, 1509, 7))
        val night = SleepResult(
            timestamp = Start.epochSecond, belongTime = Start.epochSecond, version = 1, hasMainSleep = true,
            mainSleepStart = 1380, mainSleepEnd = 1505, onBedTime = 1375, offBedTime = 1512, isRemSupported = true,
            isShortSleepSupported = true, hasShortSleep = false, averageHeartRate = 52, sleepScore = 80, shortSleeps = emptyList(),
            mainStages = stages, shortStages = emptyList(), remSleepLength = 30, lightSleepLength = 30, deepSleepLength = 60, wakeLength = 10,
        )
        val sleep = recordsOf(StrapReadings(listOf(night), emptyList(), emptyMap(), emptySet())).single() as SleepSessionRecord

        assertThat(sleep.startTime).isEqualTo(Instant.parse("2026-12-29T23:00:00Z"))
        assertThat(sleep.endTime).isEqualTo(Instant.parse("2026-12-30T01:05:00Z"))
        assertThat(sleep.stages.map { it.stage }).containsExactly(
            SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_DEEP,
            SleepSessionRecord.STAGE_TYPE_REM, SleepSessionRecord.STAGE_TYPE_AWAKE,
        ).inOrder()
        assertThat(sleep.stages.last().endTime).isEqualTo(sleep.endTime)
    }
}
