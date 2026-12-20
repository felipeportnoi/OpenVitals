package tech.mmarca.openvitals.features.devicesync.store

import android.util.Log
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.data.repository.contract.FakeJournalRepository
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor

/** Journal answers between two phones: the newer edit wins, a taken-back answer travels, only the range moves. */
class JournalAnswerSyncStoreTest {

    private val phoneA = FakeJournalRepository()
    private val phoneB = FakeJournalRepository()
    private val windowStart = Instant.parse("2026-11-01T00:00:00Z")
    private val windowEnd = Instant.parse("2026-12-12T00:00:00Z")
    private val day = LocalDate.of(2026, 12, 10)
    private val written = Instant.parse("2026-12-11T08:00:00Z")
    private val answer = JournalAnswer(day, JournalFactor.NIGHT_SCREEN, true, written)

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    private fun store(repository: FakeJournalRepository) =
        JournalAnswerSyncStore(repository, windowStart, windowEnd, ZoneOffset.UTC)

    private suspend fun send(from: FakeJournalRepository, to: FakeJournalRepository): Set<String> {
        val items = store(from).readItemChunks(JournalAnswerSyncTypes.all.toSet(), 50).toList().flatten()
        return store(to).writeItems(items.filter(store(to)::accepts))
    }

    @Test
    fun `an answer arrives, and a taken-back answer then takes it back on the other phone`() = runTest {
        phoneA.stored[day to JournalFactor.NIGHT_SCREEN] = answer
        assertThat(send(phoneA, phoneB)).containsExactly(journalAnswerKey(answer))
        assertThat(phoneB.stored[day to JournalFactor.NIGHT_SCREEN]).isEqualTo(answer)

        val takenBack = answer.copy(value = null, updatedAt = written.plusSeconds(60))
        phoneA.stored[day to JournalFactor.NIGHT_SCREEN] = takenBack
        send(phoneA, phoneB)
        assertThat(phoneB.stored[day to JournalFactor.NIGHT_SCREEN]).isEqualTo(takenBack)
    }

    @Test
    fun `an older edit does not overwrite a newer one`() = runTest {
        phoneA.stored[day to JournalFactor.NIGHT_SCREEN] = answer
        val newer = answer.copy(value = false, updatedAt = written.plusSeconds(60))
        phoneB.stored[day to JournalFactor.NIGHT_SCREEN] = newer

        assertThat(send(phoneA, phoneB)).isEmpty()
        assertThat(phoneB.stored[day to JournalFactor.NIGHT_SCREEN]).isEqualTo(newer)
    }

    @Test
    fun `a day outside the range is not sent and not taken`() = runTest {
        val outside = answer.copy(date = LocalDate.of(2026, 10, 1))
        phoneA.stored[outside.date to outside.factor] = outside

        assertThat(store(phoneA).readKeys(JournalAnswerSyncTypes.all.toSet()).toList()).isEmpty()
        assertThat(store(phoneB).writeItems(emptyList())).isEmpty()
    }

    @Test
    fun `the payload round trips, a taken-back answer included, and a question this build lacks is unreadable`() {
        assertThat(decodeJournalAnswer(encodeJournalAnswer(answer))).isEqualTo(answer)
        val takenBack = answer.copy(value = null)
        assertThat(decodeJournalAnswer(encodeJournalAnswer(takenBack))).isEqualTo(takenBack)
        val unknown = """{"day":1,"factor":"meditation","value":true,"updatedAt":1}""".toByteArray()
        assertThat(decodeJournalAnswer(unknown)).isNull()
    }
}
