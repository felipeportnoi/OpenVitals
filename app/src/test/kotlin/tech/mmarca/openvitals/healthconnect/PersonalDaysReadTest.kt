package tech.mmarca.openvitals.healthconnect

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.testing.FakeHealthConnectClient
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.core.period.withCalendarDays

/** The day's steps when the day turned with the sleep: a day's own, a week's, and the same through a change of the clock. */
class PersonalDaysReadTest {

    private lateinit var systemZone: TimeZone
    private val zone = ZoneId.of("Europe/Madrid")
    private val saturday = LocalDate.of(2025, 10, 25)
    private val sunday = saturday.plusDays(1)
    private val monday = sunday.plusDays(1)
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        systemZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        HealthConnectRateLimitBackoff.resetForTest()
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>(), any()) } returns 0
        every { Log.e(any(), any<String>(), any()) } returns 0
        PersonalDays.update(
            PersonalDays(
                mapOf(
                    saturday to at("2025-10-24T23:00"),
                    // The clock goes back at three this night.
                    sunday to at("2025-10-26T04:30"),
                    monday to at("2025-10-27T01:10"),
                ),
            ),
        )
    }

    @After
    fun tearDown() {
        PersonalDays.update(PersonalDays())
        TimeZone.setDefault(systemZone)
        unmockkStatic(Log::class)
    }

    @Test
    fun `steps after midnight are the evening's until the sleep, and none is lost`() = runTest(dispatcher) {
        val reader = reader()

        val daily = reader.readDailySteps(saturday, monday).associate { it.date to it.steps }

        assertThat(daily).containsExactly(saturday, 1_000L + 200 + 30, sunday, 2_000L + 40, monday, 3_000L)
        assertThat(daily.values.sum()).isEqualTo(Records.sumOf { it.second })
        for ((day, steps) in daily) assertThat(reader.readSteps(day)).isEqualTo(steps)
    }

    @Test
    fun `what goes by the calendar still does`() = runTest(dispatcher) {
        val daily = withCalendarDays { reader().readDailySteps(saturday, monday) }.associate { it.date to it.steps }

        assertThat(daily).containsExactly(saturday, 1_000L, sunday, 200L + 30 + 2_000, monday, 40L + 3_000)
    }

    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private suspend fun reader(): ActivityHealthReader {
        val fake = FakeHealthConnectClient()
        fake.setPackageName(AppPackage)
        fake.insertRecords(
            Records.map { (start, count) ->
                StepsRecord(
                    startTime = at(start),
                    startZoneOffset = null,
                    endTime = at(start).plusSeconds(600),
                    endZoneOffset = null,
                    count = count,
                    metadata = Metadata.autoRecorded(Device(type = Device.TYPE_WATCH)),
                )
            },
        )
        return ActivityHealthReader(support(AggregatingFakeHealthConnectClient(fake)), AppPackage)
    }

    private fun support(client: HealthConnectClient) = HealthConnectReaderSupport(
        clientProvider = { client },
        diagnostics = mockk { every { summary() } returns "test" },
        rateLimitMessage = { "rate limited" },
        dispatchers = object : DispatcherProvider {
            override val main = dispatcher
            override val io = dispatcher
            override val default = dispatcher
        },
    )

    private companion object {
        const val AppPackage = "tech.mmarca.openvitals"
        val Records = listOf(
            "2025-10-25T12:00" to 1_000L,
            "2025-10-26T00:20" to 200L,
            "2025-10-26T04:10" to 30L,
            "2025-10-26T15:00" to 2_000L,
            "2025-10-27T00:40" to 40L,
            "2025-10-27T09:00" to 3_000L,
        )
    }
}
