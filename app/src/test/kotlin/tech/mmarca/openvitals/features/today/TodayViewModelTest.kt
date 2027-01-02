package tech.mmarca.openvitals.features.today

import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.openstrap.protocol.services.StepTotals
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.mirror.read.LatestRecords
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.repository.contract.DefaultPanelMetrics
import tech.mmarca.openvitals.data.repository.contract.FakeJournalRepository
import tech.mmarca.openvitals.data.repository.contract.FakePreferences
import tech.mmarca.openvitals.data.repository.contract.TodayPanelPreferences
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.features.journal.ScreenUseSource
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.util.MainDispatcherRule

class TodayViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.now()
    private val copyChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val history = mockk<DailyHistorySource> {
        coEvery { loadRings(any(), any(), any(), any()) } answers { emptyHistoryReads(firstArg(), secondArg()) }
        coEvery { loadFigures(any(), any(), any()) } returns HistoryFigures()
    }
    private val mirrorSync = mockk<MirrorSync> {
        every { dataChanged } returns copyChanged
        coEvery { refresh() } returns Unit
    }
    private val strapSync = mockk<StrapSync>()
    private val strapSettings = mockk<StrapSettings> {
        every { enabled } returns false
        every { latestRecord } returns null
        every { lowBattery(any()) } returns null
    }

    private var hear: (StepTotals?) -> Unit = {}

    private val viewModels = mutableListOf<TodayViewModel>()

    private fun viewModel() = TodayViewModel(
        historySource = history,
        journalRepository = FakeJournalRepository(),
        screenUseSource = mockk<ScreenUseSource> { every { hasAccess() } returns false },
        nextAlarmSource = { null },
        dailyGoalPreferences = FakePreferences(),
        panelPreferences = mockk<TodayPanelPreferences> { every { panelMetricsFlow } returns MutableStateFlow(DefaultPanelMetrics) },
        latestRecords = mockk<LatestRecords> { coEvery { latest() } returns null },
        mirrorSync = mirrorSync,
        strapSync = strapSync,
        strapSettings = strapSettings,
        liveHeartRateSource = { onSteps ->
            hear = onSteps
            flowOf(72L)
        },
    ).also { viewModels += it }

    /** A load a test does not wait for would end after the main dispatcher is gone, and fail the next test. */
    @After fun endLoads() = runBlocking { viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }

    /** The pass over the samples runs off the main thread, so the page is waited for. */
    private suspend fun TodayViewModel.settled() =
        uiState.first { !it.isLoading && !it.isPulling && (it.error != null || it.display?.comparison != null) }

    private fun strapAnswers(result: StrapSyncState) {
        every { strapSettings.enabled } returns true
        coEvery { strapSync.readIfEnabled() } returns result
    }

    @Test fun `a day with nothing recorded is a page that says so, not an error`() = runTest {
        val state = viewModel().settled()

        assertThat(state.error).isNull()
        assertThat(state.display!!.recovery).isNull()
        assertThat(state.display.day.rings.recoveryGap).isEqualTo(RecoveryGap.NO_HRV)
        assertThat(state.display.strainGap).isEqualTo(StrainGap.NO_HEART_RATE)
    }

    @Test fun `the heart rate right now is shown on today's page alone`() = runTest {
        val vm = viewModel()
        assertThat(vm.liveHeartRate.first { it != null }).isEqualTo(72)

        vm.previousDay()
        backgroundScope.launch { vm.liveHeartRate.collect {} }
        assertThat(vm.liveHeartRate.first { it == null }).isNull()
    }

    @Test fun `a missing grant is told apart, and the next visit reads again`() = runTest {
        coEvery { history.loadRings(any(), any(), any(), any()) } throws SecurityException("no grant")
        val vm = viewModel()
        assertThat(vm.settled().error).isEqualTo(ScreenError.PermissionDenied)

        coEvery { history.loadRings(any(), any(), any(), any()) } answers { emptyHistoryReads(firstArg(), secondArg()) }
        vm.resume()
        vm.resume()

        assertThat(vm.uiState.first { it.display?.comparison != null }.error).isNull()
    }

    @Test fun `coming back keeps the day the user chose and the figures already read`() = runTest {
        val vm = viewModel()
        vm.settled()
        vm.previousDay()
        vm.uiState.first { it.selectedDate == today.minusDays(1) && it.display?.comparison != null }

        vm.resume()
        vm.resume()
        val state = vm.settled()

        assertThat(state.selectedDate).isEqualTo(today.minusDays(1))
        coVerify(exactly = 2) { history.loadFigures(any(), any(), any()) }
    }

    @Test fun `a refresh that cannot reach Health Connect still reads the day`() = runTest {
        coEvery { mirrorSync.refresh() } throws IllegalStateException("refused")
        val vm = viewModel()
        vm.settled()

        vm.refresh()

        assertThat(vm.settled().error).isNull()
        coVerify(exactly = 2) { history.loadRings(any(), today, any(), any()) }
        coVerify(exactly = 0) { strapSync.readIfEnabled() }
    }

    @Test fun `a band that does not answer is said, over the day as it was`() = runTest {
        strapAnswers(StrapSyncState.Failed(StrapFailure.NOT_FOUND))
        val vm = viewModel()
        vm.settled()

        vm.refresh()
        val state = vm.settled()

        assertThat(state.strapFailed).isTrue()
        assertThat(state.display).isNotNull()
        coVerify(exactly = 1) { mirrorSync.refresh() }

        strapAnswers(StrapSyncState.Done(records = 3, partial = false))
        vm.refresh()
        assertThat(vm.settled().strapFailed).isFalse()
        // Before the band, for what Zepp wrote, and after it, for what the band brought.
        coVerify(exactly = 3) { mirrorSync.refresh() }
    }

    @Test fun `the band is read on opening when it is due, and the live heart rate waits for it`() = runTest {
        val answer = CompletableDeferred<StrapSyncState>()
        every { strapSync.isDue(any()) } returns true
        coEvery { strapSync.readUnasked() } coAnswers { answer.await() }
        val vm = viewModel()
        backgroundScope.launch { vm.liveHeartRate.collect {} }
        vm.settled()

        vm.refreshStrapIfDue(opened = true)
        vm.refreshStrapIfDue(opened = true)
        assertThat(vm.uiState.value.isReadingStrap).isTrue()
        assertThat(vm.uiState.value.isPulling).isFalse()
        vm.liveHeartRate.first { it == null }

        answer.complete(StrapSyncState.Failed(StrapFailure.NOT_FOUND))
        val state = vm.uiState.first { !it.isReadingStrap }
        assertThat(state.strapFailed).isTrue()
        vm.liveHeartRate.first { it == 72L }
        coVerify(exactly = 1) { strapSync.readUnasked() }
    }

    @Test fun `the live heart rate is back while the copy still takes what the band brought`() = runTest {
        val copied = CompletableDeferred<Unit>()
        every { strapSync.isDue(any()) } returns true
        coEvery { strapSync.readUnasked() } returns StrapSyncState.Done(records = 3, partial = false)
        val vm = viewModel()
        vm.settled()
        backgroundScope.launch { vm.liveHeartRate.collect {} }
        coEvery { mirrorSync.refresh() } returns Unit coAndThen { copied.await() }

        vm.refreshStrapIfDue(opened = true)
        vm.liveHeartRate.first { it == 72L }
        assertThat(vm.uiState.value.isReadingStrap).isFalse()
        coVerify(exactly = 1) { history.loadRings(any(), any(), any(), any()) }

        copied.complete(Unit)
        coVerify(timeout = 5_000, exactly = 2) { history.loadRings(any(), any(), any(), any()) }
    }

    @Test fun `a band that did not answer leaves the page as it was`() = runTest {
        every { strapSync.isDue(any()) } returns true
        coEvery { strapSync.readUnasked() } returns StrapSyncState.Failed(StrapFailure.NOT_FOUND)
        val vm = viewModel()
        vm.settled()
        vm.refreshStrapIfDue(opened = true)
        assertThat(vm.uiState.first { it.strapFailed }.isLoading).isFalse()
        coVerify(exactly = 1) { history.loadRings(any(), any(), any(), any()) }
    }

    @Test fun `the band's steps show live, stay when it goes and only on today's page`() = runTest {
        every { strapSettings.enabled } returns true
        coEvery { history.loadFigures(any(), any(), any()) } returns HistoryFigures(steps = mapOf(today to 50L))
        val vm = viewModel()
        backgroundScope.launch { vm.liveHeartRate.collect {} }
        backgroundScope.launch { vm.movement.collect {} }
        vm.settled()
        assertThat(vm.movement.first { it?.steps != null }).isEqualTo(MovementNow(50, null, null, isLive = false))

        vm.liveHeartRate.first { it == 72L }
        // Far too many for the distance: counted on from the history.
        hear(StepTotals(8969, 42, 5))
        vm.movement.first { it?.distanceMeters == 42 }
        hear(StepTotals(8979, 50, 6))
        assertThat(vm.movement.first { it?.distanceMeters == 50 }).isEqualTo(MovementNow(60, 50, 6, isLive = true))
        hear(null)
        assertThat(vm.movement.first { it?.isLive == false }).isEqualTo(MovementNow(60, 50, 6, isLive = false))

        vm.previousDay()
        vm.movement.first { it == null }
    }

    @Test fun `a band read a moment ago is left alone`() = runTest {
        every { strapSync.isDue(any()) } returns false
        val vm = viewModel()
        vm.settled()
        vm.refreshStrapIfDue(opened = true)
        assertThat(vm.uiState.value.isReadingStrap).isFalse()
    }

    @Test fun `news in the copy reads the day again`() = runTest {
        val vm = viewModel()
        vm.settled()

        copyChanged.emit(Unit)
        vm.settled()

        coVerify(exactly = 2) { history.loadRings(any(), today, any(), any()) }
    }
}
