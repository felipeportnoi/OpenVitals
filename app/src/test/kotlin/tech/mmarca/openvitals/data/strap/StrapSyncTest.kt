package tech.mmarca.openvitals.data.strap

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.HistoryRecord
import org.openstrap.protocol.history.RecoveryHeartRate
import org.openstrap.protocol.history.SleepSpO2Sample
import org.openstrap.protocol.history.SpO2OsaEvent
import org.openstrap.protocol.history.StressSample
import org.openstrap.protocol.history.WorkoutSummary
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureDao
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureEntity
import tech.mmarca.openvitals.data.local.strap.StrapStressDao
import tech.mmarca.openvitals.data.local.strap.StrapStressEntity
import tech.mmarca.openvitals.data.mirror.MirrorSampleRecords
import tech.mmarca.openvitals.data.mirror.db.toMirrorRow
import tech.mmarca.openvitals.data.mirror.openMirrorTestDatabase
import tech.mmarca.openvitals.data.mirror.read.ZeppPackage
import tech.mmarca.openvitals.domain.strap.SleepOxygen
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.domain.strap.StrapWorkout
import tech.mmarca.openvitals.domain.strap.TimeSpan
import tech.mmarca.openvitals.domain.strap.WorkoutRecovery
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
    private val stress = mutableMapOf<Long, StrapStressEntity>()
    private val nights = sortedMapOf<Long, StrapNightTemperatureEntity>()
    private val details = FakeStrapDetailDao()
    private var skipped = emptySet<HistoryDataType>()
    private var shared = false
    private var clock = start.plusSeconds(4 * 3600)
    private var inWorkout = false
    private var granted = true
    private var temperatureGranted = true
    private var insertFails: (Record) -> Boolean = { false }
    private var asked = mapOf<HistoryDataType, Long>()
    private var answer: () -> StrapReadings = { minutes(0 until 60) }

    private val source = object : StrapSource {
        override suspend fun read(
            key: ByteArray,
            skip: Set<HistoryDataType>,
            sharing: Boolean,
            since: (HistoryDataType) -> Long,
            onStep: (StrapStep) -> Unit,
        ): StrapReadings {
            skipped = skip
            shared = sharing
            asked = HistoryDataType.entries.associateWith(since)
            return answer()
        }
    }
    private val sync: StrapSync = StrapSync(
        source, settings, database.recordDao(),
        StrapOwnData(
            object : StrapStressDao {
                override suspend fun between(start: Long, end: Long) = stress.values.filter { it.epochSecond in start until end }
                override suspend fun replace(readings: List<StrapStressEntity>) = readings.forEach { stress[it.epochSecond] = it }
            },
            object : StrapNightTemperatureDao {
                override suspend fun since(startEpochDay: Long) = nights.values.filter { it.epochDay >= startEpochDay }
                override suspend fun replace(nights: List<StrapNightTemperatureEntity>) =
                    nights.forEach { this@StrapSyncTest.nights[it.epochDay] = it }
            },
            details,
            database.recordDao(),
        ),
        OwnPackage,
        grantedPermissions = {
            (if (granted) sync().writePermissions else emptySet()) + (if (temperatureGranted) setOf(TemperatureWritePermission) else emptySet())
        },
        insert = { records -> if (records.any(insertFails)) error("refused") else written += records },
        delete = { _: KClass<out Record>, ids -> deleted += ids },
        temperatureIsSupported = { true },
        workoutHasStrap = { inWorkout },
        now = { clock },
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

    @Test fun `opening the app again and again reads once, and a strap that was away is tried sooner`() = runTest {
        assertThat(sync.isDue(opened = true)).isFalse()
        turnOn()
        assertThat(sync.isDue(opened = true)).isTrue()
        sync.readUnasked()

        clock = clock.plusSeconds(4 * 60)
        assertThat(sync.isDue(opened = true)).isFalse()
        clock = clock.plusSeconds(60)
        assertThat(sync.isDue(opened = true)).isTrue()
        assertThat(sync.isDue(opened = false)).isFalse()
        inWorkout = true
        assertThat(sync.isDue(opened = true)).isFalse()
        inWorkout = false

        answer = { throw StrapException(StrapFailure.NOT_FOUND) }
        sync.readUnasked()
        clock = clock.plusSeconds(2 * 60)
        assertThat(sync.isDue(opened = true)).isTrue()
        assertThat(sync.isDue(opened = false)).isFalse()

        // Away for longer, it is looked for less often, and a read that works starts over.
        sync.readUnasked()
        clock = clock.plusSeconds(3 * 60)
        assertThat(sync.isDue(opened = true)).isFalse()
        clock = clock.plusSeconds(60)
        assertThat(sync.isDue(opened = true)).isTrue()
        repeat(10) { sync.readUnasked() }
        clock = clock.plusSeconds(15 * 60)
        assertThat(sync.isDue(opened = true)).isTrue()
        answer = { minutes(0 until 60) }
        sync.readUnasked()
        clock = clock.plusSeconds(5 * 60)
        assertThat(sync.isDue(opened = true)).isTrue()
    }

    @Test fun `a read nobody asked for leaves Zepp's connection and recent temperatures alone`() = runTest {
        turnOn()
        settings.setNextStarts(mapOf(HistoryDataType.BODY_TEMPERATURE_ALL_DAY to clock.minusSeconds(3600).epochSecond))
        sync.readUnasked()
        assertThat(shared).isFalse()
        assertThat(skipped).containsExactly(HistoryDataType.BODY_TEMPERATURE_ALL_DAY)

        sync.readIfEnabled()
        assertThat(shared).isTrue()
        assertThat(skipped).isEmpty()

        clock = clock.plusSeconds(2 * 3600)
        sync.readUnasked()
        assertThat(skipped).isEmpty()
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

    private fun knownNight(daysAgo: Long, recorded: Boolean) = LocalDate.of(2026, 12, 30).minusDays(daysAgo).let { day ->
        val midnight = day.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
        nights[day.toEpochDay()] = StrapNightTemperatureEntity(day.toEpochDay(), midnight, midnight + 6 * 3600, 34.0 + daysAgo, recorded)
    }

    @Test fun `the band's stress is kept, its gaps are not`() = runTest {
        turnOn()
        answer = {
            StrapReadings(listOf(0, 42, 255).mapIndexed { i, value -> StressSample(start.epochSecond + i * 60, value, true) }, emptyList(), emptyMap(), emptySet())
        }
        sync.readIfEnabled()

        assertThat(stress.values).containsExactly(StrapStressEntity(start.epochSecond + 60, 42))
    }

    private fun workout(track: Long, load: Int?) =
        StrapWorkout(WorkoutSummary(track, 52, null, 1200, 1100, null, null, null, null, 3.2f, null, load, null, null), null)

    private fun reading(records: List<HistoryRecord> = emptyList(), workouts: List<StrapWorkout> = emptyList(), announced: Set<Int>? = null) =
        StrapReadings(records, workouts, mapOf(HistoryDataType.SPORT_SUMMARY to start.epochSecond + 1), emptySet(), announced = announced)

    @Test fun `workouts saved before are read once more for their effect and not written again`() = runTest {
        turnOn()
        settings.setNextStarts(mapOf(HistoryDataType.SPORT_SUMMARY to start.epochSecond + 1))
        answer = { reading(workouts = listOf(workout(start.epochSecond, 80), workout(start.epochSecond + 7200, 95))) }

        sync.readIfEnabled()

        assertThat(asked[HistoryDataType.SPORT_SUMMARY]).isLessThan(start.epochSecond)
        assertThat(written.filterIsInstance<ExerciseSessionRecord>().map { it.startTime }).containsExactly(start.plusSeconds(7200))
        assertThat(details.workouts.values.map { it.load }).containsExactly(80, 95)

        sync.readIfEnabled()

        assertThat(asked[HistoryDataType.SPORT_SUMMARY]).isEqualTo(start.epochSecond + 1)
    }

    @Test fun `a recovery that comes later joins its workout, and a missing figure stays missing`() = runTest {
        turnOn()
        answer = { reading(workouts = listOf(workout(start.epochSecond, null)), announced = setOf(HistoryDataType.RECOVERY_HEART_RATE.code)) }
        sync.readIfEnabled()
        answer = { reading(records = listOf(RecoveryHeartRate(start.epochSecond, listOf(150, 255, 130, 118)))) }
        sync.readIfEnabled()

        val day = StrapDays(details, settings).of(LocalDate.ofInstant(start, ZoneOffset.UTC), night = null, zone = ZoneOffset.UTC)
        val effect = day.workouts.single()
        assertThat(effect.aerobic).isWithin(0.01).of(3.2)
        assertThat(effect.anaerobic).isNull()
        assertThat(effect.load).isNull()
        assertThat(effect.recovery).isEqualTo(WorkoutRecovery(150, 118))
        // The second read did not hear what the strap offers.
        assertThat(day.offersRecovery).isTrue()
        assertThat(day.oxygen).isNull()
        assertThat(day.pai).isNull()
    }

    @Test fun `a night's oxygen is its own readings alone`() = runTest {
        turnOn()
        fun at(minutes: Long, percent: Int) = SleepSpO2Sample(start.epochSecond + minutes * 60, percent, 0, null)
        answer = { reading(listOf(at(-5, 81), at(0, 96), at(10, 89), at(20, 127), at(30, 94), at(60, 82), SpO2OsaEvent(start.epochSecond + 600, 5, null, null))) }
        sync.readIfEnabled()

        val night = TimeSpan(start, start.plusSeconds(3600))
        val day = StrapDays(details, settings).of(LocalDate.of(2026, 12, 30), night, ZoneOffset.UTC)
        assertThat(day.oxygen).isEqualTo(SleepOxygen(lowest = 89, readings = 3, low = 1, drops = 1))
    }

    @Test fun `a night goes to Health Connect once, as the difference from the nights before`() = runTest {
        turnOn()
        (1L..4L).forEach { knownNight(it, recorded = false) }
        sync.readIfEnabled()
        sync.readIfEnabled()

        val night = written.filterIsInstance<SkinTemperatureRecord>().single()
        assertThat(night.deltas.single().delta.inCelsius).isWithin(0.001).of(35.0 - 37.0)
        assertThat(nights.values.count { it.recorded }).isEqualTo(1)
    }

    @Test fun `temperature that cannot be written costs the rest nothing and waits`() = runTest {
        turnOn()
        (1L..4L).forEach { knownNight(it, recorded = false) }
        temperatureGranted = false
        sync.readIfEnabled()
        assertThat(sync.missingTemperaturePermission()).containsExactly(TemperatureWritePermission)

        temperatureGranted = true
        insertFails = { it is SkinTemperatureRecord }
        sync.readIfEnabled()

        assertThat(sync.state.value).isInstanceOf(StrapSyncState.Done::class.java)
        assertThat(written.filterIsInstance<StepsRecord>()).isNotEmpty()
        assertThat(nights.values.none { it.recorded }).isTrue()
    }

    @Test fun `the first temperatures come with the sleep of their nights, later ones with the last day's`() = runTest {
        turnOn()
        settings.setNextStarts(mapOf(HistoryDataType.SLEEP_RESULT to start.epochSecond))
        sync.readIfEnabled()
        assertThat(asked[HistoryDataType.SLEEP_RESULT]).isEqualTo(asked[HistoryDataType.BODY_TEMPERATURE_ALL_DAY])

        settings.setNextStarts(mapOf(HistoryDataType.BODY_TEMPERATURE_ALL_DAY to start.epochSecond))
        sync.readIfEnabled()
        assertThat(asked[HistoryDataType.SLEEP_RESULT]).isEqualTo(start.epochSecond - 86_400)
    }

    @Test fun `without the sleep of a night its temperature is asked for again`() = runTest {
        turnOn()
        val next = mapOf(HistoryDataType.BODY_TEMPERATURE_ALL_DAY to start.epochSecond, HistoryDataType.STRESS_ALL_DAY to start.epochSecond)
        answer = { StrapReadings(emptyList(), emptyList(), next, setOf(HistoryDataType.SLEEP_RESULT)) }
        sync.readIfEnabled()

        assertThat(settings.nextStart(HistoryDataType.BODY_TEMPERATURE_ALL_DAY)).isNull()
        assertThat(settings.nextStart(HistoryDataType.STRESS_ALL_DAY)).isEqualTo(start.epochSecond)
    }

    @Test fun `a low battery is said while it is news, and a read that did not hear of it keeps the last`() = runTest {
        turnOn()
        val low = StrapBattery(15, isCharging = false, at = start)
        answer = { StrapReadings(emptyList(), emptyList(), emptyMap(), emptySet(), low) }
        sync.readIfEnabled()
        answer = { minutes(0 until 60) }
        sync.readIfEnabled()

        assertThat(settings.lowBattery(start.plusSeconds(3600))).isEqualTo(low)
        assertThat(settings.lowBattery(start.plusSeconds(25 * 3600))).isNull()
        settings.battery = low.copy(isCharging = true)
        assertThat(settings.lowBattery(start)).isNull()
        settings.battery = low.copy(percent = 21)
        assertThat(settings.lowBattery(start)).isNull()
    }

    private companion object {
        const val OwnPackage = "own.app"
    }
}
