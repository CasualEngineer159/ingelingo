package cz.ingelingo.app.data.repository

import cz.ingelingo.app.data.local.DailyActivityEntity
import cz.ingelingo.app.data.local.MistakeDao
import cz.ingelingo.app.data.local.MistakeEntity
import cz.ingelingo.app.data.local.ProgressDao
import cz.ingelingo.app.data.local.SubchapterProgressEntity
import cz.ingelingo.app.data.model.LessonContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DashboardProgress(
    val totalXp: Int,
    val todayXp: Int,
    val currentStreak: Int,
    val subchapterProgress: Map<String, SubchapterProgressEntity>,
    val unlockedLessonIds: Set<String>,
    val unlockedSubchapterIds: Set<String>,
    val dueMistakesCount: Int,
    val totalMistakesCount: Int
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
    fun calculateStreak(activeDates: Set<String>, todayIso: String): Int {
        if (activeDates.isEmpty()) return 0
        val yesterdayIso = DateHelper.addDaysIso(todayIso, -1)
        var cursor = when {
            activeDates.contains(todayIso) -> todayIso
            activeDates.contains(yesterdayIso) -> yesterdayIso
            else -> return 0
        }
        var streak = 0
        while (activeDates.contains(cursor)) {
            streak++
            cursor = DateHelper.addDaysIso(cursor, -1)
        }
        return streak
    }
}

/** Coordinates Room persistence for lessons, daily XP, streaks, and SRS mistakes. */
class ProgressRepository(
    private val progressDao: ProgressDao,
    private val mistakeDao: MistakeDao
) {

    fun observeDashboardProgress(lessons: List<LessonContent>): Flow<DashboardProgress> {
        val today = DateHelper.todayIso()
        return combine(
            progressDao.observeSubchapterProgress(),
            progressDao.observeDailyActivity(),
            mistakeDao.observeDueMistakes(today),
            mistakeDao.observeAllMistakes()
        ) { progressList, activityList, dueMistakes, allMistakes ->
            val progressMap = progressList.associateBy { it.subchapterId }
            val totalXp = activityList.sumOf { it.xpEarned }
            val todayXp = activityList.firstOrNull { it.dateIso == today }?.xpEarned ?: 0
            val activeDates = activityList.filter { it.xpEarned > 0 }.map { it.dateIso }.toSet()
            val streak = StreakCalculator.calculateStreak(activeDates, today)

            val unlockedLessons = LinkedHashSet<String>()
            val unlockedSubchapters = LinkedHashSet<String>()
            lessons.forEachIndexed { lessonIdx, lesson ->
                val prevLessonCompleted = if (lessonIdx == 0) {
                    true
                } else {
                    val prev = lessons[lessonIdx - 1]
                    prev.subchapters.all { (progressMap[it.id]?.completedCount ?: 0) > 0 }
                }
                if (prevLessonCompleted) {
                    unlockedLessons.add(lesson.id)
                    lesson.subchapters.forEachIndexed { subIdx, sub ->
                        val prevSubCompleted = subIdx == 0 ||
                            (progressMap[lesson.subchapters[subIdx - 1].id]?.completedCount ?: 0) > 0
                        if (prevSubCompleted) {
                            unlockedSubchapters.add(sub.id)
                        }
                    }
                }
            }

            DashboardProgress(
                totalXp = totalXp,
                todayXp = todayXp,
                currentStreak = streak,
                subchapterProgress = progressMap,
                unlockedLessonIds = unlockedLessons,
                unlockedSubchapterIds = unlockedSubchapters,
                dueMistakesCount = dueMistakes.size,
                totalMistakesCount = allMistakes.size
            )
        }
    }

    suspend fun recordSubchapterCompletion(
        lessonId: String,
        subchapterId: String,
        xpEarned: Int,
        accuracyPercent: Int
    ) {
        val now = System.currentTimeMillis()
        val existing = progressDao.getSubchapterProgress(subchapterId)
        progressDao.upsertSubchapterProgress(
            SubchapterProgressEntity(
                subchapterId = subchapterId,
                lessonId = lessonId,
                completedCount = (existing?.completedCount ?: 0) + 1,
                bestAccuracyPercent = maxOf(existing?.bestAccuracyPercent ?: 0, accuracyPercent),
                totalXpEarned = (existing?.totalXpEarned ?: 0) + xpEarned,
                lastCompletedAtMillis = now
            )
        )
        addDailyXp(xpEarned)
    }

    suspend fun recordTestOutPassed(
        lesson: LessonContent,
        xpEarned: Int,
        accuracyPercent: Int
    ) {
        val now = System.currentTimeMillis()
        for (sub in lesson.subchapters) {
            val existing = progressDao.getSubchapterProgress(sub.id)
            if (existing == null || existing.completedCount == 0) {
                progressDao.upsertSubchapterProgress(
                    SubchapterProgressEntity(
                        subchapterId = sub.id,
                        lessonId = lesson.id,
                        completedCount = 1,
                        bestAccuracyPercent = maxOf(existing?.bestAccuracyPercent ?: 0, accuracyPercent),
                        totalXpEarned = existing?.totalXpEarned ?: 0,
                        lastCompletedAtMillis = now
                    )
                )
            }
        }
        addDailyXp(xpEarned)
    }

    suspend fun addDailyXp(xpEarned: Int) {
        val today = DateHelper.todayIso()
        val existing = progressDao.getDailyActivity(today)
        progressDao.upsertDailyActivity(
            DailyActivityEntity(
                dateIso = today,
                xpEarned = (existing?.xpEarned ?: 0) + xpEarned,
                sessionsCompleted = (existing?.sessionsCompleted ?: 0) + 1
            )
        )
    }

    suspend fun recordMistake(
        exerciseId: String,
        lessonId: String,
        subchapterId: String
    ) {
        val today = DateHelper.todayIso()
        val existing = mistakeDao.getMistake(exerciseId)
        mistakeDao.upsertMistake(
            MistakeEntity(
                exerciseId = exerciseId,
                lessonId = lessonId,
                subchapterId = subchapterId,
                wrongCount = (existing?.wrongCount ?: 0) + 1,
                consecutiveCorrect = 0,
                nextReviewDateIso = today,
                lastWrongAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun getDueMistakes(limit: Int = 10): List<MistakeEntity> =
        mistakeDao.getDueMistakes(DateHelper.todayIso(), limit)

    suspend fun recordMistakeReviewed(exerciseId: String, wasCorrect: Boolean) {
        val existing = mistakeDao.getMistake(exerciseId) ?: return
        val today = DateHelper.todayIso()
        if (wasCorrect) {
            val nextConsecutive = existing.consecutiveCorrect + 1
            if (nextConsecutive >= 2) {
                mistakeDao.deleteMistake(exerciseId)
            } else {
                mistakeDao.upsertMistake(
                    existing.copy(
                        consecutiveCorrect = nextConsecutive,
                        nextReviewDateIso = DateHelper.addDaysIso(today, 1)
                    )
                )
            }
        } else {
            mistakeDao.upsertMistake(
                existing.copy(
                    wrongCount = existing.wrongCount + 1,
                    consecutiveCorrect = 0,
                    nextReviewDateIso = today,
                    lastWrongAtMillis = System.currentTimeMillis()
                )
            )
        }
    }
}
