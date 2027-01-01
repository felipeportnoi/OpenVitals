package tech.mmarca.openvitals.data.local.strap

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * The skin temperature of one night in degrees, as the band measured it: what the next nights are compared
 * with. It comes from the band alone, never from a Health Connect record, which holds only the difference.
 */
@Entity(tableName = "strap_night_temperature")
data class StrapNightTemperatureEntity(
    /** The day the night ends on. */
    @PrimaryKey @ColumnInfo(name = "epoch_day") val epochDay: Long,
    @ColumnInfo(name = "start_second") val startSecond: Long,
    @ColumnInfo(name = "end_second") val endSecond: Long,
    val celsius: Double,
    /** Whether Health Connect has this night as it stands here. */
    val recorded: Boolean,
)

@Dao
interface StrapNightTemperatureDao {
    @Query("SELECT * FROM strap_night_temperature WHERE epoch_day >= :startEpochDay ORDER BY epoch_day")
    suspend fun since(startEpochDay: Long): List<StrapNightTemperatureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(nights: List<StrapNightTemperatureEntity>)
}
