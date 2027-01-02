package tech.mmarca.openvitals.features.today

import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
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

/** A day's heart rate: the last reading, how low and how high it went, and its line from the start of the day to its end. */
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
    val start = date.personalStart(zone)
    val end = date.personalEnd(zone)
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

/** The heart rate right now when a sensor sends it, else the day's last one, over the line of the whole day. [liveBpm] is read here alone: it changes every second. */
@Composable
internal fun HeartRateCard(
    heartRate: HeartRateDay?,
    liveBpm: () -> Long?,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val live = liveBpm()
    FigureCard(
        title = stringResource(R.string.screen_heart_rate),
        caption = when {
            heartRate != null -> {
                val lowest = unitFormatter.heartRate(minOf(heartRate.lowestBpm, live ?: heartRate.lowestBpm)).value
                val highest = unitFormatter.heartRate(maxOf(heartRate.highestBpm, live ?: heartRate.highestBpm)).text
                if (live != null) {
                    stringResource(R.string.today_heart_rate_live_caption, lowest, highest)
                } else {
                    stringResource(R.string.today_heart_rate_caption, heartRate.latestTime.localTime(timeFormatter), lowest, highest)
                }
            }
            live != null -> stringResource(R.string.today_heart_rate_live)
            else -> stringResource(R.string.today_stress_missing)
        },
        modifier = modifier,
        onClick = onClick,
        figure = {
            Text(
                text = figureText((live ?: heartRate?.latestBpm)?.let { unitFormatter.heartRate(it).text } ?: stringResource(R.string.today_value_missing)),
                style = numberStyle(CardFigureSize),
            )
        },
    ) {
        DayLineChart(heartRate?.line.orEmpty(), HeartColor, stringResource(R.string.today_heart_rate_line), it)
    }
}
