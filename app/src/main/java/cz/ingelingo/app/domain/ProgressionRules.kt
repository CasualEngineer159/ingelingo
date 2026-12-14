package cz.ingelingo.app.domain

import cz.ingelingo.app.data.local.SubchapterProgressEntity
import cz.ingelingo.app.data.model.PassTier
import cz.ingelingo.app.data.repository.DateHelper
import kotlin.math.roundToLong

enum class SkyTheme(
    val labelCs: String,
    val requiredStreak: Int
) {
    ALPINE_BLUE("Alpská obloha (výchozí)", 0),
    MORNING_DAWN("Ranní svítání", 7),
    ALPINE_SUNSET("Alpský západ", 14)
}

data class ClimberRank(
    val titleCs: String,
    val minStreak: Int,
    val nextMilestoneDays: Int?
)

data class CooldownInfo(
    val isActive: Boolean,
    val fullXp: Int,
    val effectiveXp: Int,
    val remainingMillis: Long
)

data class TentDecayInfo(
    val lessonId: String,
    val subchapterId: String,
    val lessonNumber: Int,
    val decayProgress: Float,
    val overdueDays: Int
)

/**
 * Pure domain rules for XP pricing, soft cooldowns, exponential gold tent decay,
 * streak + Bivak freeze math, silent streak boosts, and climber ranks.
 */
object ProgressionRules {
    const val DAY_MILLIS = 86_400_000L
    const val HOUR_MILLIS = 3_600_000L

    const val FLAG_BRONZE_XP = 40
    const val FLAG_SILVER_XP = 50
    const val FLAG_GOLD_XP = 60
    const val TENT_BRONZE_XP = 80
    const val TENT_SILVER_XP = 100
    const val TENT_GOLD_XP = 120
    const val MAINTENANCE_XP = 50
    const val TEST_OUT_XP = 80
    const val SHORT_DRILL_XP = 25
    const val CLEAN_ASCENT_BONUS_XP = 10

    const val MAX_BIVAK_TOKENS = 5
    const val MAX_SIMULTANEOUS_DECAYED_TENTS = 3

    private val rankMilestones = listOf(
        0 to "Nováček v údolí",
        3 to "Výletník",
        7 to "Alpinista",
        14 to "Horský vůdce",
        30 to "Mistr hřebenů",
        60 to "Legenda Alp",
        100 to "Král vrcholu"
    )

    fun canonicalFullXp(tier: PassTier, isTent: Boolean): Int = when (tier) {
        PassTier.BRONZE -> if (isTent) TENT_BRONZE_XP else FLAG_BRONZE_XP
        PassTier.SILVER -> if (isTent) TENT_SILVER_XP else FLAG_SILVER_XP
        PassTier.GOLD -> if (isTent) TENT_GOLD_XP else FLAG_GOLD_XP
    }

    fun cooldownReducedXp(tier: PassTier, isTent: Boolean): Int = when (tier) {
        PassTier.BRONZE -> canonicalFullXp(tier, isTent)
        PassTier.SILVER -> if (isTent) 40 else 20
        PassTier.GOLD -> if (isTent) 50 else 25
    }

    /**
     * Soft cooldown check for Silver (18h after Bronze) and Gold (72h after Silver,
     * silently shortened to 48h when streak >= 14). Already-completed tiers don't trigger cooldown.
     */
    fun computeCooldown(
        progress: SubchapterProgressEntity?,
        targetTier: PassTier,
        isTent: Boolean,
        currentStreak: Int,
        nowMillis: Long
    ): CooldownInfo {
        val fullXp = canonicalFullXp(targetTier, isTent)
        val highestDone = progress?.highestPassCompleted ?: 0
        if (targetTier == PassTier.BRONZE || highestDone >= targetTier.passNumber) {
            return CooldownInfo(isActive = false, fullXp = fullXp, effectiveXp = fullXp, remainingMillis = 0L)
        }
        val prevDoneMillis = when (targetTier) {
            PassTier.SILVER -> progress?.bronzeCompletedAtMillis?.takeIf { it > 0L }
                ?: progress?.lastCompletedAtMillis?.takeIf { highestDone >= 1 }
            PassTier.GOLD -> progress?.silverCompletedAtMillis?.takeIf { it > 0L }
                ?: progress?.lastCompletedAtMillis?.takeIf { highestDone >= 2 }
            PassTier.BRONZE -> null
        } ?: return CooldownInfo(isActive = false, fullXp = fullXp, effectiveXp = fullXp, remainingMillis = 0L)

        val requiredWaitMillis = when (targetTier) {
            PassTier.SILVER -> 18L * HOUR_MILLIS
            PassTier.GOLD -> if (currentStreak >= 14) 48L * HOUR_MILLIS else 72L * HOUR_MILLIS
            PassTier.BRONZE -> 0L
        }
        val elapsed = (nowMillis - prevDoneMillis).coerceAtLeast(0L)
        val remaining = (requiredWaitMillis - elapsed).coerceAtLeast(0L)
        return if (remaining > 0L) {
            CooldownInfo(
                isActive = true,
                fullXp = fullXp,
                effectiveXp = cooldownReducedXp(targetTier, isTent),
                remainingMillis = remaining
            )
        } else {
            CooldownInfo(isActive = false, fullXp = fullXp, effectiveXp = fullXp, remainingMillis = 0L)
        }
    }

    /**
     * Computes gold tent decay across all gold tents, enforcing 14 -> 30 -> 60d exponential intervals,
     * silent streak durability (+25% at 7d, +50% at 21d), and max 3 simultaneous decayed tents.
     */
    fun computeDecayedTents(
        progressBySubchapterId: Map<String, SubchapterProgressEntity>,
        lessonNumberByLessonId: Map<String, Int>,
        currentStreak: Int,
        nowMillis: Long
    ): List<TentDecayInfo> {
        val streakFactor = when {
            currentStreak >= 21 -> 1.5f
            currentStreak >= 7 -> 1.25f
            else -> 1.0f
        }
        val candidates = ArrayList<Pair<Long, TentDecayInfo>>()
        for ((subId, entity) in progressBySubchapterId) {
            if (!subId.endsWith("_e")) continue
            if (entity.highestPassCompleted < PassTier.GOLD.passNumber) continue
            val lessonNumber = lessonNumberByLessonId[entity.lessonId] ?: continue

            val baseTimestamp = when {
                entity.lastGoldMaintainedAtMillis > 0L -> entity.lastGoldMaintainedAtMillis
                entity.goldCompletedAtMillis > 0L -> entity.goldCompletedAtMillis
                else -> entity.lastCompletedAtMillis
            }
            if (baseTimestamp <= 0L) continue

            val baseDays = when (entity.decayStage) {
                0 -> 14
                1 -> 30
                else -> 60
            }
            val effectiveIntervalMillis = (baseDays * DAY_MILLIS * streakFactor).roundToLong()
            val elapsed = nowMillis - baseTimestamp
            if (elapsed >= effectiveIntervalMillis) {
                val overdueMillis = elapsed - effectiveIntervalMillis
                val overdueDays = (overdueMillis / DAY_MILLIS).toInt().coerceAtLeast(1)
                val decayProgress = (0.30f + (overdueMillis.toFloat() / (7f * DAY_MILLIS)) * 0.70f)
                    .coerceIn(0.30f, 1.0f)
                candidates.add(
                    overdueMillis to TentDecayInfo(
                        lessonId = entity.lessonId,
                        subchapterId = subId,
                        lessonNumber = lessonNumber,
                        decayProgress = decayProgress,
                        overdueDays = overdueDays
                    )
                )
            }
        }
        return candidates
            .sortedByDescending { it.first }
            .take(MAX_SIMULTANEOUS_DECAYED_TENTS)
            .map { it.second }
            .sortedBy { it.lessonNumber }
    }

    /**
     * Counts consecutive streak days ending on [todayIso] (or yesterday while today is still open).
     * Days in [bivakDates] preserve the streak bridge without adding to the count.
     */
    fun computeStreakWithBivaks(
        activeGoalDates: Set<String>,
        bivakDates: Set<String>,
        todayIso: String
    ): Int {
        if (activeGoalDates.isEmpty()) return 0
        val yesterdayIso = DateHelper.addDaysIso(todayIso, -1)
        var cursor = when {
            activeGoalDates.contains(todayIso) || bivakDates.contains(todayIso) -> todayIso
            activeGoalDates.contains(yesterdayIso) || bivakDates.contains(yesterdayIso) -> yesterdayIso
            else -> return 0
        }
        var streak = 0
        var guard = 0
        while (guard < 4000) {
            guard++
            if (activeGoalDates.contains(cursor)) {
                streak++
                cursor = DateHelper.addDaysIso(cursor, -1)
            } else if (bivakDates.contains(cursor)) {
                cursor = DateHelper.addDaysIso(cursor, -1)
            } else {
                break
            }
        }
        return streak
    }

    fun rankForStreak(streakDays: Int): ClimberRank {
        var current = rankMilestones.first()
        var nextMilestone: Int? = null
        for (i in rankMilestones.indices) {
            if (streakDays >= rankMilestones[i].first) {
                current = rankMilestones[i]
                nextMilestone = rankMilestones.getOrNull(i + 1)?.first
            } else {
                if (nextMilestone == null) nextMilestone = rankMilestones[i].first
                break
            }
        }
        return ClimberRank(
            titleCs = current.second,
            minStreak = current.first,
            nextMilestoneDays = nextMilestone
        )
    }

    fun formatDurationShort(millis: Long): String {
        val totalMinutes = (millis / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours >= 24 -> {
                val days = hours / 24
                val remHours = hours % 24
                "${days}d ${remHours}h"
            }
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins} min"
        }
    }

    /**
     * Test-out is only allowed for the next unearned tent in line: the lesson itself must
     * already be unlocked (Lesson 1, or previous lesson's Bronze tent completed) and this
     * lesson must not yet have its Bronze tent completed.
     */
    fun canTestOutLesson(
        lessonId: String,
        subchapterIds: List<String>,
        unlockedLessonIds: Set<String>,
        subchapterTiers: Map<String, Int>
    ): Boolean {
        if (!unlockedLessonIds.contains(lessonId)) return false
        if (subchapterIds.isEmpty()) return false
        return subchapterIds.any { (subchapterTiers[it] ?: 0) < 1 }
    }
}
