package cz.ingelingo.app.domain

import cz.ingelingo.app.data.local.SubchapterProgressEntity
import cz.ingelingo.app.data.model.PassTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionRulesTest {

    @Test
    fun softCooldownReducesXpAndSilentlyShortensGoldAt14DayStreak() {
        val t0 = 1_700_000_000_000L
        val entity = SubchapterProgressEntity(
            subchapterId = "l01_a",
            lessonId = "lesson_01",
            completedCount = 2,
            bestAccuracyPercent = 100,
            totalXpEarned = 90,
            lastCompletedAtMillis = t0,
            highestPassCompleted = 2,
            bronzeCompletedAtMillis = t0 - 2 * ProgressionRules.DAY_MILLIS,
            silverCompletedAtMillis = t0
        )

        // With streak 5 (< 14), Gold cooldown is 72h -> after 50h it is still active
        val cd50ShortStreak = ProgressionRules.computeCooldown(
            progress = entity,
            targetTier = PassTier.GOLD,
            isTent = false,
            currentStreak = 5,
            nowMillis = t0 + 50L * ProgressionRules.HOUR_MILLIS
        )
        assertTrue(cd50ShortStreak.isActive)
        assertEquals(60, cd50ShortStreak.fullXp)
        assertEquals(25, cd50ShortStreak.effectiveXp)

        // With streak 14 (>= 14), Gold cooldown silently shortens to 48h -> after 50h it is cleared
        val cd50LongStreak = ProgressionRules.computeCooldown(
            progress = entity,
            targetTier = PassTier.GOLD,
            isTent = false,
            currentStreak = 14,
            nowMillis = t0 + 50L * ProgressionRules.HOUR_MILLIS
        )
        assertFalse(cd50LongStreak.isActive)
        assertEquals(60, cd50LongStreak.effectiveXp)
    }

    @Test
    fun goldTentDecayRespectsExponentialIntervalsSilentStreakDurabilityAndCapOf3() {
        val now = 2_000_000_000_000L
        val progress = mapOf(
            "l01_e" to goldTent("lesson_01", "l01_e", now - 16L * ProgressionRules.DAY_MILLIS, stage = 0),
            "l02_e" to goldTent("lesson_02", "l02_e", now - 20L * ProgressionRules.DAY_MILLIS, stage = 0),
            "l03_e" to goldTent("lesson_03", "l03_e", now - 35L * ProgressionRules.DAY_MILLIS, stage = 1),
            "l04_e" to goldTent("lesson_04", "l04_e", now - 40L * ProgressionRules.DAY_MILLIS, stage = 0)
        )
        val lessonNums = mapOf(
            "lesson_01" to 1,
            "lesson_02" to 2,
            "lesson_03" to 3,
            "lesson_04" to 4
        )

        // Streak 0: all 4 tents passed their base intervals (14/14/30/14), capped to 3 simultaneous
        val decayedStreak0 = ProgressionRules.computeDecayedTents(progress, lessonNums, 0, now)
        assertEquals(3, decayedStreak0.size)

        // Streak 7 (+25% => 14d becomes 17.5d): l01_e (16d old) is NOT decayed yet!
        val decayedStreak7 = ProgressionRules.computeDecayedTents(progress, lessonNums, 7, now)
        assertFalse(decayedStreak7.any { it.lessonId == "lesson_01" })

        // Streak 21 (+50% => 14d becomes 21d, 30d becomes 45d): only l04_e (40d >= 21d) decays
        val decayedStreak21 = ProgressionRules.computeDecayedTents(progress, lessonNums, 21, now)
        assertEquals(listOf(4), decayedStreak21.map { it.lessonNumber })
    }

    @Test
    fun streakWithBivaksBridgesFreezesWithoutIncrementingStreak() {
        val today = "2026-12-13"
        val active = setOf("2026-12-13", "2026-12-12", "2026-12-10", "2026-12-09")
        val bivaks = setOf("2026-12-11")
        // 4 active goal days bridged over 1 bivak day = 4-day streak
        val streak = ProgressionRules.computeStreakWithBivaks(active, bivaks, today)
        assertEquals(4, streak)
    }

    @Test
    fun testOutOnlyAllowedForNextUnlockedUnearnedTentInSequence() {
        val l1Subs = listOf("l01_a", "l01_b", "l01_c", "l01_d", "l01_e")
        val l2Subs = listOf("l02_a", "l02_b", "l02_c", "l02_d", "l02_e")

        // Initially only L1 is unlocked: L1 allowed (untouched or partially started), L2 denied
        assertTrue(ProgressionRules.canTestOutLesson("lesson_01", l1Subs, setOf("lesson_01"), emptyMap()))
        assertTrue(ProgressionRules.canTestOutLesson("lesson_01", l1Subs, setOf("lesson_01"), mapOf("l01_a" to 1)))
        assertFalse(ProgressionRules.canTestOutLesson("lesson_02", l2Subs, setOf("lesson_01"), emptyMap()))

        // Once L1 has Bronze through 1E and L2 unlocks: L1 no longer needs test-out, L2 is allowed
        val l1DoneTiers = l1Subs.associateWith { 1 }
        assertFalse(ProgressionRules.canTestOutLesson("lesson_01", l1Subs, setOf("lesson_01", "lesson_02"), l1DoneTiers))
        assertTrue(ProgressionRules.canTestOutLesson("lesson_02", l2Subs, setOf("lesson_01", "lesson_02"), l1DoneTiers))
    }

    private fun goldTent(lessonId: String, subId: String, goldTs: Long, stage: Int) =
        SubchapterProgressEntity(
            subchapterId = subId,
            lessonId = lessonId,
            completedCount = 3,
            bestAccuracyPercent = 100,
            totalXpEarned = 200,
            lastCompletedAtMillis = goldTs,
            highestPassCompleted = 3,
            bronzeCompletedAtMillis = goldTs - 4L * ProgressionRules.DAY_MILLIS,
            silverCompletedAtMillis = goldTs - 2L * ProgressionRules.DAY_MILLIS,
            goldCompletedAtMillis = goldTs,
            decayStage = stage,
            lastGoldMaintainedAtMillis = goldTs
        )
}
