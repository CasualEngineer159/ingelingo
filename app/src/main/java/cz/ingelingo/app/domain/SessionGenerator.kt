package cz.ingelingo.app.domain

import cz.ingelingo.app.data.content.ExerciseWithContext
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.ReadingQuestion
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import kotlin.random.Random

/**
 * Generates non-deterministic yet controlled learning sessions from pool-based lesson definitions.
 *
 * Cross-session anti-repetition uses a persistent Room shuffle-bag (`seenCount == 0` first,
 * immediately preceding attempt pushed to the back). Intra-session pacing avoids >2 identical types
 * in a row, avoids repeating `conceptTag` within 2 steps, avoids consecutive identical `grammarRefId`,
 * and balances multiple-choice correct-slot distribution across buttons 0..3.
 */
object SessionGenerator {

    data class ExposureState(
        val seenCount: Int = 0,
        val lastAttemptId: Long = 0L
    )

    fun poolKeyForSubchapter(subchapterId: String, passNumber: Int): String =
        "sub_${subchapterId}_p$passNumber"

    fun poolKeyForMaintenance(lessonId: String): String =
        "maint_$lessonId"

    fun poolKeyForTestOut(lessonId: String): String =
        "testout_$lessonId"

    /** Generates a session for a subchapter pass (Bronze, Silver, Gold, or Tent E). */
    fun generateSubchapterPass(
        lesson: LessonContent,
        subchapter: SubchapterContent,
        pass: SubchapterPass,
        history: Map<String, ExposureState>,
        random: Random = Random.Default
    ): List<ExerciseWithContext> {
        val rawSteps = pass.resolvedSteps()
        if (rawSteps.isEmpty()) return emptyList()

        val hasIntroCards = rawSteps.any { it.isIntroStep }
        val tracker = SlotTracker()
        val chosen = if (hasIntroCards) {
            generateIntroBlockedSession(
                steps = rawSteps,
                blockSizes = pass.blockSizes,
                history = history,
                tracker = tracker,
                random = random
            )
        } else {
            val targetCount = (pass.sessionSize ?: rawSteps.size).coerceIn(1, rawSteps.size)
            val sampled = sampleStratifiedNonIntro(
                pool = rawSteps,
                targetCount = targetCount,
                isExamOrTent = subchapter.code == "E",
                history = history,
                random = random
            )
            scheduleAntiStreak(sampled, allowFirstReading = false)
                .map { materializeExercise(it, tracker, random) }
        }

        return chosen.map { ex ->
            ExerciseWithContext(
                lessonId = lesson.id,
                lessonNumber = lesson.number,
                subchapterId = subchapter.id,
                subchapterCode = subchapter.code,
                exercise = ex
            )
        }
    }

    /** Generates a Tent maintenance session from [pool] up to `lesson.maintenanceSessionSize`. */
    fun generateMaintenance(
        lesson: LessonContent,
        pool: List<ExerciseWithContext>,
        history: Map<String, ExposureState>,
        random: Random = Random.Default
    ): List<ExerciseWithContext> {
        if (pool.isEmpty()) return emptyList()
        val targetCount = lesson.maintenanceSessionSize.coerceIn(1, pool.size)
        return generatePoolSession(pool, targetCount, history, random)
    }

    /** Generates a Tent test-out session from [pool] up to `lesson.testOutSessionSize`. */
    fun generateTestOut(
        lesson: LessonContent,
        pool: List<ExerciseWithContext>,
        history: Map<String, ExposureState>,
        random: Random = Random.Default
    ): List<ExerciseWithContext> {
        if (pool.isEmpty()) return emptyList()
        val targetCount = lesson.testOutSessionSize.coerceIn(1, pool.size)
        return generatePoolSession(pool, targetCount, history, random)
    }

    private fun generatePoolSession(
        pool: List<ExerciseWithContext>,
        targetCount: Int,
        history: Map<String, ExposureState>,
        random: Random
    ): List<ExerciseWithContext> {
        val ctxById = pool.associateBy { it.exercise.id }
        val sampled = sampleStratifiedNonIntro(
            pool = pool.map { it.exercise },
            targetCount = targetCount,
            isExamOrTent = true,
            history = history,
            random = random
        )
        val tracker = SlotTracker()
        return scheduleAntiStreak(sampled, allowFirstReading = false).mapNotNull { ex ->
            val orig = ctxById[ex.id] ?: return@mapNotNull null
            orig.copy(exercise = materializeExercise(ex, tracker, random))
        }
    }

    /**
     * Preserves intro card order (`VOCAB_INTRO`, `GRAMMAR_INTRO`) and block sequence (`b1`, `b2`, ...)
     * while drawing each practice block from its shuffle-bag and scheduling steps against streaks.
     */
    private fun generateIntroBlockedSession(
        steps: List<Exercise>,
        blockSizes: Map<String, Int>,
        history: Map<String, ExposureState>,
        tracker: SlotTracker,
        random: Random
    ): List<Exercise> {
        val result = mutableListOf<Exercise>()
        var blockCounter = 0
        var speakingUsed = 0
        var idx = 0

        while (idx < steps.size) {
            if (steps[idx].isIntroStep) {
                while (idx < steps.size && steps[idx].isIntroStep) {
                    result += materializeExercise(steps[idx], tracker, random)
                    idx++
                }
            } else {
                val blockStart = idx
                while (idx < steps.size && !steps[idx].isIntroStep) {
                    idx++
                }
                blockCounter++
                val blockPool = steps.subList(blockStart, idx)
                val blockKey = "b$blockCounter"
                val targetSize = (blockSizes[blockKey] ?: blockPool.size).coerceIn(1, blockPool.size)
                val picked = sampleIntroBlock(
                    blockPool = blockPool,
                    targetSize = targetSize,
                    remainingSpeakingQuota = (2 - speakingUsed).coerceAtLeast(0),
                    history = history,
                    random = random
                )
                speakingUsed += picked.count { it.type == ExerciseType.SPEAKING }
                val scheduled = scheduleAntiStreak(picked, allowFirstReading = blockCounter > 1)
                scheduled.forEach { result += materializeExercise(it, tracker, random) }
            }
        }
        return result
    }

    private fun sampleIntroBlock(
        blockPool: List<Exercise>,
        targetSize: Int,
        remainingSpeakingQuota: Int,
        history: Map<String, ExposureState>,
        random: Random
    ): List<Exercise> {
        if (targetSize >= blockPool.size) {
            return pickFromBag(blockPool, blockPool.size, { it.id }, history, random)
        }
        val selected = mutableListOf<Exercise>()
        val selectedIds = mutableSetOf<String>()

        val readings = blockPool.filter { it.type == ExerciseType.READING_COMPREHENSION }
        if (readings.isNotEmpty() && selected.size < targetSize) {
            pickFromBag(readings, 1, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }

        val speaking = blockPool.filter { it.type == ExerciseType.SPEAKING && it.id !in selectedIds }
        if (speaking.isNotEmpty() && remainingSpeakingQuota > 0 && targetSize >= 4 && selected.size < targetSize) {
            pickFromBag(speaking, 1, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }

        val remaining = blockPool.filter {
            it.id !in selectedIds &&
                it.type != ExerciseType.READING_COMPREHENSION &&
                it.type != ExerciseType.SPEAKING
        }
        val need = targetSize - selected.size
        if (need > 0) {
            pickFromBag(remaining, need, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }

        if (selected.size < targetSize) {
            val fallback = blockPool.filter { it.id !in selectedIds }
            pickFromBag(fallback, targetSize - selected.size, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }
        return selected
    }

    private fun sampleStratifiedNonIntro(
        pool: List<Exercise>,
        targetCount: Int,
        isExamOrTent: Boolean,
        history: Map<String, ExposureState>,
        random: Random
    ): List<Exercise> {
        val eligible = if (isExamOrTent) {
            pool.filter { it.type != ExerciseType.SPEAKING }.ifEmpty { pool }
        } else {
            pool
        }
        if (targetCount >= eligible.size) {
            return pickFromBag(eligible, eligible.size, { it.id }, history, random)
        }

        val selected = mutableListOf<Exercise>()
        val selectedIds = mutableSetOf<String>()

        fun addOneFrom(candidates: List<Exercise>) {
            if (selected.size >= targetCount) return
            val available = candidates.filter { it.id !in selectedIds }
            if (available.isEmpty()) return
            pickFromBag(available, 1, { it.id }, history, random).firstOrNull()?.let {
                selected += it
                selectedIds += it.id
            }
        }

        addOneFrom(eligible.filter { it.type == ExerciseType.READING_COMPREHENSION })
        addOneFrom(eligible.filter { it.type == ExerciseType.SENTENCE_ORDER })

        val listeningQuota = if (!isExamOrTent && targetCount >= 12) 2 else 1
        val listeningCandidates = eligible.filter { it.type == ExerciseType.LISTENING && it.id !in selectedIds }
        val listeningNeed = listeningQuota.coerceAtMost(targetCount - selected.size)
        if (listeningNeed > 0 && listeningCandidates.isNotEmpty()) {
            pickFromBag(listeningCandidates, listeningNeed, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }

        addOneFrom(eligible.filter { it.type == ExerciseType.TENSE_TRANSFORM })

        if (!isExamOrTent) {
            val speakingQuota = if (targetCount >= 12) 2 else 1
            val speakingCandidates = eligible.filter { it.type == ExerciseType.SPEAKING && it.id !in selectedIds }
            val speakingNeed = speakingQuota.coerceAtMost(targetCount - selected.size)
            if (speakingNeed > 0 && speakingCandidates.isNotEmpty()) {
                pickFromBag(speakingCandidates, speakingNeed, { it.id }, history, random).forEach {
                    selected += it
                    selectedIds += it.id
                }
            }
        }

        val regularPool = eligible.filter {
            it.id !in selectedIds &&
                it.type != ExerciseType.READING_COMPREHENSION &&
                it.type != ExerciseType.SPEAKING
        }

        if (isExamOrTent) {
            // Round-robin across grammarRefId buckets so exams cover all lesson grammar rules evenly
            val buckets = regularPool
                .groupBy { it.grammarRefId ?: "_general" }
                .values
                .map { pickFromBag(it, it.size, { ex -> ex.id }, history, random).toMutableList() }
                .sortedByDescending { it.size }
                .shuffled(random)
            var progressMade = true
            while (selected.size < targetCount && progressMade) {
                progressMade = false
                for (bucket in buckets) {
                    if (selected.size >= targetCount) break
                    val next = bucket.removeFirstOrNull() ?: continue
                    if (selectedIds.add(next.id)) {
                        selected += next
                        progressMade = true
                    }
                }
            }
        } else {
            val need = targetCount - selected.size
            if (need > 0 && regularPool.isNotEmpty()) {
                pickFromBag(regularPool, need, { it.id }, history, random).forEach {
                    selected += it
                    selectedIds += it.id
                }
            }
        }

        if (selected.size < targetCount) {
            val leftover = eligible.filter { it.id !in selectedIds }
            pickFromBag(leftover, targetCount - selected.size, { it.id }, history, random).forEach {
                selected += it
                selectedIds += it.id
            }
        }

        return selected
    }

    /**
     * Persistent shuffle-bag selector:
     * 1) `seenCount == 0` items first (shuffled)
     * 2) previously seen items NOT in the immediately preceding attempt (`lastAttemptId < maxAttempt`),
     *    ordered by lowest `seenCount` then oldest `lastAttemptId`, shuffled within ties
     * 3) items from the immediately preceding attempt (`lastAttemptId == maxAttempt`) pushed to the back
     */
    fun <T> pickFromBag(
        pool: List<T>,
        count: Int,
        idOf: (T) -> String,
        history: Map<String, ExposureState>,
        random: Random = Random.Default
    ): List<T> {
        if (count <= 0 || pool.isEmpty()) return emptyList()
        val maxAttempt = pool.maxOfOrNull { history[idOf(it)]?.lastAttemptId ?: 0L } ?: 0L

        val unseen = mutableListOf<T>()
        val olderSeen = mutableListOf<Pair<T, ExposureState>>()
        val justSeen = mutableListOf<Pair<T, ExposureState>>()

        for (item in pool) {
            val state = history[idOf(item)]
            if (state == null || state.seenCount <= 0) {
                unseen += item
            } else if (maxAttempt > 0L && state.lastAttemptId >= maxAttempt) {
                justSeen += item to state
            } else {
                olderSeen += item to state
            }
        }

        unseen.shuffle(random)

        val orderedOlder = olderSeen
            .shuffled(random)
            .sortedWith(compareBy<Pair<T, ExposureState>>({ it.second.seenCount }, { it.second.lastAttemptId }))
            .map { it.first }

        val orderedJustSeen = justSeen
            .shuffled(random)
            .sortedBy { it.second.seenCount }
            .map { it.first }

        return (unseen + orderedOlder + orderedJustSeen).take(count)
    }

    /**
     * Greedy intra-session scheduler minimizing type streaks (>2 identical consecutive),
     * close `conceptTag` repeats (distance <= 2), and back-to-back `grammarRefId` repeats.
     */
    fun scheduleAntiStreak(
        items: List<Exercise>,
        allowFirstReading: Boolean = false
    ): List<Exercise> {
        if (items.size <= 1) return items
        val remaining = items.toMutableList()
        val scheduled = ArrayList<Exercise>(items.size)

        while (remaining.isNotEmpty()) {
            val pos = scheduled.size
            val last1 = scheduled.getOrNull(pos - 1)
            val last2 = scheduled.getOrNull(pos - 2)

            var bestIdx = 0
            var bestPenalty = Int.MAX_VALUE

            for (i in remaining.indices) {
                val cand = remaining[i]
                var penalty = 0
                if (last1 != null && last2 != null && last1.type == cand.type && last2.type == cand.type) {
                    penalty += 1000
                }
                if (!allowFirstReading && pos == 0 && cand.type == ExerciseType.READING_COMPREHENSION) {
                    penalty += 250
                }
                if (last1 != null && last1.type == cand.type) {
                    penalty += if (cand.type == ExerciseType.SPEAKING) 220 else 120
                }
                if (cand.conceptTag != null &&
                    (last1?.conceptTag == cand.conceptTag || last2?.conceptTag == cand.conceptTag)
                ) {
                    penalty += 100
                }
                if (cand.grammarRefId != null && last1?.grammarRefId == cand.grammarRefId) {
                    penalty += 80
                }
                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestIdx = i
                }
            }

            scheduled += remaining.removeAt(bestIdx)
        }
        return scheduled
    }

    /** Materializes internal distractor/pair/tile/order pools for one [Exercise]. */
    fun materializeExercise(
        exercise: Exercise,
        tracker: SlotTracker = SlotTracker(),
        random: Random = Random.Default
    ): Exercise {
        val updatedWarmup = exercise.warmupExercise?.let { materializeExercise(it, tracker, random) }
        val updatedWarmups = exercise.warmupSteps.map { materializeExercise(it, tracker, random) }
        val updatedSpeakingFallback = exercise.speakingFallback?.let { materializeExercise(it, tracker, random) }

        val materialized = when (exercise.type) {
            ExerciseType.MULTIPLE_CHOICE -> materializeMultipleChoice(exercise, tracker, random)
            ExerciseType.LISTENING -> if (exercise.listeningMode == ListeningMode.CHOICE) {
                materializeMultipleChoice(exercise, tracker, random)
            } else {
                exercise
            }
            ExerciseType.MATCHING_PAIRS -> materializeMatchingPairs(exercise, random)
            ExerciseType.TILE_BUILDER -> materializeTileBuilder(exercise, random)
            ExerciseType.SENTENCE_ORDER -> materializeSentenceOrder(exercise, random)
            ExerciseType.READING_COMPREHENSION -> materializeReading(exercise, tracker, random)
            else -> exercise
        }

        return if (updatedWarmup !== exercise.warmupExercise ||
            updatedWarmups != exercise.warmupSteps ||
            updatedSpeakingFallback !== exercise.speakingFallback
        ) {
            materialized.copy(
                warmupExercise = updatedWarmup,
                warmupSteps = updatedWarmups,
                speakingFallback = updatedSpeakingFallback
            )
        } else {
            materialized
        }
    }

    private fun materializeMultipleChoice(
        ex: Exercise,
        tracker: SlotTracker,
        random: Random
    ): Exercise {
        val correctIdx = ex.correctOptionIndex ?: return ex
        if (ex.options.isEmpty() || correctIdx !in ex.options.indices) return ex
        val correctText = ex.options[correctIdx]
        val wrongPool = (ex.options.filterIndexed { i, _ -> i != correctIdx } + ex.extraDistractors)
            .filter { it != correctText }
            .distinct()
        val displaySize = ex.options.size.coerceIn(2, 4)
        val wrongNeeded = (displaySize - 1).coerceAtMost(wrongPool.size)
        val chosenWrong = wrongPool.shuffled(random).take(wrongNeeded)
        val finalSize = chosenWrong.size + 1
        val targetSlot = tracker.pickSlot(finalSize, random)
        val finalOptions = chosenWrong.toMutableList().apply {
            add(targetSlot.coerceIn(0, size), correctText)
        }
        return ex.copy(options = finalOptions, correctOptionIndex = targetSlot)
    }

    private fun materializeReading(
        ex: Exercise,
        tracker: SlotTracker,
        random: Random
    ): Exercise {
        val updatedQuestions = ex.questions.map { q -> materializeReadingQuestion(q, tracker, random) }
        val updatedBank = if (ex.subMode == ReadingSubMode.CLOZE_BANK && ex.wordBank.isNotEmpty()) {
            val required = ex.correctAnswersBySlot.values.distinct()
            val requiredSet = required.toSet()
            val distractorPool = (ex.wordBank.filter { it !in requiredSet } + ex.extraWordBankDistractors)
                .filter { it !in requiredSet }
                .distinct()
            val targetBankSize = ex.wordBank.size.coerceAtLeast(required.size)
            val distractorNeed = (targetBankSize - required.size).coerceIn(0, distractorPool.size)
            val chosenDistractors = distractorPool.shuffled(random).take(distractorNeed)
            (required + chosenDistractors).shuffled(random)
        } else {
            ex.wordBank
        }
        return ex.copy(questions = updatedQuestions, wordBank = updatedBank)
    }

    private fun materializeReadingQuestion(
        q: ReadingQuestion,
        tracker: SlotTracker,
        random: Random
    ): ReadingQuestion {
        if (q.options.isEmpty() || q.correctOptionIndex !in q.options.indices) return q
        val correctText = q.options[q.correctOptionIndex]
        val wrongPool = (q.options.filterIndexed { i, _ -> i != q.correctOptionIndex } + q.extraDistractors)
            .filter { it != correctText }
            .distinct()
        val displaySize = q.options.size.coerceIn(2, 4)
        val wrongNeeded = (displaySize - 1).coerceAtMost(wrongPool.size)
        val chosenWrong = wrongPool.shuffled(random).take(wrongNeeded)
        val targetSlot = tracker.pickSlot(chosenWrong.size + 1, random)
        val finalOptions = chosenWrong.toMutableList().apply {
            add(targetSlot.coerceIn(0, size), correctText)
        }
        return q.copy(options = finalOptions, correctOptionIndex = targetSlot)
    }

    private fun materializeMatchingPairs(ex: Exercise, random: Random): Exercise {
        if (ex.pairs.size <= 1) return ex
        val drawCount = ex.displayPairCount?.coerceIn(2, ex.pairs.size) ?: ex.pairs.size
        val drawn = ex.pairs.shuffled(random).take(drawCount)
        return ex.copy(pairs = drawn)
    }

    private fun materializeTileBuilder(ex: Exercise, random: Random): Exercise {
        if (ex.tiles.isEmpty()) return ex
        val existingLower = ex.tiles.map { it.lowercase() }.toSet()
        val extraPool = ex.extraDistractorTiles
            .filter { it.isNotBlank() && it.lowercase() !in existingLower }
            .distinct()
        val extraCount = minOf(2, extraPool.size)
        val combined = (ex.tiles + extraPool.shuffled(random).take(extraCount)).shuffled(random)
        return ex.copy(tiles = combined)
    }

    private fun materializeSentenceOrder(ex: Exercise, random: Random): Exercise {
        val n = ex.scrambledSentences.size
        if (n <= 1 || ex.correctOrderIndices.size != n) return ex
        val identity = (0 until n).toList()
        var perm = identity.shuffled(random)
        var guard = 0
        while (guard < 6) {
            val oldToNew = IntArray(n)
            perm.forEachIndexed { newIdx, oldIdx -> oldToNew[oldIdx] = newIdx }
            val candidateCorrect = ex.correctOrderIndices.map { oldToNew[it] }
            if (candidateCorrect != identity) {
                val newScrambled = perm.map { ex.scrambledSentences[it] }
                return ex.copy(
                    scrambledSentences = newScrambled,
                    correctOrderIndices = candidateCorrect
                )
            }
            perm = identity.shuffled(random)
            guard++
        }
        // Fallback: rotate by 1 if random shuffles happened to yield sorted identity
        val rotatedPerm = (1 until n) + 0
        val oldToNew = IntArray(n)
        rotatedPerm.forEachIndexed { newIdx, oldIdx -> oldToNew[oldIdx] = newIdx }
        return ex.copy(
            scrambledSentences = rotatedPerm.map { ex.scrambledSentences[it] },
            correctOrderIndices = ex.correctOrderIndices.map { oldToNew[it] }
        )
    }

    /** Balances correct button slot placement (0..3) and forbids 3x identical slot in a row. */
    class SlotTracker {
        val counts = IntArray(4)
        var lastSlot: Int = -1
        var secondLastSlot: Int = -1

        fun pickSlot(optionCount: Int, random: Random): Int {
            val size = optionCount.coerceIn(1, 4)
            if (size == 1) return 0
            val candidates = (0 until size).filterNot { it == lastSlot && lastSlot == secondLastSlot }
                .ifEmpty { (0 until size).toList() }
            val nonRepeating = candidates.filter { it != lastSlot }.ifEmpty { candidates }
            val minUsage = nonRepeating.minOf { counts[it] }
            val leastUsed = nonRepeating.filter { counts[it] == minUsage }
            val chosen = leastUsed[random.nextInt(leastUsed.size)]
            counts[chosen]++
            secondLastSlot = lastSlot
            lastSlot = chosen
            return chosen
        }
    }
}
