package tech.mmarca.openvitals.data.local.strap

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** One minute's stress as the band measured it, 1 to 100. Health Connect has no such record, so it is kept here. */
@Entity(tableName = "strap_stress")
data class StrapStressEntity(
    @PrimaryKey @ColumnInfo(name = "epoch_second") val epochSecond: Long,
    val stress: Int,
)

@Dao
interface StrapStressDao {
    /** From [start] up to [end], in epoch seconds, [end] not included. */
    @Query("SELECT * FROM strap_stress WHERE epoch_second >= :start AND epoch_second < :end ORDER BY epoch_second")
    suspend fun between(start: Long, end: Long): List<StrapStressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(readings: List<StrapStressEntity>)
}
