package cz.ingelingo.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "subchapter_progress")
data class SubchapterProgressEntity(
    @PrimaryKey val subchapterId: String,
    val lessonId: String,
    val completedCount: Int,
    val bestAccuracyPercent: Int,
    val totalXpEarned: Int,
    val lastCompletedAtMillis: Long
)

@Entity(tableName = "daily_activity")
data class DailyActivityEntity(
    @PrimaryKey val dateIso: String,
    val xpEarned: Int,
    val sessionsCompleted: Int
)

@Entity(tableName = "mistakes")
data class MistakeEntity(
    @PrimaryKey val exerciseId: String,
    val lessonId: String,
    val subchapterId: String,
    val wrongCount: Int,
    val consecutiveCorrect: Int,
    val nextReviewDateIso: String,
    val lastWrongAtMillis: Long
)

@Dao
interface ProgressDao {
    @Query("SELECT * FROM subchapter_progress")
    fun observeSubchapterProgress(): Flow<List<SubchapterProgressEntity>>

    @Query("SELECT * FROM subchapter_progress WHERE subchapterId = :subchapterId")
    suspend fun getSubchapterProgress(subchapterId: String): SubchapterProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubchapterProgress(entity: SubchapterProgressEntity)

    @Query("SELECT * FROM daily_activity ORDER BY dateIso DESC")
    fun observeDailyActivity(): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE dateIso = :dateIso")
    suspend fun getDailyActivity(dateIso: String): DailyActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyActivity(entity: DailyActivityEntity)
}

@Dao
interface MistakeDao {
    @Query("SELECT * FROM mistakes WHERE nextReviewDateIso <= :todayIso ORDER BY nextReviewDateIso ASC, lastWrongAtMillis DESC")
    fun observeDueMistakes(todayIso: String): Flow<List<MistakeEntity>>

    @Query("SELECT * FROM mistakes WHERE nextReviewDateIso <= :todayIso ORDER BY nextReviewDateIso ASC, lastWrongAtMillis DESC LIMIT :limit")
    suspend fun getDueMistakes(todayIso: String, limit: Int): List<MistakeEntity>

    @Query("SELECT * FROM mistakes ORDER BY lastWrongAtMillis DESC")
    fun observeAllMistakes(): Flow<List<MistakeEntity>>

    @Query("SELECT * FROM mistakes WHERE exerciseId = :exerciseId")
    suspend fun getMistake(exerciseId: String): MistakeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMistake(entity: MistakeEntity)

    @Query("DELETE FROM mistakes WHERE exerciseId = :exerciseId")
    suspend fun deleteMistake(exerciseId: String)
}

/**
 * Primary SQLite database for user learning progress and spaced-repetition mistakes.
 * Schema is exported on every version; explicit migrations are mandatory for upgrades.
 */
@Database(
    entities = [
        SubchapterProgressEntity::class,
        DailyActivityEntity::class,
        MistakeEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class IngeLingoDatabase : RoomDatabase() {
    abstract fun progressDao(): ProgressDao
    abstract fun mistakeDao(): MistakeDao

    companion object {
        fun create(context: Context): IngeLingoDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                IngeLingoDatabase::class.java,
                "ingelingo.db"
            ).build()
    }
}
