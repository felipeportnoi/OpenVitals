package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.dateNavigationSwipe
import tech.mmarca.openvitals.ui.components.localizedDayTitle
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

/** The lighter tone the home screen starts from; the app bar above it takes it too. */
@Composable
@ReadOnlyComposable
internal fun homeBackdropTop(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

/** Where the backdrop has settled into the page's own colour, so the cards below stand out from it. */
private const val BackdropEnd = 0.4f

/** The home screen's ground: lighter behind the rings, the page's colour from there down. */
@Composable
internal fun Modifier.homeBackdrop(): Modifier =
    background(Brush.verticalGradient(0f to homeBackdropTop(), BackdropEnd to MaterialTheme.colorScheme.background))

/** The day in a pill between two arrows; a tap on it opens the calendar, a swipe changes the day. */
@Composable
internal fun DayPill(
    date: LocalDate,
    canGoForward: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .dateNavigationSwipe(canGoForward = canGoForward, onPrevious = onPreviousDay, onNext = onNextDay),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPreviousDay) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.cd_previous_day))
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.cd_open_calendar), onClick = onOpenCalendar)
                .heightIn(min = LayoutMetrics.minTouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = localizedDayTitle(date).uppercaseLabel(),
                style = microLabelStyle(),
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                    .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            )
        }
        IconButton(onClick = onNextDay, enabled = canGoForward) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.cd_next_day))
        }
    }
}

private val NumberSize = 18.sp
private const val MiniRingStroke = 0.15f

/** The three rings again, small, held at the top once the big ones have scrolled away. */
@Composable
internal fun SummaryBar(display: TodayDisplay, unitFormatter: UnitFormatter, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            // The figures themselves are further up for a screen reader.
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        summaryRings(display).forEach { ring ->
            val value = display.day.metrics[ring.metric]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                RingGauge(
                    fraction = ring.fraction(value),
                    color = ring.color,
                    modifier = Modifier.size(IconSizes.medium),
                    strokeShare = MiniRingStroke,
                    // Filled already: they are the big ones, made small.
                    durationMillis = 0,
                ) {}
                Text(
                    text = value?.let { ring.metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing),
                    style = numberStyle(NumberSize),
                )
            }
        }
    }
}
