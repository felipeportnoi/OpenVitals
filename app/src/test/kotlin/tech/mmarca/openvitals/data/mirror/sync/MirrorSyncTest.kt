package tech.mmarca.openvitals.data.mirror.sync

import android.content.Context
import android.util.Log
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.data.mirror.db.HealthMirrorDatabase
import tech.mmarca.openvitals.healthconnect.HealthConnectAccess

class MirrorSyncTest {

    private val access = mockk<HealthConnectAccess>(relaxed = true)
    private val mirrorAccess = mockk<HealthConnectMirrorAccess>()
    private val sync = MirrorSync(
        database = mockk<HealthMirrorDatabase>(relaxed = true),
        access = access,
        mirrorAccess = mirrorAccess,
        foregroundGate = mockk(relaxed = true),
        changeTime = mockk(relaxed = true),
        context = mockk<Context>(relaxed = true),
    )

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>(), any()) } returns 0
        coEvery { access.outbox.push(any()) } returns mockk(relaxed = true) { every { stopped } returns true }
    }

    @After
    fun tearDown() = unmockkStatic(Log::class)

    @Test
    fun `a refresh ends when nothing is pulled, and when the pull fails`() = runBlocking {
        every { mirrorAccess.enabled() } returns false
        withTimeout(RefreshLimitMillis) { sync.refresh() }

        every { mirrorAccess.enabled() } throws IllegalStateException("no Health Connect")
        withTimeout(RefreshLimitMillis) { sync.refresh() }
    }

    private companion object {
        const val RefreshLimitMillis = 5_000L
    }
}
