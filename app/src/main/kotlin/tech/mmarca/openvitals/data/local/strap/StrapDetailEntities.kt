package tech.mmarca.openvitals.data.local.strap

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** One reading of blood oxygen the band took in sleep, in percent. */
@Entity(tableName = "strap_sleep_oxygen")
data class StrapSleepOxygenEntity(
    @PrimaryKey @ColumnInfo(name = "epoch_second") val epochSecond: Long,
    val percent: Int,
)

/** A drop of oxygen in sleep the band marked, and by how many points. */
@Entity(tableName = "strap_oxygen_drop")
data class StrapOxygenDropEntity(
    @PrimaryKey @ColumnInfo(name = "epoch_second") val epochSecond: Long,
    val decrease: Int,
)

/** The band's PAI on one day: what the day added, and the total of its last seven days. */
@Entity(tableName = "strap_pai")
data class StrapPaiEntity(
    @PrimaryKey @ColumnInfo(name = "epoch_day") val epochDay: Long,
    val day: Double,
    val week: Double,
)

/** What the band worked out about a workout Health Connect holds without it. */
@Entity(tableName = "strap_workout")
data class StrapWorkoutEntity(
    @PrimaryKey @ColumnInfo(name = "start_second") val startSecond: Long,
    val aerobic: Double?,
    val anaerobic: Double?,
    val load: Int?,
    @ColumnInfo(name = "recovery_from") val recoveryFrom: Int?,
    @ColumnInfo(name = "recovery_to") val recoveryTo: Int?,
)

/** [end] is never in the stretch asked for. */
@Dao
interface StrapDetailDao {
    @Query("SELECT * FROM strap_sleep_oxygen WHERE epoch_second >= :start AND epoch_second < :end ORDER BY epoch_second")
    suspend fun oxygenBetween(start: Long, end: Long): List<StrapSleepOxygenEntity>

    @Query("SELECT * FROM strap_oxygen_drop WHERE epoch_second >= :start AND epoch_second < :end ORDER BY epoch_second")
    suspend fun dropsBetween(start: Long, end: Long): List<StrapOxygenDropEntity>

    @Query("SELECT * FROM strap_pai WHERE epoch_day = :epochDay")
    suspend fun paiOn(epochDay: Long): StrapPaiEntity?

    @Query("SELECT * FROM strap_workout WHERE start_second >= :start AND start_second < :end ORDER BY start_second")
    suspend fun workoutsBetween(start: Long, end: Long): List<StrapWorkoutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceOxygen(readings: List<StrapSleepOxygenEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceDrops(drops: List<StrapOxygenDropEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replacePai(days: List<StrapPaiEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceWorkouts(workouts: List<StrapWorkoutEntity>)
}
