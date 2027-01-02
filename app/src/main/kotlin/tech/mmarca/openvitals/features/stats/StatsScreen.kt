package tech.mmarca.openvitals.features.stats

import tech.mmarca.openvitals.core.period.currentDay
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.domain.daily.StressLevel
import tech.mmarca.openvitals.features.areas.color
import tech.mmarca.openvitals.features.areas.labelRes
import tech.mmarca.openvitals.features.dashboard.DashboardDailyGoals
import tech.mmarca.openvitals.features.dashboard.DashboardPresentationMapper
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId
import tech.mmarca.openvitals.features.dashboard.dashboardWidgetMeta
import tech.mmarca.openvitals.features.dashboard.dashboardWidgetTitle
import tech.mmarca.openvitals.features.rings.DayDetailDisplay
import tech.mmarca.openvitals.features.rings.DayDetailScaffold
import tech.mmarca.openvitals.features.rings.DayDetailViewModel
import tech.mmarca.openvitals.features.rings.Gutter
import tech.mmarca.openvitals.features.rings.text
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.BrandColors

/** Where the statistics lead. */
data class StatsNavigation(
    val onOpenTile: (DashboardWidgetId, LocalDate) -> Unit,
    val onOpenTrend: (DailyMetric, LocalDate) -> Unit,
    val onOpenHealthMonitor: (LocalDate) -> Unit,
    val onOpenSleep: (LocalDate) -> Unit,
    val onOpenRecovery: (LocalDate) -> Unit,
    val onOpenStrain: (LocalDate) -> Unit,
    val onOpenStress: (LocalDate) -> Unit,
    val onOpenAreaSleep: () -> Unit,
    val onOpenAreaHeart: () -> Unit,
    val onOpenAreaActivity: () -> Unit,
    val onOpenAreaBody: () -> Unit,
    val onOpenSummary: () -> Unit,
)

/**
 * The statistics tab: every metric of a day with its value and, where there is something to hold it against,
 * how it stands. The user's own pick comes first, then the groups; what has no data closes each group, folded.
 * Under them are the day's own screens and the areas.
 */
@Composable
fun StatsScreen(
    day: DayDetailViewModel,
    viewModel: StatsViewModel,
    unitFormatter: UnitFormatter,
    navigation: StatsNavigation,
) {
    val page = day.uiState.collectAsStateWithLifecycle().value.display
    val tiles by viewModel.tiles.collectAsStateWithLifecycle()
    val highlights by viewModel.highlights.collectAsStateWithLifecycle()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(listOf<Int>()) }
    LaunchedEffect(page) { page?.let(viewModel::load) }

    val figures = rememberTileFigures(tiles, unitFormatter)
    val (picked, groups) = remember(highlights) { statsSections(highlights) }
    DayDetailScaffold(day) { display ->
        item(key = "highlights") {
            SectionHeading(stringResource(R.string.stats_highlights), Gutter) {
                OpenVitalsTextButton(onClick = { showPicker = true }) { Text(stringResource(R.string.today_panel_customize)) }
            }
        }
        picked.forEach { entry -> statItem(entry, display, figures, unitFormatter, navigation) }
        groups.forEach { group ->
            statsGroup(
                group = group,
                display = display,
                figures = figures,
                tiles = tiles,
                unitFormatter = unitFormatter,
                navigation = navigation,
                isOpen = group.titleRes in opened,
                onToggle = { opened = if (group.titleRes in opened) opened - group.titleRes else opened + group.titleRes },
            )
        }
        item(key = "legend") { Quiet(R.string.stats_legend) }
        statsLinks(display.day.date, navigation)
    }
    if (showPicker) {
        HighlightsSheet(selected = highlights, onChange = viewModel::setHighlights, onDismiss = { showPicker = false })
    }
}

/** A tile's figure as text and its rating; a tile with nothing recorded is not in the map. */
private data class TileFigure(val value: String, val rating: RatingLevel?)

@Composable
private fun rememberTileFigures(tiles: StatsTilesState, unitFormatter: UnitFormatter): Map<DashboardWidgetId, TileFigure> =
    remember(tiles, unitFormatter) {
        val data = tiles.data ?: return@remember emptyMap()
        val models = DashboardPresentationMapper.build(data, DashboardDailyGoals(), unitFormatter, DateTimeFormatterProvider()).widgets
        StatsGroups.flatMap { it.entries }.filterIsInstance<StatEntry.Tile>().mapNotNull { (widget) ->
            tileValue(widget, data, models[widget], unitFormatter)?.let { widget to TileFigure(it, tileRating(widget, data, tiles.profile)) }
        }.toMap()
    }

private fun LazyListScope.statsGroup(
    group: StatsGroup,
    display: DayDetailDisplay,
    figures: Map<DashboardWidgetId, TileFigure>,
    tiles: StatsTilesState,
    unitFormatter: UnitFormatter,
    navigation: StatsNavigation,
    isOpen: Boolean,
    onToggle: () -> Unit,
) {
    val date = display.day.date
    val (known, missing) = group.entries.partition { it.hasValue(display, figures) }
    // A tile that was not read is not one without data.
    val waiting = if (tiles.data == null) missing.filterIsInstance<StatEntry.Tile>() else emptyList()
    val empty = missing - waiting.toSet()
    item(key = "group-${group.titleRes}") { SectionHeading(stringResource(group.titleRes), Gutter) }
    known.forEach { statItem(it, display, figures, unitFormatter, navigation) }
    if (waiting.isNotEmpty()) {
        if (tiles.failed) {
            item(key = "failed-${group.titleRes}") { Quiet(R.string.stats_not_loaded) }
            waiting.forEach { entry -> tileLink(entry.widget) { navigation.onOpenTile(entry.widget, date) } }
        } else {
            item(key = "waiting-${group.titleRes}") { Quiet(R.string.loading) }
        }
    }
    group.links.forEach { widget -> tileLink(widget) { navigation.onOpenTile(widget, date) } }
    if (empty.isEmpty()) return
    item(key = "empty-${group.titleRes}") {
        OpenVitalsListRow(
            title = stringResource(R.string.stats_empty, empty.size),
            icon = if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            onClick = onToggle,
            modifier = Gutter,
        )
    }
    if (isOpen) empty.forEach { statItem(it, display, figures, unitFormatter, navigation) }
}

private fun StatEntry.hasValue(display: DayDetailDisplay, figures: Map<DashboardWidgetId, TileFigure>): Boolean = when (this) {
    is StatEntry.Daily -> display.standings[metric]?.value != null
    is StatEntry.Tile -> widget in figures
    StatEntry.Stress -> display.stress?.latest != null
}

private fun LazyListScope.statItem(
    entry: StatEntry,
    display: DayDetailDisplay,
    figures: Map<DashboardWidgetId, TileFigure>,
    unitFormatter: UnitFormatter,
    navigation: StatsNavigation,
) {
    val date = display.day.date
    item(key = "stat-$entry") {
        when (entry) {
            is StatEntry.Daily -> DailyStatCard(entry.metric, display, unitFormatter) {
                entry.metric.detailWidget?.let { navigation.onOpenTile(it, date) } ?: navigation.onOpenTrend(entry.metric, date)
            }
            is StatEntry.Tile -> TileStatCard(entry.widget, figures[entry.widget]) { navigation.onOpenTile(entry.widget, date) }
            StatEntry.Stress -> StressStatCard(display, unitFormatter) { navigation.onOpenStress(date) }
        }
    }
}

@Composable
private fun DailyStatCard(metric: DailyMetric, display: DayDetailDisplay, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val standing = display.standings.getValue(metric)
    val verdict = standing.verdict(dayIsOver = display.day.date.isBefore(currentDay()))
    VerdictCard(
        icon = metric.icon,
        title = stringResource(metric.labelRes),
        detail = display.gapOf(metric)?.text() ?: standing.average?.let { stringResource(R.string.today_panel_average, metric.format(it, unitFormatter)) },
        value = standing.value?.let { metric.format(it, unitFormatter) },
        word = stringResource(verdict.labelRes),
        color = verdict.color,
        isGood = verdict.color == BrandColors.Good,
        onClick = onClick,
        modifier = Gutter,
    )
}

@Composable
private fun TileStatCard(widget: DashboardWidgetId, figure: TileFigure?, onClick: () -> Unit) {
    val rating = figure?.rating
    VerdictCard(
        icon = dashboardWidgetMeta(widget).icon,
        title = dashboardWidgetTitle(widget),
        detail = null,
        value = figure?.value,
        word = stringResource(
            when {
                figure == null -> R.string.today_plan_unknown
                rating == null -> R.string.stats_no_comparison
                else -> rating.labelRes
            },
        ),
        color = rating?.color(),
        isGood = rating != null && rating >= RatingLevel.GREAT,
        onClick = onClick,
        modifier = Gutter,
    )
}

@Composable
private fun StressStatCard(display: DayDetailDisplay, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val stress = display.stress
    val latest = stress?.latest
    val level = latest?.let(stress::levelOf)
    val isLow = level == StressLevel.LOW
    VerdictCard(
        icon = Icons.Outlined.MonitorHeart,
        title = stringResource(R.string.today_panel_stress),
        detail = null,
        value = latest?.let { stress.scale.format(it.score, unitFormatter) },
        word = stringResource(level?.labelRes ?: R.string.today_plan_unknown),
        color = if (isLow) BrandColors.Good else level?.color,
        isGood = isLow,
        onClick = onClick,
        modifier = Gutter,
    )
}

private fun LazyListScope.tileLink(widget: DashboardWidgetId, onClick: () -> Unit) {
    item(key = "tile-$widget") {
        OpenVitalsListRow(
            title = dashboardWidgetTitle(widget),
            icon = dashboardWidgetMeta(widget).icon,
            onClick = onClick,
            modifier = Gutter,
        )
    }
}

private fun LazyListScope.statsLinks(date: LocalDate, navigation: StatsNavigation) {
    item(key = "dayHeading") { SectionHeading(stringResource(R.string.health_tab_day), Gutter) }
    link("summary", R.string.stats_summary_title, Icons.Outlined.Dashboard, navigation.onOpenSummary)
    link("monitor", R.string.monitor_health_title, Icons.Outlined.HealthAndSafety) { navigation.onOpenHealthMonitor(date) }
    link("sleep", R.string.metric_sleep, Icons.Outlined.Bedtime) { navigation.onOpenSleep(date) }
    link("recovery", R.string.metric_recovery, Icons.Outlined.Bolt) { navigation.onOpenRecovery(date) }
    link("strain", R.string.metric_strain, Icons.Outlined.Speed) { navigation.onOpenStrain(date) }
    link("stress", R.string.monitor_stress_title, Icons.Outlined.MonitorHeart) { navigation.onOpenStress(date) }
    item(key = "areaHeading") { SectionHeading(stringResource(R.string.health_tab_areas), Gutter) }
    link("areaSleep", R.string.area_sleep_title, Icons.Outlined.Bedtime, navigation.onOpenAreaSleep)
    link("areaHeart", R.string.area_heart_title, Icons.Outlined.FavoriteBorder, navigation.onOpenAreaHeart)
    link("areaActivity", R.string.area_activity_title, Icons.AutoMirrored.Outlined.DirectionsRun, navigation.onOpenAreaActivity)
    link("areaBody", R.string.area_body_title, Icons.Outlined.MonitorWeight, navigation.onOpenAreaBody)
}

private fun LazyListScope.link(key: String, title: Int, icon: ImageVector, onClick: () -> Unit) {
    item(key = "link-$key") {
        OpenVitalsListRow(title = stringResource(title), icon = icon, onClick = onClick, modifier = Gutter)
    }
}

@Composable
private fun Quiet(text: Int, modifier: Modifier = Gutter) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
