package tech.mmarca.openvitals.features.journal

import tech.mmarca.openvitals.core.period.currentDay
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DayNavigator
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.Spacing

private val ContentMaxWidth = 720.dp

/**
 * The journal tab: answer a few questions about a day, and see how the next
 * morning's recovery differs with and without each habit.
 */
@Composable
fun JournalScreen(viewModel: JournalViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Also re-checks Usage access on the way back from its settings page.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.TODAY,
        isLoading = state.isLoading,
        refreshKey = state.selectedDate,
    ) { _ ->
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.display != null,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val display = state.display
            when {
                state.isLoading && display == null -> FullScreenLoading()
                state.error != null && display == null ->
                    ErrorMessage(state.error?.resolve() ?: stringResource(R.string.unknown_error))
                display != null -> JournalContent(
                    date = state.selectedDate,
                    display = display,
                    screenUseAccess = state.screenUseAccess,
                    onOpenUsageAccess = { context.openUsageAccessSettings() },
                    onPreviousDay = viewModel::previousDay,
                    onNextDay = viewModel::nextDay,
                    onOpenCalendar = { showDatePicker = true },
                    onAnswer = viewModel::answer,
                )
                else -> ErrorMessage(stringResource(R.string.message_no_dashboard_data))
            }
        }
        if (showDatePicker) {
            HealthDatePickerDialog(
                selectedDate = state.selectedDate,
                onDismiss = { showDatePicker = false },
                onConfirm = { date ->
                    showDatePicker = false
                    viewModel.selectDate(date)
                },
            )
        }
    }
}

@Composable
private fun JournalContent(
    date: LocalDate,
    display: JournalDisplay,
    screenUseAccess: Boolean,
    onOpenUsageAccess: () -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenCalendar: () -> Unit,
    onAnswer: (JournalFactor, Boolean?) -> Unit,
) {
    val cardModifier = Modifier.padding(horizontal = Spacing.lg)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                DayNavigator(
                    date = date,
                    canGoForward = date.isBefore(currentDay()),
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onOpenCalendar = onOpenCalendar,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
            }
            item { JournalDayCard(display.rows, onAnswer, modifier = cardModifier) }
            if (!screenUseAccess) {
                item { ScreenUseGrantCard(onGrant = onOpenUsageAccess, modifier = cardModifier) }
            }
            item { JournalImpactCard(display.impacts, display.daysWithRecovery, modifier = cardModifier) }
            item {
                Text(
                    text = stringResource(R.string.journal_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
                )
            }
        }
    }
}

/** Opens Usage access, on this app's own page where the system offers one, else on the list. */
private fun Context.openUsageAccessSettings() {
    val withPackage = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", packageName, null))
    try {
        startActivity(withPackage)
    } catch (_: ActivityNotFoundException) {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            // No Usage access page on this phone: the card stays, and the question stays manual.
        }
    }
}
