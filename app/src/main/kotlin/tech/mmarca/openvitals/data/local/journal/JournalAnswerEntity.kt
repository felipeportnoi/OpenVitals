package tech.mmarca.openvitals.data.local.journal

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * The user's answer to one journal question for one day: did they work out, have caffeine late,
 * use a screen at night, drink. The app's own data, not a Health Connect record. A null `answer`
 * is an answer taken back, and stays, so a sync does not bring the old one back.
 */
@Entity(tableName = "journal_answers", primaryKeys = ["epoch_day", "factor"])
data class JournalAnswerEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    val factor: String,
    val answer: Boolean?,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Dao
interface JournalAnswerDao {
    /** The answers from [startEpochDay] to [endEpochDay], both included, taken-back ones too. */
    @Query("SELECT * FROM journal_answers WHERE epoch_day >= :startEpochDay AND epoch_day <= :endEpochDay ORDER BY epoch_day")
    suspend fun between(startEpochDay: Long, endEpochDay: Long): List<JournalAnswerEntity>

    @Query("SELECT * FROM journal_answers WHERE epoch_day = :epochDay AND factor = :factor LIMIT 1")
    suspend fun byKey(epochDay: Long, factor: String): JournalAnswerEntity?

    /** The edit times alone: enough to see that something changed. */
    @Query("SELECT updated_at_millis FROM journal_answers")
    fun observeEdits(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(answers: List<JournalAnswerEntity>)
}
