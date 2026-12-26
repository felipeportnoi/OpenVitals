package tech.mmarca.openvitals.data.mirror.read

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import tech.mmarca.openvitals.data.mirror.MirrorSampleRecords
import tech.mmarca.openvitals.data.mirror.MirrorSampleRecords.Start
import tech.mmarca.openvitals.data.mirror.db.toMirrorRow
import tech.mmarca.openvitals.data.mirror.openMirrorTestDatabase

class LatestRecordsTest {

    private val database = openMirrorTestDatabase()
    private val latest = LatestRecords(database.recordDao(), ownPackage = OwnPackage) { minute(60) }

    @After
    fun tearDown() = database.close()

    private fun minute(minute: Long) = Start.plusSeconds(minute * 60)

    private suspend fun steps(origin: String, endMinute: Long) = database.recordDao().upsert(
        listOf(
            MirrorSampleRecords.steps(
                start = minute(endMinute - 1),
                end = minute(endMinute),
                metadata = MirrorSampleRecords.metadata(
                    id = "$origin-$endMinute",
                    origin = origin,
                    clientRecordId = "client-$origin-$endMinute",
                ),
            ).toMirrorRow(),
        ),
    )

    @Test
    fun `Zepp's last record is the one told, and what this app wrote never is`() = runTest {
        assertThat(latest.latest()).isNull()

        steps(OwnPackage, endMinute = 55)
        assertThat(latest.latest()).isNull()

        steps("other.app", endMinute = 50)
        assertThat(latest.latest()).isEqualTo(LatestRecord(minute(50), fromZepp = false))

        steps(ZeppPackage, endMinute = 10)
        steps(ZeppPackage, endMinute = 40)
        assertThat(latest.latest()).isEqualTo(LatestRecord(minute(40), fromZepp = true))
    }

    @Test
    fun `a record that ends in the future does not say how far the data goes`() = runTest {
        steps(ZeppPackage, endMinute = 30)
        steps(ZeppPackage, endMinute = 90)

        assertThat(latest.latest()?.time).isEqualTo(minute(30))
    }

    private companion object {
        const val OwnPackage = "own.app"
    }
}
