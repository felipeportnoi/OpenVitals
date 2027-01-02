package tech.mmarca.openvitals.data.strap

import tech.mmarca.openvitals.data.local.strap.StrapDetailDao
import tech.mmarca.openvitals.data.local.strap.StrapOxygenDropEntity
import tech.mmarca.openvitals.data.local.strap.StrapPaiEntity
import tech.mmarca.openvitals.data.local.strap.StrapSleepOxygenEntity
import tech.mmarca.openvitals.data.local.strap.StrapWorkoutEntity

internal class FakeStrapDetailDao : StrapDetailDao {
    val oxygen = sortedMapOf<Long, StrapSleepOxygenEntity>()
    val drops = sortedMapOf<Long, StrapOxygenDropEntity>()
    val pai = sortedMapOf<Long, StrapPaiEntity>()
    val workouts = sortedMapOf<Long, StrapWorkoutEntity>()

    override suspend fun oxygenBetween(start: Long, end: Long) = oxygen.values.filter { it.epochSecond in start until end }
    override suspend fun dropsBetween(start: Long, end: Long) = drops.values.filter { it.epochSecond in start until end }
    override suspend fun paiOn(epochDay: Long) = pai[epochDay]
    override suspend fun workoutsBetween(start: Long, end: Long) = workouts.values.filter { it.startSecond in start until end }
    override suspend fun replaceOxygen(readings: List<StrapSleepOxygenEntity>) = readings.forEach { oxygen[it.epochSecond] = it }
    override suspend fun replaceDrops(drops: List<StrapOxygenDropEntity>) = drops.forEach { this.drops[it.epochSecond] = it }
    override suspend fun replacePai(days: List<StrapPaiEntity>) = days.forEach { pai[it.epochDay] = it }
    override suspend fun replaceWorkouts(workouts: List<StrapWorkoutEntity>) = workouts.forEach { this.workouts[it.startSecond] = it }
}
