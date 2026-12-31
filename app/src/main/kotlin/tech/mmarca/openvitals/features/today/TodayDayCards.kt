package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.TonightSleep
import tech.mmarca.openvitals.features.activity.exerciseTypeIcon
import tech.mmarca.openvitals.features.activity.exerciseTypeLabel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Radii
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

private val ValuePillWidth = 64.dp
private val ValuePillHeight = 36.dp
private val ValuePillShape = RoundedCornerShape(Radii.xs)
private val JournalDotSize = 30.dp

internal fun Instant.localTime(formatter: DateTimeFormatter): String =
    atZone(ZoneId.systemDefault()).toLocalTime().format(formatter)

/** The day's sleep and workouts, then what starts a workout with one tap, or adds one done before. */
@Composable
internal fun ActivitiesSection(
    activities: List<DayActivity>,
    date: LocalDate,
    canStart: Boolean,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column {
            CardLabel(
                stringResource(R.string.today_activities),
                Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
            )
            if (activities.isEmpty()) {
                Text(
                    text = stringResource(R.string.today_activities_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
            }
            activities.forEach { activity ->
                ActivityRow(
                    activity = activity,
                    unitFormatter = unitFormatter,
                    timeFormatter = timeFormatter,
                    onClick = {
                        activity.workoutId?.let(navigation.onOpenActivity) ?: navigation.onOpenSleep(date)
                    },
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            if (canStart) {
                CardLabel(
                    stringResource(R.string.today_quick_start),
                    Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    CardAction(
                        text = stringResource(R.string.today_start_strength),
                        icon = Icons.Outlined.FitnessCenter,
                        onClick = navigation.onStartStrength,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    CardAction(
                        text = stringResource(R.string.today_start_cardio),
                        icon = Icons.Outlined.FavoriteBorder,
                        onClick = navigation.onStartCardio,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            CardAction(
                text = stringResource(R.string.today_add_activity),
                icon = Icons.Outlined.Add,
                onClick = navigation.onAddActivity,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ActivityRow(
    activity: DayActivity,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onClick: () -> Unit,
) {
    val isSleep = activity.workoutId == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = ValuePillWidth)
                .height(ValuePillHeight)
                .clip(ValuePillShape)
                .background(if (isSleep) BrandColors.Sleep else BrandColors.Strain)
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = activity.exerciseType?.let { exerciseTypeIcon(it) } ?: Icons.Outlined.Bedtime,
                contentDescription = null,
                tint = BrandColors.OnData,
                modifier = Modifier
                    .padding(end = Spacing.xs)
                    .size(IconSizes.tiny),
            )
            Text(
                text = activity.strain?.let(::formatStrain)
                    ?: activity.duration.toMinutes().let { "%d:%02d".format(it / 60, it % 60) },
                style = numberStyle(14.sp),
                color = BrandColors.OnData,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    isSleep -> stringResource(R.string.today_activity_sleep)
                    else -> activity.title ?: exerciseTypeLabel(activity.exerciseType ?: 0)
                }.uppercaseLabel(),
                style = microLabelStyle(12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = unitFormatter.duration(activity.duration.toMillis()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = activity.start.localTime(timeFormatter), style = MaterialTheme.typography.bodySmall)
            Text(
                text = activity.end.localTime(timeFormatter),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Tonight: the bedtime the need asks for, and what wakes the user. */
@Composable
internal fun TonightSection(
    tonight: TonightSleep,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onEditAlarm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                CardLabel(stringResource(R.string.today_tonight_title))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeFigure(stringResource(R.string.today_tonight_bedtime), tonight.bedtime.format(timeFormatter))
                    HorizontalDivider(
                        color = BrandColors.Sleep,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = Spacing.md),
                    )
                    TimeFigure(
                        stringResource(
                            if (tonight.wakeIsAlarm) R.string.today_tonight_alarm else R.string.today_tonight_wake,
                        ),
                        tonight.wakeTime.format(timeFormatter),
                    )
                }
                Text(
                    text = stringResource(R.string.today_tonight_need, unitFormatter.duration(tonight.need.toMillis())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CardAction(
                text = stringResource(R.string.today_tonight_edit_alarm),
                icon = null,
                onClick = onEditAlarm,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TimeFigure(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = numberStyle(26.sp))
    }
}

/** The week's journal days, ticked once answered, over the way into the journal. */
@Composable
internal fun JournalCard(week: List<JournalDay>, today: LocalDate, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth(), onClick = onOpen) {
        Column {
            CardLabel(stringResource(R.string.today_journal_title), Modifier.padding(Spacing.lg))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                week.forEach { day -> JournalDayMark(day, isToday = day.date == today) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CardAction(
                text = stringResource(R.string.today_journal_affects),
                icon = Icons.Outlined.TrackChanges,
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun JournalDayMark(day: JournalDay, isToday: Boolean) {
    val locale = LocalLocale.current.platformLocale
    val description = stringResource(
        if (day.answered) R.string.today_journal_answered else R.string.today_journal_open,
        day.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(
            text = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
            style = MaterialTheme.typography.labelMedium,
            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
        val ring = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant
        Box(
            modifier = Modifier
                .size(JournalDotSize)
                .clip(CircleShape)
                .then(
                    if (day.answered) Modifier.background(BrandColors.Good) else Modifier.border(1.5.dp, ring, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (day.answered) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = BrandColors.OnData,
                    modifier = Modifier.size(IconSizes.small),
                )
            }
        }
    }
}

/** A card's small spaced title. */
@Composable
internal fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercaseLabel(),
        style = microLabelStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A line across a card's foot that does something. */
@Composable
internal fun CardAction(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .height(LayoutMetrics.actionRowHeight)
            .padding(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSizes.small))
        }
        Text(
            text = text.uppercaseLabel(),
            style = microLabelStyle(),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = if (icon != null) Spacing.sm else Dp.Hairline),
        )
    }
}

/** A section's heading, with an optional action beside it. */
@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action()
    }
}

@Composable
internal fun ForwardChevron() {
    Icon(
        imageVector = Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(IconSizes.small),
    )
}
