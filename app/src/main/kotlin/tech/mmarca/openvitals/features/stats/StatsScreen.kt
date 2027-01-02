package tech.mmarca.openvitals.features.stats

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.period.currentDay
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
import tech.mmarca.openvitals.features.today.ForwardChevron
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing

/** Where the statistics lead. */
data class StatsNavigation(
    val onOpenTile: (DashboardWidgetId, LocalDate) -> Unit,
    val onOpenTrend: (DailyMetric, LocalDate) -> Unit,
    val onOpenHealthMonitor: (LocalDate) -> Unit,
    val onOpenSleep: (LocalDate) -> Unit,
    val onOpenRecovery: (LocalDate) -> Unit,
    val onOpenStrain: (LocalDate) -> Unit,
    val onOpenStress: (LocalDate) -> Unit,
    val onOpenStrap: (LocalDate) -> Unit,
    val onOpenArea: (StatsSection) -> Unit,
    val onOpenSummary: () -> Unit,
    val onCustomize: () -> Unit,
)

/**
 * The statistics tab: what the user keeps on, each statistic once, with its value and how it stands. What they
 * feature comes first, then the sections, whose headings open the area screens; what has no data is folded at the end.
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
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    LaunchedEffect(page, layout) { page?.let { viewModel.load(it, layout) } }
    DayDetailScaffold(day) { display -> statsContent(StatsPage(display, layout, tiles), unitFormatter, navigation) }
}

/** What the tab draws: the day, the user's layout and the day summary's figures. */
internal class StatsPage(val display: DayDetailDisplay, val layout: StatsLayout, val tiles: StatsTilesState)

internal fun LazyListScope.statsContent(page: StatsPage, unitFormatter: UnitFormatter, navigation: StatsNavigation) {
    val display = page.display
    val layout = page.layout
    val date = display.day.date
    val figures = tileFigures(page.tiles, layout.shown, unitFormatter)
    val empty = layout.shown.filter { it.isEmpty(display, figures, page.tiles) }
    item(key = "customize") {
        Row(modifier = Gutter.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OpenVitalsTextButton(onClick = navigation.onCustomize) {
                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.padding(end = Spacing.sm).size(IconSizes.small))
                Text(stringResource(R.string.today_panel_customize))
            }
        }
    }
    fun cards(entries: List<StatEntry>) = entries.forEach { entry ->
        item(key = entry.id) {
            StatCard(entry, display, figures, page.tiles, unitFormatter, navigation, Modifier.animateItem())
        }
    }
    val featured = layout.featured - empty.toSet()
    if (featured.isNotEmpty()) {
        item(key = "featured") { SectionHeading(stringResource(R.string.stats_highlights), Gutter.animateItem()) }
        cards(featured)
    }
    for (section in StatsSection.entries) {
        val shown = layout.shownIn(section) - empty.toSet()
        if (shown.isEmpty()) continue
        item(key = section) {
            SectionHeading(
                text = stringResource(section.titleRes),
                modifier = Modifier.animateItem().clickable(role = Role.Button) { navigation.onOpenArea(section) }.then(Gutter),
            ) { ForwardChevron() }
        }
        cards(shown)
    }
    if (layout.shown.isEmpty()) item(key = "allOff") { Quiet(R.string.stats_all_off) }
    if (page.tiles.failed) item(key = "failed") { Quiet(R.string.stats_not_loaded) }
    if (empty.isNotEmpty()) item(key = "empty") { EmptyStats(empty, Modifier.animateItem()) { entry -> navigation.open(entry, date) } }
    item(key = "summary") {
        OpenVitalsListRow(stringResource(R.string.stats_summary_title), Gutter.padding(top = Spacing.md), Icons.Outlined.Dashboard, onClick = navigation.onOpenSummary)
    }
    item(key = "monitor") {
        OpenVitalsListRow(stringResource(R.string.monitor_health_title), Gutter, Icons.Outlined.HealthAndSafety, onClick = { navigation.onOpenHealthMonitor(date) })
    }
    item(key = "legend") { Quiet(R.string.stats_legend) }
}

/** A tile's figure as text and its rating; a tile with nothing recorded is not in the map. */
private data class TileFigure(val value: String, val rating: RatingLevel?)

private fun tileFigures(tiles: StatsTilesState, entries: List<StatEntry>, unitFormatter: UnitFormatter): Map<DashboardWidgetId, TileFigure> {
    val data = tiles.data ?: return emptyMap()
    val models = DashboardPresentationMapper.build(data, DashboardDailyGoals(), unitFormatter, DateTimeFormatterProvider()).widgets
    return entries.filterIsInstance<StatEntry.Tile>().mapNotNull { (widget) ->
        tileValue(widget, data, models[widget], unitFormatter)?.let { widget to TileFigure(it, tileRating(widget, data, tiles.profile)) }
    }.toMap()
}

/** Read, and nothing was there: a tile that was not read is not one without data. */
private fun StatEntry.isEmpty(display: DayDetailDisplay, figures: Map<DashboardWidgetId, TileFigure>, tiles: StatsTilesState): Boolean = when (this) {
    is StatEntry.Daily -> display.standings[metric]?.value == null
    is StatEntry.Tile -> tiles.data != null && widget !in figures
    is StatEntry.Link -> false
    is StatEntry.Strap -> tiles.strap != null && tiles.strap.textOf(figure) == null
    StatEntry.Stress -> display.stress?.latest == null
}

/** The statistic's own screen, with every record of it, or its trend when it has none. */
private fun StatsNavigation.open(entry: StatEntry, date: LocalDate) = when (entry) {
    is StatEntry.Daily -> when (entry.metric) {
        DailyMetric.SLEEP_SCORE -> onOpenSleep(date)
        DailyMetric.RECOVERY -> onOpenRecovery(date)
        DailyMetric.STRAIN -> onOpenStrain(date)
        else -> entry.metric.detailWidget?.let { onOpenTile(it, date) } ?: onOpenTrend(entry.metric, date)
    }
    is StatEntry.Tile -> onOpenTile(entry.widget, date)
    is StatEntry.Link -> onOpenTile(entry.widget, date)
    is StatEntry.Strap -> onOpenStrap(date)
    StatEntry.Stress -> onOpenStress(date)
}

@Composable
private fun StatCard(
    entry: StatEntry,
    display: DayDetailDisplay,
    figures: Map<DashboardWidgetId, TileFigure>,
    tiles: StatsTilesState,
    unitFormatter: UnitFormatter,
    navigation: StatsNavigation,
    modifier: Modifier,
) {
    val onClick = { navigation.open(entry, display.day.date) }
    val placed = modifier.then(Gutter)
    when (entry) {
        is StatEntry.Daily -> DailyStatCard(entry.metric, display, unitFormatter, onClick, placed)
        is StatEntry.Tile -> TileStatCard(entry.widget, figures[entry.widget], isLoading = tiles.data == null && !tiles.failed, onClick, placed)
        is StatEntry.Link -> OpenVitalsListRow(entry.label(), placed, entry.icon, onClick = onClick)
        is StatEntry.Strap -> StrapStatCard(entry.figure, tiles.strap, onClick, placed)
        StatEntry.Stress -> StressStatCard(display, unitFormatter, onClick, placed)
    }
}

/** What is on and has nothing recorded that day, under a count. */
@Composable
private fun EmptyStats(entries: List<StatEntry>, modifier: Modifier, onOpen: (StatEntry) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.then(Gutter).animateContentSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { isOpen = !isOpen }.padding(vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(stringResource(R.string.stats_empty, entries.size), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = muted)
            Icon(if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = muted)
        }
        if (isOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                entries.forEach { entry -> OpenVitalsListRow(entry.label(), icon = entry.icon, onClick = { onOpen(entry) }) }
            }
        }
    }
}

@Composable
private fun DailyStatCard(metric: DailyMetric, display: DayDetailDisplay, unitFormatter: UnitFormatter, onClick: () -> Unit, modifier: Modifier) {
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
        modifier = modifier,
    )
}

@Composable
private fun TileStatCard(widget: DashboardWidgetId, figure: TileFigure?, isLoading: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val rating = figure?.rating
    VerdictCard(
        icon = dashboardWidgetMeta(widget).icon,
        title = dashboardWidgetTitle(widget),
        detail = null,
        value = figure?.value,
        word = stringResource(
            when {
                isLoading -> R.string.loading
                figure == null -> R.string.today_plan_unknown
                rating == null -> R.string.stats_no_comparison
                else -> rating.labelRes
            },
        ),
        color = rating?.color(),
        isGood = rating != null && rating >= RatingLevel.GREAT,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun StressStatCard(display: DayDetailDisplay, unitFormatter: UnitFormatter, onClick: () -> Unit, modifier: Modifier) {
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
        modifier = modifier,
    )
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

@Composable
internal fun StatEntry.label(): String = when (this) {
    is StatEntry.Daily -> stringResource(metric.labelRes)
    is StatEntry.Tile -> dashboardWidgetTitle(widget)
    is StatEntry.Link -> dashboardWidgetTitle(widget)
    is StatEntry.Strap -> stringResource(figure.labelRes)
    StatEntry.Stress -> stringResource(R.string.today_panel_stress)
}

internal val StatEntry.icon: ImageVector
    @Composable get() = when (this) {
        is StatEntry.Daily -> metric.icon
        is StatEntry.Tile -> dashboardWidgetMeta(widget).icon
        is StatEntry.Link -> dashboardWidgetMeta(widget).icon
        is StatEntry.Strap -> figure.icon
        StatEntry.Stress -> Icons.Outlined.MonitorHeart
    }
