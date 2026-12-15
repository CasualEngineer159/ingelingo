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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "subchapter_progress")
data class SubchapterProgressEntity(
    @PrimaryKey val subchapterId: String,
    val lessonId: String,
    val completedCount: Int,
    val bestAccuracyPercent: Int,
    val totalXpEarned: Int,
    val lastCompletedAtMillis: Long,
    val highestPassCompleted: Int = 0,
    val bronzeCompletedAtMillis: Long = 0L,
    val silverCompletedAtMillis: Long = 0L,
    val goldCompletedAtMillis: Long = 0L,
    val decayStage: Int = 0,
    val lastGoldMaintainedAtMillis: Long = 0L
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

@Entity(tableName = "streak_bivaks")
data class BivakEntity(
    @PrimaryKey val dateIso: String,
    val planned: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "pending_feedback")
data class PendingFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reportType: String,
    val payloadJson: String,
    val createdAtMillis: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "exercise_history",
    primaryKeys = ["poolKey", "exerciseId"]
)
data class ExerciseHistoryEntity(
    val poolKey: String,
    val exerciseId: String,
    val seenCount: Int = 0,
    val lastAttemptId: Long = 0L,
    val lastSeenAtMillis: Long = 0L
)

@Dao
interface ProgressDao {
    @Query("SELECT * FROM subchapter_progress")
    fun observeSubchapterProgress(): Flow<List<SubchapterProgressEntity>>

    @Query("SELECT * FROM subchapter_progress WHERE subchapterId = :subchapterId")
    suspend fun getSubchapterProgress(subchapterId: String): SubchapterProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubchapterProgress(entity: SubchapterProgressEntity)

    @Query("DELETE FROM subchapter_progress")
    suspend fun clearAllSubchapterProgress()

    @Query("SELECT * FROM daily_activity ORDER BY dateIso DESC")
    fun observeDailyActivity(): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE dateIso = :dateIso")
    suspend fun getDailyActivity(dateIso: String): DailyActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyActivity(entity: DailyActivityEntity)

    @Query("DELETE FROM daily_activity")
    suspend fun clearAllDailyActivity()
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

    @Query("DELETE FROM mistakes")
    suspend fun clearAllMistakes()
}

@Dao
interface BivakDao {
    @Query("SELECT * FROM streak_bivaks ORDER BY dateIso ASC")
    fun observeBivaks(): Flow<List<BivakEntity>>

    @Query("SELECT * FROM streak_bivaks WHERE dateIso = :dateIso")
    suspend fun getBivak(dateIso: String): BivakEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBivak(entity: BivakEntity)

    @Query("DELETE FROM streak_bivaks WHERE dateIso = :dateIso")
    suspend fun deleteBivak(dateIso: String)

    @Query("DELETE FROM streak_bivaks")
    suspend fun clearAllBivaks()
}

@Dao
interface FeedbackDao {
    @Query("SELECT * FROM pending_feedback WHERE synced = 0 ORDER BY createdAtMillis DESC")
    fun observeUnsyncedFeedback(): Flow<List<PendingFeedbackEntity>>

    @Query("SELECT * FROM pending_feedback WHERE synced = 0 ORDER BY createdAtMillis ASC")
    suspend fun getUnsyncedFeedback(): List<PendingFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedback(entity: PendingFeedbackEntity): Long

    @Query("UPDATE pending_feedback SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM pending_feedback")
    suspend fun clearAllFeedback()
}

@Dao
interface ExerciseHistoryDao {
    @Query("SELECT * FROM exercise_history WHERE poolKey = :poolKey")
    suspend fun getHistoryForPool(poolKey: String): List<ExerciseHistoryEntity>

    @Query("SELECT COALESCE(MAX(lastAttemptId), 0) FROM exercise_history WHERE poolKey = :poolKey")
    suspend fun getMaxAttemptIdForPool(poolKey: String): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entries: List<ExerciseHistoryEntity>)

    @Query("DELETE FROM exercise_history")
    suspend fun clearAllHistory()
}

/**
 * Primary SQLite database for user learning progress, spaced-repetition mistakes,
 * streak Bivaks, and offline feedback queue.
 * Schema is exported on every version; explicit migrations are mandatory for upgrades.
 */
@Database(
    entities = [
        SubchapterProgressEntity::class,
        DailyActivityEntity::class,
        MistakeEntity::class,
        BivakEntity::class,
        PendingFeedbackEntity::class,
        ExerciseHistoryEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class IngeLingoDatabase : RoomDatabase() {
    abstract fun progressDao(): ProgressDao
    abstract fun mistakeDao(): MistakeDao
    abstract fun bivakDao(): BivakDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun exerciseHistoryDao(): ExerciseHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN highestPassCompleted INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE subchapter_progress SET highestPassCompleted = CASE WHEN completedCount > 0 THEN 1 ELSE 0 END"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN bronzeCompletedAtMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN silverCompletedAtMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN goldCompletedAtMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN decayStage INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE subchapter_progress ADD COLUMN lastGoldMaintainedAtMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    UPDATE subchapter_progress
                    SET bronzeCompletedAtMillis = CASE WHEN highestPassCompleted >= 1 THEN lastCompletedAtMillis ELSE 0 END,
                        silverCompletedAtMillis = CASE WHEN highestPassCompleted >= 2 THEN lastCompletedAtMillis ELSE 0 END,
                        goldCompletedAtMillis = CASE WHEN highestPassCompleted >= 3 THEN lastCompletedAtMillis ELSE 0 END,
                        lastGoldMaintainedAtMillis = CASE WHEN highestPassCompleted >= 3 THEN lastCompletedAtMillis ELSE 0 END
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS streak_bivaks (
                        dateIso TEXT NOT NULL PRIMARY KEY,
                        planned INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_feedback (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        reportType TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        synced INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS exercise_history (
                        poolKey TEXT NOT NULL,
                        exerciseId TEXT NOT NULL,
                        seenCount INTEGER NOT NULL DEFAULT 0,
                        lastAttemptId INTEGER NOT NULL DEFAULT 0,
                        lastSeenAtMillis INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(poolKey, exerciseId)
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): IngeLingoDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                IngeLingoDatabase::class.java,
                "ingelingo.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
