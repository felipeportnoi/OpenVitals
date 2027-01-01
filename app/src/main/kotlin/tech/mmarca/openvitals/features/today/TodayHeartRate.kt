package tech.mmarca.openvitals.features.today

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.theme.HeartColor
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** A day's heart rate: the last reading, how low and how high it went, and its line from midnight to midnight. */
@Immutable
data class HeartRateDay(
    val latestBpm: Long,
    val latestTime: Instant,
    val lowestBpm: Long,
    val highestBpm: Long,
    val line: List<LinePoint>,
)

private val LineStep: Duration = Duration.ofMinutes(10)
private const val LineFoot = 0.1f

/** The readings of [samples] on [date], their line in ten-minute means; null without one. */
internal fun heartRateDay(samples: List<HeartRateSample>, date: LocalDate, zone: ZoneId): HeartRateDay? {
    val start = date.atStartOfDay(zone).toInstant()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant()
    val day = samples.filter { !it.time.isBefore(start) && it.time.isBefore(end) }
    val latest = day.maxByOrNull { it.time } ?: return null
    val length = Duration.between(start, end).seconds.toFloat()
    val means = day.groupBy { Duration.between(start, it.time).seconds / LineStep.seconds }.toSortedMap()
        .mapValues { (_, readings) -> readings.map { it.beatsPerMinute }.average() }
    val low = means.values.min()
    val spread = means.values.max() - low
    return HeartRateDay(
        latestBpm = latest.beatsPerMinute,
        latestTime = latest.time,
        lowestBpm = day.minOf { it.beatsPerMinute },
        highestBpm = day.maxOf { it.beatsPerMinute },
        line = means.map { (step, mean) ->
            LinePoint(
                x = ((step + 0.5f) * LineStep.seconds / length).coerceAtMost(1f),
                y = if (spread == 0.0) 0.5f else LineFoot + (1 - 2 * LineFoot) * ((mean - low) / spread).toFloat(),
            )
        },
    )
}

/** The day's last heart rate over the line of the whole day. */
@Composable
internal fun HeartRateCard(
    heartRate: HeartRateDay?,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FigureCard(
        title = stringResource(R.string.screen_heart_rate),
        caption = heartRate?.let {
            stringResource(
                R.string.today_heart_rate_caption,
                it.latestTime.localTime(timeFormatter),
                unitFormatter.heartRate(it.lowestBpm).value,
                unitFormatter.heartRate(it.highestBpm).text,
            )
        } ?: stringResource(R.string.today_stress_missing),
        modifier = modifier,
        onClick = onClick,
        figure = {
            Text(
                text = figureText(heartRate?.let { unitFormatter.heartRate(it.latestBpm).text } ?: stringResource(R.string.today_value_missing)),
                style = numberStyle(CardFigureSize),
            )
        },
    ) {
        DayLineChart(heartRate?.line.orEmpty(), HeartColor, stringResource(R.string.today_heart_rate_line), it)
    }
}
