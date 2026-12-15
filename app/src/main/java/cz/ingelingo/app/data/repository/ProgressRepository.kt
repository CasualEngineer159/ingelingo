package cz.ingelingo.app.data.repository

import cz.ingelingo.app.data.local.BivakDao
import cz.ingelingo.app.data.local.BivakEntity
import cz.ingelingo.app.data.local.DailyActivityEntity
import cz.ingelingo.app.data.local.ExerciseHistoryDao
import cz.ingelingo.app.data.local.ExerciseHistoryEntity
import cz.ingelingo.app.data.local.FeedbackDao
import cz.ingelingo.app.data.local.MistakeDao
import cz.ingelingo.app.data.local.MistakeEntity
import cz.ingelingo.app.data.local.PendingFeedbackEntity
import cz.ingelingo.app.data.local.ProgressDao
import cz.ingelingo.app.data.local.SubchapterProgressEntity
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.domain.ClimberRank
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.domain.TentDecayInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

const val SUMMIT_ALTITUDE_METERS = 2962
const val DEFAULT_PASSES_PER_SUBCHAPTER = 3

data class DashboardProgress(
    val totalXp: Int,
    val todayXp: Int,
    val currentStreak: Int,
    val subchapterProgress: Map<String, SubchapterProgressEntity>,
    val subchapterTiers: Map<String, Int> = emptyMap(),
    val unlockedLessonIds: Set<String>,
    val unlockedSubchapterIds: Set<String>,
    val completedSubchapterIds: Set<String>,
    val decayedTents: List<TentDecayInfo> = emptyList(),
    val bivakDates: Set<String> = emptySet(),
    val activeGoalDates: Set<String> = emptySet(),
    val highestReachedLesson: Int = 1,
    val climberRank: ClimberRank = ProgressionRules.rankForStreak(0),
    val pendingFeedbackCount: Int = 0,
    val dueMistakesCount: Int,
    val totalMistakesCount: Int,
    val currentAltitudeMeters: Int,
    val summitAltitudeMeters: Int = SUMMIT_ALTITUDE_METERS,
    val completedPassesTotal: Int,
    val totalCoursePasses: Int,
    val todayIso: String = DateHelper.todayIso(),
    val effectiveNowMillis: Long = System.currentTimeMillis()
)

object DateHelper {
    private val lock = Any()
    private val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
    }

    fun todayIso(): String = synchronized(lock) {
        formatter.format(Calendar.getInstance().time)
    }

    fun addDaysIso(baseIso: String, days: Int): String = synchronized(lock) {
        val parsed = formatter.parse(baseIso) ?: Calendar.getInstance().time
        val cal = Calendar.getInstance().apply {
            time = parsed
            add(Calendar.DAY_OF_YEAR, days)
        }
        formatter.format(cal.time)
    }
}

object StreakCalculator {
    fun calculateStreak(activeDates: Set<String>, todayIso: String): Int =
        ProgressionRules.computeStreakWithBivaks(
            activeGoalDates = activeDates,
            bivakDates = emptySet(),
            todayIso = todayIso
        )
}

/** Coordinates Room persistence for Bronze/Silver/Gold progression, cooldowns, decay, Bivaks, and SRS mistakes. */
class ProgressRepository(
    private val progressDao: ProgressDao,
    private val mistakeDao: MistakeDao,
    private val bivakDao: BivakDao,
    private val feedbackDao: FeedbackDao,
    private val exerciseHistoryDao: ExerciseHistoryDao
) {

    fun observeDashboardProgress(
        catalog: CourseCatalog,
        loadedLessons: Map<String, LessonContent>,
        dailyXpGoal: Int = 50,
        debugDayOffset: Int = 0
    ): Flow<DashboardProgress> {
        val today = DateHelper.addDaysIso(DateHelper.todayIso(), debugDayOffset)
        val effectiveNowMillis = System.currentTimeMillis() + debugDayOffset * ProgressionRules.DAY_MILLIS
        val availableLessons = catalog.lessons.mapNotNull { loadedLessons[it.id] }
        val lessonNumberById = catalog.lessons.associate { it.id to it.number }

        return combine(
            progressDao.observeSubchapterProgress(),
            progressDao.observeDailyActivity(),
            mistakeDao.observeDueMistakes(today),
            mistakeDao.observeAllMistakes(),
            combine(bivakDao.observeBivaks(), feedbackDao.observeUnsyncedFeedback()) { bivaks, pending ->
                bivaks to pending
            }
        ) { progressList, activityList, dueMistakes, allMistakes, (bivakList, pendingFeedback) ->
            val progressMap = progressList.associateBy { it.subchapterId }
            val subchapterTiers = progressList.associate { it.subchapterId to it.highestPassCompleted.coerceIn(0, 3) }
            val totalXp = activityList.sumOf { it.xpEarned }
            val todayXp = activityList.firstOrNull { it.dateIso == today }?.xpEarned ?: 0

            val activeGoalDates = activityList
                .filter { it.xpEarned >= dailyXpGoal || it.dateIso != today && it.xpEarned >= dailyXpGoal }
                .map { it.dateIso }
                .toSet()
            val bivakDates = bivakList.map { it.dateIso }.toSet()
            val streak = ProgressionRules.computeStreakWithBivaks(
                activeGoalDates = activeGoalDates,
                bivakDates = bivakDates,
                todayIso = today
            )
            val climberRank = ProgressionRules.rankForStreak(streak)

            val unlockedLessons = LinkedHashSet<String>()
            val unlockedSubchapters = LinkedHashSet<String>()
            val completedSubchapters = LinkedHashSet<String>()
            var highestReachedLesson = 1

            availableLessons.forEachIndexed { lessonIdx, lesson ->
                val prevLessonUnlockedByBronzeTent = if (lessonIdx == 0) {
                    true
                } else {
                    val prev = availableLessons[lessonIdx - 1]
                    val prevTent = prev.subchapters.lastOrNull()
                    if (prevTent != null) {
                        (progressMap[prevTent.id]?.highestPassCompleted ?: 0) >= 1
                    } else {
                        false
                    }
                }
                if (prevLessonUnlockedByBronzeTent) {
                    unlockedLessons.add(lesson.id)
                    highestReachedLesson = maxOf(highestReachedLesson, lesson.number)

                    val flags = lesson.subchapters.dropLast(1)
                    val tent = lesson.subchapters.lastOrNull()

                    flags.forEachIndexed { subIdx, sub ->
                        val tierDone = progressMap[sub.id]?.highestPassCompleted ?: 0
                        if (tierDone >= 1) {
                            completedSubchapters.add(sub.id)
                        }
                        val prevFlagBronze = if (subIdx == 0) {
                            true
                        } else {
                            val prevFlag = flags[subIdx - 1]
                            (progressMap[prevFlag.id]?.highestPassCompleted ?: 0) >= 1
                        }
                        if (prevFlagBronze) {
                            unlockedSubchapters.add(sub.id)
                        }
                    }

                    if (tent != null) {
                        val tentTierDone = progressMap[tent.id]?.highestPassCompleted ?: 0
                        if (tentTierDone >= 1) {
                            completedSubchapters.add(tent.id)
                        }
                        val allFlagsBronze = flags.all { (progressMap[it.id]?.highestPassCompleted ?: 0) >= 1 }
                        if (allFlagsBronze) {
                            unlockedSubchapters.add(tent.id)
                        }
                    }
                }
            }

            val decayedTents = ProgressionRules.computeDecayedTents(
                progressBySubchapterId = progressMap,
                lessonNumberByLessonId = lessonNumberById,
                currentStreak = streak,
                nowMillis = effectiveNowMillis
            )

            var completedPassesTotal = 0
            var totalCoursePasses = 0
            for (meta in catalog.lessons) {
                val content = loadedLessons[meta.id]
                if (content != null) {
                    for (sub in content.subchapters) {
                        val subTotal = sub.passes.size.coerceAtLeast(1)
                        totalCoursePasses += subTotal
                        completedPassesTotal += (progressMap[sub.id]?.highestPassCompleted ?: 0)
                            .coerceIn(0, subTotal)
                    }
                } else {
                    val subCount = meta.subchapterTitlesDe.size.coerceAtLeast(5)
                    totalCoursePasses += subCount * DEFAULT_PASSES_PER_SUBCHAPTER
                }
            }

            val altitude = if (totalCoursePasses > 0) {
                ((completedPassesTotal.toFloat() / totalCoursePasses.toFloat()) * SUMMIT_ALTITUDE_METERS)
                    .toInt()
                    .coerceIn(0, SUMMIT_ALTITUDE_METERS)
            } else {
                0
            }

            DashboardProgress(
                totalXp = totalXp,
                todayXp = todayXp,
                currentStreak = streak,
                subchapterProgress = progressMap,
                subchapterTiers = subchapterTiers,
                unlockedLessonIds = unlockedLessons,
                unlockedSubchapterIds = unlockedSubchapters,
                completedSubchapterIds = completedSubchapters,
                decayedTents = decayedTents,
                bivakDates = bivakDates,
                activeGoalDates = activeGoalDates,
                highestReachedLesson = highestReachedLesson,
                climberRank = climberRank,
                pendingFeedbackCount = pendingFeedback.size,
                dueMistakesCount = dueMistakes.size,
                totalMistakesCount = allMistakes.size,
                currentAltitudeMeters = altitude,
                summitAltitudeMeters = SUMMIT_ALTITUDE_METERS,
                completedPassesTotal = completedPassesTotal,
                totalCoursePasses = totalCoursePasses,
                todayIso = today,
                effectiveNowMillis = effectiveNowMillis
            )
        }
    }

    suspend fun recordPassCompletion(
        lessonId: String,
        subchapterId: String,
        passNumber: Int,
        xpEarned: Int,
        accuracyPercent: Int,
        effectiveNowMillis: Long = System.currentTimeMillis(),
        todayIso: String = DateHelper.todayIso()
    ) {
        val existing = progressDao.getSubchapterProgress(subchapterId)
        val newHighest = maxOf(existing?.highestPassCompleted ?: 0, passNumber)
        val bronzeTs = when {
            (existing?.bronzeCompletedAtMillis ?: 0L) > 0L -> existing!!.bronzeCompletedAtMillis
            passNumber >= 1 -> effectiveNowMillis
            else -> 0L
        }
        val silverTs = when {
            (existing?.silverCompletedAtMillis ?: 0L) > 0L -> existing!!.silverCompletedAtMillis
            passNumber >= 2 -> effectiveNowMillis
            else -> 0L
        }
        val goldTs = when {
            (existing?.goldCompletedAtMillis ?: 0L) > 0L -> existing!!.goldCompletedAtMillis
            passNumber >= 3 -> effectiveNowMillis
            else -> 0L
        }
        val maintainedTs = when {
            (existing?.lastGoldMaintainedAtMillis ?: 0L) > 0L -> existing!!.lastGoldMaintainedAtMillis
            passNumber >= 3 -> effectiveNowMillis
            else -> 0L
        }
        progressDao.upsertSubchapterProgress(
            SubchapterProgressEntity(
                subchapterId = subchapterId,
                lessonId = lessonId,
                completedCount = (existing?.completedCount ?: 0) + 1,
                bestAccuracyPercent = maxOf(existing?.bestAccuracyPercent ?: 0, accuracyPercent),
                totalXpEarned = (existing?.totalXpEarned ?: 0) + xpEarned,
                lastCompletedAtMillis = effectiveNowMillis,
                highestPassCompleted = newHighest,
                bronzeCompletedAtMillis = bronzeTs,
                silverCompletedAtMillis = silverTs,
                goldCompletedAtMillis = goldTs,
                decayStage = existing?.decayStage ?: 0,
                lastGoldMaintainedAtMillis = maintainedTs
            )
        )
        addDailyXp(xpEarned, todayIso)
    }

    suspend fun recordMaintenanceCompleted(
        lessonId: String,
        subchapterId: String,
        xpEarned: Int,
        accuracyPercent: Int,
        effectiveNowMillis: Long = System.currentTimeMillis(),
        todayIso: String = DateHelper.todayIso()
    ) {
        val existing = progressDao.getSubchapterProgress(subchapterId) ?: return
        progressDao.upsertSubchapterProgress(
            existing.copy(
                completedCount = existing.completedCount + 1,
                bestAccuracyPercent = maxOf(existing.bestAccuracyPercent, accuracyPercent),
                totalXpEarned = existing.totalXpEarned + xpEarned,
                lastCompletedAtMillis = effectiveNowMillis,
                decayStage = (existing.decayStage + 1).coerceAtMost(2),
                lastGoldMaintainedAtMillis = effectiveNowMillis
            )
        )
        addDailyXp(xpEarned, todayIso)
    }

    /** Test-out unlocks Bronze (tier 1) across all subchapters of [lesson], unlocking the next lesson. */
    suspend fun recordTestOutPassed(
        lesson: LessonContent,
        xpEarned: Int,
        accuracyPercent: Int,
        effectiveNowMillis: Long = System.currentTimeMillis(),
        todayIso: String = DateHelper.todayIso()
    ) {
        for (sub in lesson.subchapters) {
            val existing = progressDao.getSubchapterProgress(sub.id)
            progressDao.upsertSubchapterProgress(
                SubchapterProgressEntity(
                    subchapterId = sub.id,
                    lessonId = lesson.id,
                    completedCount = maxOf(existing?.completedCount ?: 0, 1),
                    bestAccuracyPercent = maxOf(existing?.bestAccuracyPercent ?: 0, accuracyPercent),
                    totalXpEarned = existing?.totalXpEarned ?: 0,
                    lastCompletedAtMillis = effectiveNowMillis,
                    highestPassCompleted = maxOf(existing?.highestPassCompleted ?: 0, 1),
                    bronzeCompletedAtMillis = existing?.bronzeCompletedAtMillis?.takeIf { it > 0L }
                        ?: effectiveNowMillis,
                    silverCompletedAtMillis = existing?.silverCompletedAtMillis ?: 0L,
                    goldCompletedAtMillis = existing?.goldCompletedAtMillis ?: 0L,
                    decayStage = existing?.decayStage ?: 0,
                    lastGoldMaintainedAtMillis = existing?.lastGoldMaintainedAtMillis ?: 0L
                )
            )
        }
        addDailyXp(xpEarned, todayIso)
    }

    suspend fun addDailyXp(xpEarned: Int, todayIso: String = DateHelper.todayIso()) {
        val existing = progressDao.getDailyActivity(todayIso)
        progressDao.upsertDailyActivity(
            DailyActivityEntity(
                dateIso = todayIso,
                xpEarned = (existing?.xpEarned ?: 0) + xpEarned,
                sessionsCompleted = (existing?.sessionsCompleted ?: 0) + 1
            )
        )
    }

    /**
     * Toggles a planned future Bivak date. Returns token delta (-1 used, +1 refunded, 0 no change).
     */
    suspend fun togglePlannedBivak(dateIso: String, availableTokens: Int): Int {
        val existing = bivakDao.getBivak(dateIso)
        return if (existing != null) {
            if (existing.planned) {
                bivakDao.deleteBivak(dateIso)
                1
            } else {
                0
            }
        } else {
            if (availableTokens <= 0) return 0
            bivakDao.upsertBivak(
                BivakEntity(
                    dateIso = dateIso,
                    planned = true,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            -1
        }
    }

    /**
     * Automatically spends 1 Bivak token if yesterday was missed (neither goal met nor planned Bivak)
     * while the day before yesterday kept a streak alive. Returns true if a Bivak token was consumed.
     */
    suspend fun tryAutoEmergencyBivak(
        todayIso: String,
        activeGoalDates: Set<String>,
        bivakDates: Set<String>,
        availableTokens: Int
    ): Boolean {
        if (availableTokens <= 0) return false
        val yesterdayIso = DateHelper.addDaysIso(todayIso, -1)
        if (activeGoalDates.contains(yesterdayIso) || bivakDates.contains(yesterdayIso)) return false
        val streakBeforeYesterday = ProgressionRules.computeStreakWithBivaks(
            activeGoalDates = activeGoalDates,
            bivakDates = bivakDates,
            todayIso = DateHelper.addDaysIso(todayIso, -2)
        )
        if (streakBeforeYesterday <= 0) return false
        bivakDao.upsertBivak(
            BivakEntity(
                dateIso = yesterdayIso,
                planned = false,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun enqueueFeedback(reportType: String, payloadJson: String): Long =
        feedbackDao.insertFeedback(
            PendingFeedbackEntity(
                reportType = reportType,
                payloadJson = payloadJson,
                createdAtMillis = System.currentTimeMillis(),
                synced = false
            )
        )

    suspend fun getUnsyncedFeedback(): List<PendingFeedbackEntity> =
        feedbackDao.getUnsyncedFeedback()

    suspend fun markFeedbackSynced(id: Long) =
        feedbackDao.markSynced(id)

    suspend fun clearAllPendingFeedback() =
        feedbackDao.clearAllFeedback()

    suspend fun recordMistake(
        exerciseId: String,
        lessonId: String,
        subchapterId: String,
        todayIso: String = DateHelper.todayIso()
    ) {
        val existing = mistakeDao.getMistake(exerciseId)
        mistakeDao.upsertMistake(
            MistakeEntity(
                exerciseId = exerciseId,
                lessonId = lessonId,
                subchapterId = subchapterId,
                wrongCount = (existing?.wrongCount ?: 0) + 1,
                consecutiveCorrect = 0,
                nextReviewDateIso = todayIso,
                lastWrongAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun getDueMistakes(limit: Int = 10, todayIso: String = DateHelper.todayIso()): List<MistakeEntity> =
        mistakeDao.getDueMistakes(todayIso, limit)

    suspend fun recordMistakeReviewed(
        exerciseId: String,
        wasCorrect: Boolean,
        todayIso: String = DateHelper.todayIso()
    ) {
        val existing = mistakeDao.getMistake(exerciseId) ?: return
        if (wasCorrect) {
            val nextConsecutive = existing.consecutiveCorrect + 1
            if (nextConsecutive >= 2) {
                mistakeDao.deleteMistake(exerciseId)
            } else {
                mistakeDao.upsertMistake(
                    existing.copy(
                        consecutiveCorrect = nextConsecutive,
                        nextReviewDateIso = DateHelper.addDaysIso(todayIso, 1)
                    )
                )
            }
        } else {
            mistakeDao.upsertMistake(
                existing.copy(
                    wrongCount = existing.wrongCount + 1,
                    consecutiveCorrect = 0,
                    nextReviewDateIso = todayIso,
                    lastWrongAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    // --- Debug Simulator helpers (invoked only from BuildConfig.DEBUG UI) ---

    suspend fun debugSeedStreakDays(days: Int, dailyXpGoal: Int, todayIso: String) {
        for (i in 0 until days) {
            val dateIso = DateHelper.addDaysIso(todayIso, -i)
            val existing = progressDao.getDailyActivity(dateIso)
            progressDao.upsertDailyActivity(
                DailyActivityEntity(
                    dateIso = dateIso,
                    xpEarned = maxOf(existing?.xpEarned ?: 0, dailyXpGoal),
                    sessionsCompleted = maxOf(existing?.sessionsCompleted ?: 0, 1)
                )
            )
        }
    }

    suspend fun debugForceLessonGoldDecayed(lesson: LessonContent, effectiveNowMillis: Long) {
        val staleGoldMillis = effectiveNowMillis - 20L * ProgressionRules.DAY_MILLIS
        val olderSilverMillis = staleGoldMillis - 4L * ProgressionRules.DAY_MILLIS
        val olderBronzeMillis = olderSilverMillis - 2L * ProgressionRules.DAY_MILLIS
        for (sub in lesson.subchapters) {
            progressDao.upsertSubchapterProgress(
                SubchapterProgressEntity(
                    subchapterId = sub.id,
                    lessonId = lesson.id,
                    completedCount = 3,
                    bestAccuracyPercent = 100,
                    totalXpEarned = 150,
                    lastCompletedAtMillis = staleGoldMillis,
                    highestPassCompleted = 3,
                    bronzeCompletedAtMillis = olderBronzeMillis,
                    silverCompletedAtMillis = olderSilverMillis,
                    goldCompletedAtMillis = staleGoldMillis,
                    decayStage = 0,
                    lastGoldMaintainedAtMillis = staleGoldMillis
                )
            )
        }
    }

    suspend fun getHistoryForPool(poolKey: String): List<ExerciseHistoryEntity> =
        exerciseHistoryDao.getHistoryForPool(poolKey)

    suspend fun recordPoolExposure(
        poolKey: String,
        exerciseIds: List<String>,
        seenAtMillis: Long = System.currentTimeMillis()
    ) {
        val uniqueIds = exerciseIds.distinct()
        if (uniqueIds.isEmpty()) return
        val existing = exerciseHistoryDao.getHistoryForPool(poolKey).associateBy { it.exerciseId }
        val nextAttemptId = exerciseHistoryDao.getMaxAttemptIdForPool(poolKey) + 1L
        val updates = uniqueIds.map { exId ->
            val prev = existing[exId]
            ExerciseHistoryEntity(
                poolKey = poolKey,
                exerciseId = exId,
                seenCount = (prev?.seenCount ?: 0) + 1,
                lastAttemptId = nextAttemptId,
                lastSeenAtMillis = seenAtMillis
            )
        }
        exerciseHistoryDao.upsertHistory(updates)
    }

    suspend fun clearAllHistory() = exerciseHistoryDao.clearAllHistory()

    suspend fun debugResetAllProgress() {
        progressDao.clearAllSubchapterProgress()
        progressDao.clearAllDailyActivity()
        mistakeDao.clearAllMistakes()
        bivakDao.clearAllBivaks()
        feedbackDao.clearAllFeedback()
        exerciseHistoryDao.clearAllHistory()
    }
}
