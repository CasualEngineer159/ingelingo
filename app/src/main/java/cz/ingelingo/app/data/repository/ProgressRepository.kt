package cz.ingelingo.app.data.repository

import cz.ingelingo.app.data.local.DailyActivityEntity
import cz.ingelingo.app.data.local.MistakeDao
import cz.ingelingo.app.data.local.MistakeEntity
import cz.ingelingo.app.data.local.ProgressDao
import cz.ingelingo.app.data.local.SubchapterProgressEntity
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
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
    val unlockedLessonIds: Set<String>,
    val unlockedSubchapterIds: Set<String>,
    val completedSubchapterIds: Set<String>,
    val dueMistakesCount: Int,
    val totalMistakesCount: Int,
    val currentAltitudeMeters: Int,
    val summitAltitudeMeters: Int = SUMMIT_ALTITUDE_METERS,
    val completedPassesTotal: Int,
    val totalCoursePasses: Int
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

/** Coordinates Room persistence for multi-pass lessons, mountain altitude, streaks, and SRS mistakes. */
class ProgressRepository(
    private val progressDao: ProgressDao,
    private val mistakeDao: MistakeDao
) {

    fun observeDashboardProgress(
        catalog: CourseCatalog,
        loadedLessons: Map<String, LessonContent>
    ): Flow<DashboardProgress> {
        val today = DateHelper.todayIso()
        val availableLessons = catalog.lessons.mapNotNull { loadedLessons[it.id] }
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
            val completedSubchapters = LinkedHashSet<String>()

            availableLessons.forEachIndexed { lessonIdx, lesson ->
                val prevLessonCompleted = if (lessonIdx == 0) {
                    true
                } else {
                    val prev = availableLessons[lessonIdx - 1]
                    prev.subchapters.all { sub ->
                        val required = sub.passes.size.coerceAtLeast(1)
                        (progressMap[sub.id]?.highestPassCompleted ?: 0) >= required
                    }
                }
                if (prevLessonCompleted) {
                    unlockedLessons.add(lesson.id)
                    lesson.subchapters.forEachIndexed { subIdx, sub ->
                        val required = sub.passes.size.coerceAtLeast(1)
                        val done = (progressMap[sub.id]?.highestPassCompleted ?: 0) >= required
                        if (done) {
                            completedSubchapters.add(sub.id)
                        }
                        val prevSubDone = if (subIdx == 0) {
                            true
                        } else {
                            val prevSub = lesson.subchapters[subIdx - 1]
                            val prevReq = prevSub.passes.size.coerceAtLeast(1)
                            (progressMap[prevSub.id]?.highestPassCompleted ?: 0) >= prevReq
                        }
                        if (prevSubDone) {
                            unlockedSubchapters.add(sub.id)
                        }
                    }
                }
            }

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
                unlockedLessonIds = unlockedLessons,
                unlockedSubchapterIds = unlockedSubchapters,
                completedSubchapterIds = completedSubchapters,
                dueMistakesCount = dueMistakes.size,
                totalMistakesCount = allMistakes.size,
                currentAltitudeMeters = altitude,
                summitAltitudeMeters = SUMMIT_ALTITUDE_METERS,
                completedPassesTotal = completedPassesTotal,
                totalCoursePasses = totalCoursePasses
            )
        }
    }

    suspend fun recordPassCompletion(
        lessonId: String,
        subchapterId: String,
        passNumber: Int,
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
                lastCompletedAtMillis = now,
                highestPassCompleted = maxOf(existing?.highestPassCompleted ?: 0, passNumber)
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
            val maxPass = sub.passes.size.coerceAtLeast(1)
            progressDao.upsertSubchapterProgress(
                SubchapterProgressEntity(
                    subchapterId = sub.id,
                    lessonId = lesson.id,
                    completedCount = maxOf(existing?.completedCount ?: 0, 1),
                    bestAccuracyPercent = maxOf(existing?.bestAccuracyPercent ?: 0, accuracyPercent),
                    totalXpEarned = existing?.totalXpEarned ?: 0,
                    lastCompletedAtMillis = now,
                    highestPassCompleted = maxOf(existing?.highestPassCompleted ?: 0, maxPass)
                )
            )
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
