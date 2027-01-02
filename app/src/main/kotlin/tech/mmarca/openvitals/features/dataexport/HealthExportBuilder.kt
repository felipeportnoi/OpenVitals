package tech.mmarca.openvitals.features.dataexport

import tech.mmarca.openvitals.core.period.personalDay
import tech.mmarca.openvitals.core.period.currentDay
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.model.DailySteps
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.export.stageSoleExport
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.data.repository.VitalsPeriodMetric
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.HydrationRepository
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.data.repository.contract.MindfulnessRepository
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.data.repository.contract.VitalsRepository
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailyMetricGroup
import tech.mmarca.openvitals.domain.daily.HistoryDay
import tech.mmarca.openvitals.domain.daily.TimedMeal
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.mealsByTime
import tech.mmarca.openvitals.domain.model.minutesByStartDate
import tech.mmarca.openvitals.domain.report.HealthExport
import tech.mmarca.openvitals.domain.report.HealthExportFormat
import tech.mmarca.openvitals.domain.report.HealthExportLog
import tech.mmarca.openvitals.domain.report.HealthExportMetric
import tech.mmarca.openvitals.domain.report.HealthExportSection
import tech.mmarca.openvitals.domain.report.HealthExportWords
import tech.mmarca.openvitals.domain.report.renderHealthExport
import tech.mmarca.openvitals.features.activity.exerciseTypeLabel
import tech.mmarca.openvitals.features.journal.labelRes
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.daysBetween
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.features.today.toInputs
import tech.mmarca.openvitals.healthconnect.withHealthConnectReadOutcome

/** Health Connect refused a read, so the file would call recorded days empty. */
class HealthExportIncomplete : Exception()

/**
 * Reads every daily statistic of some days, writes them as text and leaves the file in the cache
 * for the user to save or share. The figures of the home screen come from the code it uses, so
 * the file shows the numbers the app shows.
 */
class HealthExportBuilder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val unitFormatter: UnitFormatter,
    private val historySource: DailyHistorySource,
    private val heartRepository: HeartRepository,
    private val vitalsRepository: VitalsRepository,
    private val activityRepository: ActivityRepository,
    private val bodyRepository: BodyRepository,
    private val nutritionRepository: NutritionRepository,
    private val hydrationRepository: HydrationRepository,
    private val mindfulnessRepository: MindfulnessRepository,
    private val journalRepository: JournalRepository,
) {
    /** The [days] days up to [last], as a file in [format]. */
    suspend fun build(days: Int, format: HealthExportFormat, last: LocalDate = currentDay()): File {
        val first = last.minusDays(days - 1L)
        val read = withHealthConnectReadOutcome { load(first, last) }
        if (read.degraded) throw HealthExportIncomplete()
        return withContext(Dispatchers.IO) {
            File(context.cacheDir, CacheDirectory).stageSoleExport("be-healthy-${first}_$last.${format.extension}") { output ->
                output.write(renderHealthExport(read.value, format).toByteArray())
            }
        }
    }

    internal suspend fun load(first: LocalDate, last: LocalDate): HealthExport = coroutineScope {
        val zone = ZoneId.systemDefault()
        val dates = daysBetween(first, last)
        val more = moreSections(first, last, zone)
        val journal = async { journal(first, last) }
        val meals = async { meals(first, last, zone) }
        val reads = historySource.loadRings(first, last)
        val figures = historySource.loadFigures(reads)
        val history = withContext(Dispatchers.Default) { buildDailyHistory(reads.toInputs(dates, figures)) }
        HealthExport(
            title = text(R.string.data_export_file_title),
            notes = listOf(
                text(R.string.data_export_file_period, longDate(first), longDate(last), dates.size),
                text(R.string.data_export_file_created, DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.now().atZone(zone))),
                text(R.string.data_export_file_note),
            ),
            days = dates,
            runningDay = currentDay().takeIf { it == last },
            sections = DailyMetricGroup.entries.map { ringSection(it, history) } + more.map { it.await() },
            logs = listOf(
                HealthExportLog(text(R.string.data_export_nights), history.mapNotNull { day -> night(day, zone)?.let { day.date to listOf(it) } }.toMap()),
                HealthExportLog(
                    text(R.string.data_export_workouts),
                    activityRepository.loadWorkoutsWithMetrics(first, last)
                        .sortedBy { it.startTime }
                        .groupBy({ it.startTime.personalDay(zone) }) { workout(it, zone) },
                ),
                HealthExportLog(text(R.string.data_export_meals), meals.await()),
                HealthExportLog(text(R.string.data_export_journal), journal.await()),
            ),
            words = HealthExportWords(
                summary = text(R.string.data_export_summary),
                metric = text(R.string.data_export_column_metric),
                average = text(R.string.data_export_column_average),
                lowest = text(R.string.data_export_column_lowest),
                highest = text(R.string.data_export_column_highest),
                days = text(R.string.data_export_column_days),
                noData = text(R.string.data_export_no_data),
                withoutData = text(R.string.data_export_without_data),
                dayTitle = { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(it) },
            ),
        )
    }

    private fun ringSection(group: DailyMetricGroup, history: List<HistoryDay>) = HealthExportSection(
        title = text(
            when (group) {
                DailyMetricGroup.SLEEP -> R.string.today_ring_sleep
                DailyMetricGroup.RECOVERY -> R.string.today_ring_recovery
                DailyMetricGroup.STRAIN -> R.string.today_ring_strain
            },
        ),
        metrics = DailyMetric.entries.filter { it.group == group }.map { metric ->
            HealthExportMetric(
                label = text(metric.labelRes),
                values = history.mapNotNull { day -> day.metrics[metric]?.let { day.date to it } }.toMap(),
                addsUp = group == DailyMetricGroup.STRAIN,
                format = { metric.format(it, unitFormatter, context.resources) },
            )
        },
    )

    /** What the rings do not hold, each group read beside the others. */
    private fun CoroutineScope.moreSections(first: LocalDate, last: LocalDate, zone: ZoneId) = listOf(
        async { heartAndActivity(first, last) },
        async { vitals(first, last) },
        async { body(first, last, zone) },
        async { food(first, last, zone) },
    )

    private suspend fun heartAndActivity(first: LocalDate, last: LocalDate): HealthExportSection {
        val heart = heartRepository.loadDailyHeartRateSummaries(first, last).filter { it.avgBpm > 0 }
        val activity = activityRepository.loadDailySteps(first, last)
        val bpm = { value: Double -> text(R.string.today_bpm_value, value.roundToInt()) }
        return HealthExportSection(
            text(R.string.data_export_section_activity),
            listOf(
                metric(R.string.metric_avg_heart_rate, heart.associate { it.date to it.avgBpm.toDouble() }, format = bpm),
                metric(R.string.data_export_lowest_heart_rate, heart.associate { it.date to it.minBpm.toDouble() }, format = bpm),
                metric(R.string.data_export_highest_heart_rate, heart.associate { it.date to it.maxBpm.toDouble() }, format = bpm),
                metric(R.string.metric_distance, activity.recorded { it.distanceMeters }, addsUp = true) { unitFormatter.distance(it).text },
                metric(R.string.metric_active_calories, activity.recorded { it.activeCaloriesKcal }, addsUp = true) { unitFormatter.energy(it).text },
                metric(R.string.metric_floors_climbed, activity.recorded { it.floorsClimbed?.toDouble() }, addsUp = true) { unitFormatter.count(it.roundToInt()) },
                metric(R.string.metric_elevation_gained, activity.recorded { it.elevationGainedMeters }, addsUp = true) { unitFormatter.elevation(it).text },
            ),
        )
    }

    private suspend fun vitals(first: LocalDate, last: LocalDate): HealthExportSection {
        suspend fun daily(metric: VitalsPeriodMetric) = vitalsRepository.loadDailyVitals(metric, first, last).associate { it.date to it.value }
        val pressure = vitalsRepository.loadDailyBloodPressure(first, last)
        return HealthExportSection(
            text(R.string.data_export_section_vitals),
            listOf(
                metric(R.string.data_export_systolic, pressure.associate { it.date to it.systolic }) { "${it.roundToInt()} mmHg" },
                metric(R.string.data_export_diastolic, pressure.associate { it.date to it.diastolic }) { "${it.roundToInt()} mmHg" },
                metric(R.string.metric_vo2_max, daily(VitalsPeriodMetric.VO2_MAX)) { unitFormatter.vo2Max(it).text },
                metric(R.string.settings_csv_import_metric_body_temperature, daily(VitalsPeriodMetric.BODY_TEMPERATURE)) { unitFormatter.temperature(it).text },
                metric(R.string.metric_blood_glucose, daily(VitalsPeriodMetric.BLOOD_GLUCOSE)) { unitFormatter.bloodGlucose(it).text },
            ),
        )
    }

    private suspend fun body(first: LocalDate, last: LocalDate, zone: ZoneId): HealthExportSection {
        // The day's last measurement, as the body screens show it.
        fun <T> List<T>.lastOfDay(time: (T) -> Instant, value: (T) -> Double) =
            sortedBy(time).associate { time(it).atZone(zone).toLocalDate() to value(it) }
        val mass = { value: Double -> unitFormatter.bodyMass(value).text }
        return HealthExportSection(
            text(R.string.data_export_section_body),
            listOf(
                metric(R.string.metric_weight, bodyRepository.loadWeightEntries(first, last).lastOfDay({ it.time }, { it.weightKg }), format = mass),
                metric(R.string.metric_body_fat, bodyRepository.loadBodyFatEntries(first, last).lastOfDay({ it.time }, { it.percent })) { unitFormatter.percent(it).text },
                metric(R.string.metric_lean_mass, bodyRepository.loadLeanBodyMassEntries(first, last).lastOfDay({ it.time }, { it.massKg }), format = mass),
                metric(R.string.metric_bone_mass, bodyRepository.loadBoneMassEntries(first, last).lastOfDay({ it.time }, { it.massKg }), format = mass),
                metric(R.string.metric_body_water_mass, bodyRepository.loadBodyWaterMassEntries(first, last).lastOfDay({ it.time }, { it.massKg }), format = mass),
                metric(R.string.metric_bmr, bodyRepository.loadBmrEntries(first, last).lastOfDay({ it.time }, { it.kcalPerDay })) { unitFormatter.energy(it).text },
            ),
        )
    }

    private suspend fun food(first: LocalDate, last: LocalDate, zone: ZoneId): HealthExportSection {
        val macros = nutritionRepository.loadDailyMacros(first, last)
        val grams = { value: Double -> text(R.string.food_day_grams, value.roundToInt()) }
        return HealthExportSection(
            text(R.string.data_export_section_food),
            listOf(
                metric(R.string.metric_calories_in, macros.recordedBy({ it.date }) { it.energyKcal }, addsUp = true) { unitFormatter.energy(it).text },
                metric(R.string.food_day_carbs, macros.recordedBy({ it.date }) { it.carbsGrams }, addsUp = true, format = grams),
                metric(R.string.food_day_protein, macros.recordedBy({ it.date }) { it.proteinGrams }, addsUp = true, format = grams),
                metric(R.string.food_day_fat, macros.recordedBy({ it.date }) { it.fatGrams }, addsUp = true, format = grams),
                metric(
                    R.string.data_export_water,
                    hydrationRepository.loadDailyHydration(first, last).recordedBy({ it.date }) { it.liters },
                    addsUp = true,
                ) { unitFormatter.hydration(it).text },
                metric(
                    R.string.metric_mindfulness,
                    mindfulnessRepository.loadMindfulnessSessions(first, last).minutesByStartDate(zone).filterValues { it > 0.0 },
                    addsUp = true,
                ) { unitFormatter.duration((it * MillisPerMinute).toLong()) },
            ),
        )
    }

    private fun night(day: HistoryDay, zone: ZoneId): String? {
        val sleep = day.rings.sleep ?: return null
        val times = text(R.string.data_export_night_times, clock(sleep.bedtime, zone), clock(sleep.wakeTime, zone))
        val stages = sleep.stages ?: return times
        fun minutes(value: Int) = unitFormatter.duration((value * MillisPerMinute).toLong())
        return times + "; " + text(
            R.string.data_export_night_stages,
            minutes(stages.deepMinutes),
            minutes(stages.remMinutes),
            minutes(stages.lightMinutes),
            minutes(stages.awakeMinutes),
        )
    }

    private fun workout(workout: ExerciseData, zone: ZoneId): String = listOfNotNull(
        clock(workout.startTime, zone) + " " + (workout.title?.takeIf { it.isNotBlank() } ?: exerciseTypeLabel(context, workout.exerciseType)),
        unitFormatter.duration(workout.durationMs),
        workout.totalDistanceMeters?.takeIf { it > 0.0 }?.let { unitFormatter.distance(it).text },
        (workout.activeCaloriesKcal ?: workout.totalCaloriesKcal)?.takeIf { it > 0.0 }?.let { unitFormatter.energy(it).text },
        workout.averageHeartRateBpm?.let { text(R.string.data_export_workout_heart_rate, it.toInt()) },
    ).joinToString(", ")

    private suspend fun meals(first: LocalDate, last: LocalDate, zone: ZoneId): Map<LocalDate, List<String>> =
        mealsByTime(nutritionRepository.loadNutritionEntries(first, last))
            .groupBy({ it.time.personalDay(zone) }) { meal(it, zone) }

    private fun meal(meal: TimedMeal, zone: ZoneId): String {
        val foods = meal.entries.mapNotNull { it.name?.takeIf(String::isNotBlank) }.ifEmpty { listOf(text(R.string.data_export_unnamed_food)) }
        return text(
            R.string.data_export_meal,
            clock(meal.time, zone) + " " + foods.joinToString(", "),
            unitFormatter.energy(meal.energyKcal).text,
            meal.entries.sumOf { it.carbsGrams ?: 0.0 }.roundToInt(),
            meal.entries.sumOf { it.proteinGrams ?: 0.0 }.roundToInt(),
            meal.entries.sumOf { it.fatGrams ?: 0.0 }.roundToInt(),
        )
    }

    /** Only what the user answered; an answer taken back is none. */
    private suspend fun journal(first: LocalDate, last: LocalDate): Map<LocalDate, List<String>> =
        journalRepository.answersBetween(first, last)
            .filter { it.value != null }
            .sortedBy { it.factor }
            .groupBy({ it.date }) {
                text(it.factor.labelRes()) + ": " + text(if (it.value == true) R.string.data_export_yes else R.string.data_export_no)
            }

    private fun metric(
        labelRes: Int,
        values: Map<LocalDate, Double>,
        addsUp: Boolean = false,
        format: (Double) -> String,
    ) = HealthExportMetric(text(labelRes), values, addsUp, format)

    private fun text(res: Int, vararg args: Any): String = context.getString(res, *args)

    private fun longDate(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(date)

    private fun clock(time: Instant, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()).format(time.atZone(zone))

    companion object {
        /** Under the cache; `file_paths.xml` lets the share sheet read it. */
        const val CacheDirectory = "data_exports"
        private const val MillisPerMinute = 60_000.0
    }
}

/** A zero in these is a day nothing was recorded on. */
private fun <T> List<T>.recordedBy(date: (T) -> LocalDate, value: (T) -> Double?): Map<LocalDate, Double> =
    mapNotNull { item -> value(item)?.takeIf { it > 0.0 }?.let { date(item) to it } }.toMap()

private fun List<DailySteps>.recorded(
    value: (DailySteps) -> Double?,
): Map<LocalDate, Double> = recordedBy({ it.date }, value)
