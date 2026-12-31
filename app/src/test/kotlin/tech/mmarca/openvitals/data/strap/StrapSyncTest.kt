package tech.mmarca.openvitals.data.strap

import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlin.reflect.KClass
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.HistoryDataType
import tech.mmarca.openvitals.data.mirror.openMirrorTestDatabase
import tech.mmarca.openvitals.data.mirror.db.toMirrorRow
import tech.mmarca.openvitals.data.mirror.MirrorSampleRecords
import tech.mmarca.openvitals.data.mirror.read.ZeppPackage
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.sensors.strap.StrapException
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.sensors.strap.StrapSource
import tech.mmarca.openvitals.sensors.strap.StrapStep
import tech.mmarca.openvitals.util.FakeSharedPreferences

class StrapSyncTest {

    /** Keeps the secret unreadable in what is stored, without the phone's Keystore. */
    private object ReversedBox : SecretBox {
        override fun seal(plain: ByteArray) = plain.reversed().joinToString(",")
        override fun open(sealed: String) = sealed.split(",").map { it.toByte() }.reversed().toByteArray()
    }

    private val start = Instant.parse("2026-12-30T10:00:00Z")
    private val database = openMirrorTestDatabase()
    private val prefs = FakeSharedPreferences()
    private val settings = StrapSettings(prefs, ReversedBox)
    private val written = mutableListOf<Record>()
    private val deleted = mutableListOf<String>()
    private var granted = true
    private var asked = mapOf<HistoryDataType, Long>()
    private var answer: () -> StrapReadings = { minutes(0 until 60) }

    private val source = object : StrapSource {
        override suspend fun read(key: ByteArray, since: (HistoryDataType) -> Long, onStep: (StrapStep) -> Unit): StrapReadings {
            asked = HistoryDataType.entries.associateWith(since)
            return answer()
        }
    }
    private val sync: StrapSync = StrapSync(
        source, settings, database.recordDao(), OwnPackage,
        grantedPermissions = { if (granted) sync().writePermissions else emptySet() },
        insert = { records -> written += records },
        delete = { _: KClass<out Record>, ids -> deleted += ids },
        now = { start.plusSeconds(4 * 3600) },
    )

    private fun sync() = sync

    @After fun tearDown() = database.close()

    private fun minutes(range: IntRange) = StrapReadings(
        records = range.map { ActivitySample(start.epochSecond + it * 60, 1, 20, 100, 70, null) },
        workouts = emptyList(),
        nextStart = mapOf(HistoryDataType.ACTIVITY to start.epochSecond + range.last * 60),
        failed = emptySet(),
    )

    private fun turnOn() {
        settings.saveKey(ByteArray(16) { it.toByte() })
        settings.enabled = true
    }

    private suspend fun stored(origin: String, clientId: String, fromMinute: Long, minutes: Long) = database.recordDao().upsert(
        listOf(
            MirrorSampleRecords.steps(
                start = start.plusSeconds(fromMinute * 60),
                end = start.plusSeconds((fromMinute + minutes) * 60),
                metadata = MirrorSampleRecords.metadata(id = clientId, origin = origin, clientRecordId = clientId),
            ).toMirrorRow(),
        ),
    )

    @Test fun `nothing is asked of the strap until the reading is on`() = runTest {
        sync.readIfEnabled()
        assertThat(asked).isEmpty()
        assertThat(sync.state.value).isEqualTo(StrapSyncState.Idle)
    }

    @Test fun `steps Zepp already wrote are not written again`() = runTest {
        turnOn()
        stored(ZeppPackage, "zepp", fromMinute = 0, minutes = 30)

        sync.readIfEnabled()

        // The half hour Zepp does not have.
        assertThat(written.filterIsInstance<StepsRecord>().sumOf { it.count }).isEqualTo(30 * 100)
        assertThat(deleted).isEmpty()
    }

    @Test fun `what Zepp catches up with takes the place of the strap's copy`() = runTest {
        turnOn()
        stored(OwnPackage, "helio-strap:steps:1", fromMinute = 0, minutes = 15)
        stored(OwnPackage, "helio-strap:steps:2", fromMinute = 30, minutes = 15)
        stored(OwnPackage, "typed-by-hand", fromMinute = 0, minutes = 15)
        stored(ZeppPackage, "zepp", fromMinute = 0, minutes = 20)

        sync.readIfEnabled()

        assertThat(deleted).containsExactly("helio-strap:steps:1")
    }

    @Test fun `the next read starts at the hour the last one stopped in`() = runTest {
        turnOn()
        answer = { minutes(0 until 100) }
        sync.readIfEnabled()
        sync.readIfEnabled()

        assertThat(asked[HistoryDataType.ACTIVITY]).isEqualTo(start.epochSecond + 3600)
        assertThat(settings.latestRecord).isEqualTo(start.plusSeconds(100 * 60))
    }

    @Test fun `without the grant the strap is not read, so nothing is passed over`() = runTest {
        turnOn()
        granted = false
        sync.readIfEnabled()

        assertThat(sync.state.value).isEqualTo(StrapSyncState.NoWritePermission)
        assertThat(asked).isEmpty()
    }

    @Test fun `a strap that does not answer leaves everything as it was`() = runTest {
        turnOn()
        answer = { throw StrapException(StrapFailure.NOT_FOUND) }
        sync.readIfEnabled()

        assertThat(sync.state.value).isEqualTo(StrapSyncState.Failed(StrapFailure.NOT_FOUND))
        assertThat(settings.nextStart(HistoryDataType.ACTIVITY)).isNull()
    }

    @Test fun `the key is stored sealed, and forgetting it leaves nothing`() {
        val key = checkNotNull(parseStrapKey("0x00112233 445566778899aabbccddeeff"))
        settings.saveKey(key)
        settings.enabled = true

        assertThat(settings.key()).isEqualTo(key)
        assertThat(prefs.all.values.map { it.toString() }.none { "00112233" in it }).isTrue()

        settings.forget()
        assertThat(prefs.all).isEmpty()
        assertThat(settings.enabled).isFalse()
    }

    @Test fun `only 32 hexadecimal digits are a key`() {
        assertThat(parseStrapKey("0011223344")).isNull()
        assertThat(parseStrapKey("zz112233445566778899aabbccddeeff")).isNull()
    }

    private companion object {
        const val OwnPackage = "own.app"
    }
}
