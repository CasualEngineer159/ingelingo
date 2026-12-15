package cz.ingelingo.app.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.content.ExerciseWithContext
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.LexiconEntry
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.PassTier
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.model.TranslationDirection
import cz.ingelingo.app.data.remote.AnswerJudgeRequest
import cz.ingelingo.app.data.remote.AnswerJudgeVerdict
import cz.ingelingo.app.domain.AnswerEvaluator
import cz.ingelingo.app.domain.AppErrorLogger
import cz.ingelingo.app.domain.EvaluationResult
import cz.ingelingo.app.domain.FeedbackEffects
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.ui.common.ClickableGermanText
import cz.ingelingo.app.ui.common.CountdownConfirmDialog
import cz.ingelingo.app.ui.common.FeedbackDialog
import cz.ingelingo.app.ui.common.LexiconLookupSheet
import cz.ingelingo.app.ui.common.buildFeedbackPayloadJson
import cz.ingelingo.app.ui.theme.AlmostCorrectBgLight
import kotlinx.coroutines.launch
import java.util.Random

sealed interface SessionMode {
    val title: String
    val items: List<ExerciseWithContext>
    val allowTapTranslate: Boolean
    val strictUmlauts: Boolean
    val enforceLives: Boolean

    data class Subchapter(
        val lesson: LessonContent,
        val subchapter: SubchapterContent,
        val pass: SubchapterPass,
        val isTent: Boolean = subchapter.code == "E",
        val isCooldownActive: Boolean = false,
        val effectiveXpReward: Int = pass.xpReward,
        val itemsOverride: List<ExerciseWithContext>? = null
    ) : SessionMode {
        val tier: PassTier = pass.resolvedTier()
        override val title: String =
            "L${lesson.number}${subchapter.code} · ${tier.labelCs}"
        override val allowTapTranslate: Boolean = !isTent
        override val strictUmlauts: Boolean = isTent || tier == PassTier.GOLD
        override val enforceLives: Boolean = true
        override val items: List<ExerciseWithContext> = itemsOverride ?: pass.resolvedSteps().map {
            ExerciseWithContext(
                lessonId = lesson.id,
                lessonNumber = lesson.number,
                subchapterId = subchapter.id,
                subchapterCode = subchapter.code,
                exercise = it
            )
        }
    }

    data class Maintenance(
        val lesson: LessonContent,
        override val items: List<ExerciseWithContext>
    ) : SessionMode {
        override val title: String = "Údržba zlata · Lekce ${lesson.number}"
        override val allowTapTranslate: Boolean = false
        override val strictUmlauts: Boolean = true
        override val enforceLives: Boolean = true
    }

    data class TestOut(
        val lesson: LessonContent,
        override val items: List<ExerciseWithContext>
    ) : SessionMode {
        override val title: String = "Rozřazovací test · Lekce ${lesson.number}"
        override val allowTapTranslate: Boolean = false
        override val strictUmlauts: Boolean = true
        override val enforceLives: Boolean = true
    }

    data class MistakeReview(
        override val items: List<ExerciseWithContext>
    ) : SessionMode {
        override val title: String = "Opakování chyb (SRS)"
        override val allowTapTranslate: Boolean = true
        override val strictUmlauts: Boolean = false
        override val enforceLives: Boolean = false
    }
}

data class SessionOutcome(
    val mode: SessionMode,
    val totalCount: Int,
    val correctCount: Int,
    val xpEarned: Int,
    val accuracyPercent: Int,
    val passedTestOut: Boolean,
    val cleanAscentBonus: Boolean = false
)

private sealed interface CheckedBanner {
    data class Correct(
        val message: String,
        val explanationCs: String,
        val grammarRefId: String?,
        val canReportAcceptedOverride: Boolean = false
    ) : CheckedBanner

    data class Almost(
        val expected: String,
        val hintCs: String,
        val explanationCs: String,
        val grammarRefId: String?
    ) : CheckedBanner

    data class Wrong(
        val expected: String,
        val explanationCs: String,
        val grammarRefId: String?,
        val userInputForDispute: String? = null,
        val canDisputeAnswer: Boolean = false
    ) : CheckedBanner
}

/** Full-screen interactive exercise session with 12 step types, 3 karabinky, tap-to-translate, AI judge & manual override. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    mode: SessionMode,
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    highestReachedLesson: Int,
    hasWorkerConfigured: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    getExtraAnswers: (String) -> List<String>,
    onSpeak: (String, Float) -> Unit,
    onJudgeAnswer: suspend (AnswerJudgeRequest) -> AnswerJudgeVerdict,
    onSubmitFeedback: (reportType: String, popis: String, payloadJson: String, errorLog: String) -> Unit,
    onExerciseMistake: (ExerciseWithContext) -> Unit,
    onMistakeReviewResult: (String, Boolean) -> Unit,
    onOpenGrammar: (String) -> Unit,
    onFinish: (SessionOutcome) -> Unit,
    onAbort: () -> Unit,
    onRegenerateRetry: (() -> Unit)? = null
) {
    val initialItems = mode.items
    if (initialItems.isEmpty()) {
        onAbort()
        return
    }

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var attemptSeed by remember { mutableIntStateOf(0) }
    val queue = remember(attemptSeed) { mutableStateListOf<ExerciseWithContext>().apply { addAll(initialItems) } }
    var currentIndex by remember(attemptSeed) { mutableIntStateOf(0) }
    var lives by remember(attemptSeed) { mutableIntStateOf(3) }
    var lostAnyLife by remember(attemptSeed) { mutableStateOf(false) }
    var correctGradedCount by remember(attemptSeed) { mutableIntStateOf(0) }
    var totalGradedOriginal by remember(attemptSeed) {
        mutableIntStateOf(initialItems.count { !it.exercise.isNonPunitiveStep })
    }
    var inRepairPhase by remember(attemptSeed) { mutableStateOf(false) }
    val repairIdsQueued = remember(attemptSeed) { HashSet<String>() }
    val repairQueue = remember(attemptSeed) { ArrayList<ExerciseWithContext>() }

    var finishedOutcome by remember(attemptSeed) { mutableStateOf<SessionOutcome?>(null) }
    var failedByLives by remember(attemptSeed) { mutableStateOf(false) }

    val currentItem = queue[currentIndex]
    var fallbackExercise by remember(attemptSeed, currentIndex) { mutableStateOf<Exercise?>(null) }
    val exercise = fallbackExercise ?: currentItem.exercise

    var selectedOption by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<Int?>(null) }
    var typedText by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(TextFieldValue("")) }
    val selectedTileIndices = remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateListOf<Int>() }
    var warmupSelectedIndex by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<Int?>(null) }
    var warmupChecked by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }

    // Matching pairs state
    val matchedPairIds = remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateListOf<String>() }
    var selectedLeftId by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var matchingErrorFlash by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var matchingHadMistake by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }

    // Reading Comprehension & Sentence Order state
    val selectedReadingQuestions = remember(attemptSeed, currentIndex, fallbackExercise) {
        mutableStateMapOf<String, Int>()
    }
    val selectedClozeSlots = remember(attemptSeed, currentIndex, fallbackExercise) {
        mutableStateMapOf<String, String>()
    }
    val orderedSentenceIndices = remember(attemptSeed, currentIndex, fallbackExercise) {
        mutableStateListOf<Int>().apply {
            addAll(exercise.scrambledSentences.indices)
        }
    }

    var checkedBanner by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<CheckedBanner?>(null) }
    var speakingRetryHint by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var speakingFailedAttempts by remember(attemptSeed, currentIndex, fallbackExercise) { mutableIntStateOf(0) }
    var speakingLastRecognized by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var currentLostLifeThisStep by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }
    var judgingInProgress by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }
    var disputeInfoMessage by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var showManualOverrideButton by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }
    var disputeExpanded by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }
    var showForceAcceptConfirm by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }
    var lastJudgeVerdictString by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf<String?>(null) }
    var manualOverrideUsed by remember(attemptSeed, currentIndex, fallbackExercise) { mutableStateOf(false) }

    // Lexicon lookup, feedback & exit confirmation dialogs
    var lexiconPopup by remember { mutableStateOf<Pair<String, LexiconEntry?>?>(null) }
    var feedbackDialogRequest by remember { mutableStateOf<FeedbackDialogRequest?>(null) }
    var showAbortConfirm by remember { mutableStateOf(false) }

    val hasMadeProgress = currentIndex > 0 || checkedBanner != null || inRepairPhase
    val requestAbort: () -> Unit = {
        if (hasMadeProgress) showAbortConfirm = true else onAbort()
    }

    BackHandler(enabled = !failedByLives && finishedOutcome == null) {
        requestAbort()
    }

    if (failedByLives) {
        FailedLivesScreen(
            modeTitle = mode.title,
            onRetry = {
                if (onRegenerateRetry != null) {
                    onRegenerateRetry()
                } else {
                    attemptSeed++
                }
            },
            onBack = onAbort
        )
        return
    }

    val outcome = finishedOutcome
    if (outcome != null) {
        SessionSummaryScreen(
            outcome = outcome,
            onDone = { onFinish(outcome) }
        )
        return
    }

    val sessionSalt = remember(mode, attemptSeed) { kotlin.random.Random.nextLong() }
    val shuffledTiles = remember(exercise.id, sessionSalt) {
        exercise.tiles.mapIndexed { idx, text -> idx to text }
            .shuffled(Random(exercise.id.hashCode().toLong() xor sessionSalt))
    }
    val shuffledRightPairs = remember(exercise.id, sessionSalt) {
        exercise.pairs.shuffled(Random(exercise.id.hashCode().toLong() xor (sessionSalt + 31L)))
    }

    val clozeSlotKeys = remember(exercise.id, exercise.readingTextDe) {
        Regex("\\{\\{(\\d+)\\}\\}").findAll(exercise.readingTextDe.orEmpty())
            .map { it.groupValues[1] }.distinct().toList()
    }

    val canSubmit = when (exercise.type) {
        ExerciseType.VOCAB_INTRO,
        ExerciseType.GRAMMAR_INTRO -> true
        ExerciseType.MULTIPLE_CHOICE -> selectedOption != null
        ExerciseType.FILL_IN_BLANK -> typedText.text.isNotBlank()
        ExerciseType.TILE_BUILDER -> selectedTileIndices.isNotEmpty()
        ExerciseType.TRANSLATION -> typedText.text.isNotBlank()
        ExerciseType.MATCHING_PAIRS -> matchedPairIds.size == exercise.pairs.size
        ExerciseType.LISTENING -> if (exercise.listeningMode == ListeningMode.CHOICE) {
            selectedOption != null
        } else {
            typedText.text.isNotBlank()
        }
        ExerciseType.READING_COMPREHENSION -> if (exercise.subMode == ReadingSubMode.CLOZE_BANK) {
            clozeSlotKeys.isNotEmpty() && clozeSlotKeys.all { selectedClozeSlots[it] != null }
        } else {
            exercise.questions.isNotEmpty() && exercise.questions.all { selectedReadingQuestions[it.id] != null }
        }
        ExerciseType.SENTENCE_ORDER -> orderedSentenceIndices.isNotEmpty()
        ExerciseType.TENSE_TRANSFORM -> typedText.text.isNotBlank()
        ExerciseType.SPEAKING -> false
    }

    fun recordOutcomeForCurrent(isCorrect: Boolean, countAsLifeLoss: Boolean = true) {
        if (!inRepairPhase) {
            if (isCorrect) {
                correctGradedCount++
            } else {
                onExerciseMistake(currentItem)
                if (mode.enforceLives && countAsLifeLoss) {
                    lives = (lives - 1).coerceAtLeast(0)
                    lostAnyLife = true
                    currentLostLifeThisStep = true
                }
                if (repairIdsQueued.add(currentItem.exercise.id)) {
                    repairQueue.add(currentItem)
                }
            }
        }
        if (mode is SessionMode.MistakeReview) {
            onMistakeReviewResult(currentItem.exercise.id, isCorrect)
        }
        FeedbackEffects.playAnswerFeedback(
            view = view,
            isCorrect = isCorrect,
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled
        )
    }

    fun applyOverriddenSuccess(reasonMessage: String, isManual: Boolean) {
        if (!inRepairPhase) {
            if (currentLostLifeThisStep && lives < 3) {
                lives++
                currentLostLifeThisStep = false
            }
            correctGradedCount++
            repairIdsQueued.remove(currentItem.exercise.id)
            repairQueue.removeAll { it.exercise.id == currentItem.exercise.id }
        }
        manualOverrideUsed = isManual
        showManualOverrideButton = false
        checkedBanner = CheckedBanner.Correct(
            message = reasonMessage,
            explanationCs = "Odpověď byla uznána.",
            grammarRefId = exercise.grammarRefId,
            canReportAcceptedOverride = !isManual && !hasWorkerConfigured
        )
        if (isManual) {
            val popis = "Automatický report: uživatel si silou uznal odpověď (${exercise.id})."
            val payload = buildFeedbackPayloadJson(
                reportType = "answer-report",
                lessonId = currentItem.lessonId,
                subchapterId = currentItem.subchapterId,
                tier = (mode as? SessionMode.Subchapter)?.tier?.name,
                exerciseId = exercise.id,
                prompt = exercise.promptCs,
                expectedAnswers = exercise.acceptableAnswers + getExtraAnswers(exercise.id),
                userInput = typedText.text,
                aiJudgeVerdict = lastJudgeVerdictString ?: "forced_manual_override",
                manualOverrideUsed = true,
                userComment = popis
            )
            val errLog = AppErrorLogger.collectRecentLog(context).orEmpty()
            onSubmitFeedback("answer-report", popis, payload, errLog)
        }
    }

    fun evaluateTextCandidates(input: String, candidates: List<String>, userInputForDispute: String?) {
        val extras = getExtraAnswers(exercise.id)
        when (
            val result = AnswerEvaluator.evaluate(
                userInput = input,
                acceptableAnswers = candidates,
                extraOverrides = extras,
                strictUmlauts = mode.strictUmlauts
            )
        ) {
            is EvaluationResult.Correct -> {
                recordOutcomeForCurrent(true)
                checkedBanner = CheckedBanner.Correct(
                    "Správně!",
                    exercise.explanationCs,
                    exercise.grammarRefId
                )
            }
            is EvaluationResult.AlmostCorrect -> {
                recordOutcomeForCurrent(true)
                checkedBanner = CheckedBanner.Almost(
                    expected = result.expectedAnswer,
                    hintCs = result.hintCs,
                    explanationCs = exercise.explanationCs,
                    grammarRefId = exercise.grammarRefId
                )
            }
            is EvaluationResult.Incorrect -> {
                recordOutcomeForCurrent(false)
                val fullReason = buildString {
                    if (!result.reasonCs.isNullOrBlank()) {
                        append(result.reasonCs).append('\n')
                    }
                    append(exercise.explanationCs)
                }
                checkedBanner = CheckedBanner.Wrong(
                    expected = result.expectedAnswer,
                    explanationCs = fullReason,
                    grammarRefId = exercise.grammarRefId,
                    userInputForDispute = userInputForDispute,
                    canDisputeAnswer = exercise.isOpenTypedExercise
                )
            }
        }
    }

    fun evaluateSpeakingAttempt(hypotheses: List<String>) {
        val expected = buildList {
            exercise.targetSentenceDe?.let { add(it) }
            addAll(exercise.acceptableVariants)
        }
        val recognized = hypotheses.firstOrNull { it.isNotBlank() }.orEmpty()
        speakingLastRecognized = recognized.takeIf { it.isNotBlank() }
        if (AnswerEvaluator.evaluateSpeaking(hypotheses, expected)) {
            speakingRetryHint = null
            FeedbackEffects.playAnswerFeedback(
                view = view,
                isCorrect = true,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled
            )
            checkedBanner = CheckedBanner.Correct(
                message = "Skvělá výslovnost!",
                explanationCs = exercise.explanationCs,
                grammarRefId = exercise.grammarRefId
            )
        } else {
            speakingFailedAttempts++
            val maxAttempts = AnswerEvaluator.SPEAKING_ATTEMPTS_BEFORE_SKIP
            speakingRetryHint = if (speakingFailedAttempts >= maxAttempts) {
                if (recognized.isNotBlank()) {
                    "Výslovnost zatím nesedí (pokus $speakingFailedAttempts/$maxAttempts, rozpoznáno: „$recognized“) — můžeš to dál zkoušet, nebo cvičení přeskočit bez ztráty karabinek."
                } else {
                    "Výslovnost zatím nesedí (pokus $speakingFailedAttempts/$maxAttempts) — můžeš to dál zkoušet, nebo cvičení přeskočit bez ztráty karabinek."
                }
            } else {
                if (recognized.isNotBlank()) {
                    "Výslovnost zatím nesedí (pokus $speakingFailedAttempts/$maxAttempts, rozpoznáno: „$recognized“) — zkus to ještě jednou (nebere karabinky)."
                } else {
                    "Výslovnost zatím nesedí (pokus $speakingFailedAttempts/$maxAttempts) — zkus to ještě jednou (nebere karabinky)."
                }
            }
        }
    }

    fun handleSpeakingRecognitionFailure(message: String) {
        speakingFailedAttempts++
        val maxAttempts = AnswerEvaluator.SPEAKING_ATTEMPTS_BEFORE_SKIP
        speakingRetryHint = if (speakingFailedAttempts >= maxAttempts) {
            "$message (pokus $speakingFailedAttempts/$maxAttempts — teď už můžeš cvičení bez penalizace přeskočit)."
        } else {
            "$message (pokus $speakingFailedAttempts/$maxAttempts — nebere karabinky)."
        }
    }

    fun evaluateCurrent() {
        when (exercise.type) {
            ExerciseType.VOCAB_INTRO,
            ExerciseType.GRAMMAR_INTRO -> {
                // Intro steps never deduct karabinky
                if (!warmupChecked && (exercise.warmupExercise != null || exercise.warmupSteps.isNotEmpty())) {
                    warmupChecked = true
                }
                if (currentIndex + 1 < queue.size) {
                    currentIndex++
                } else {
                    checkedBanner = CheckedBanner.Correct(
                        message = "Úvodní krok dokončen",
                        explanationCs = "Pokračuj na vyhodnocení lekce.",
                        grammarRefId = exercise.grammarRefId
                    )
                }
            }

            ExerciseType.MULTIPLE_CHOICE -> {
                val chosen = selectedOption ?: return
                val expectedIdx = exercise.correctOptionIndex ?: 0
                val ok = chosen == expectedIdx
                recordOutcomeForCurrent(ok)
                checkedBanner = if (ok) {
                    CheckedBanner.Correct("Správně!", exercise.explanationCs, exercise.grammarRefId)
                } else {
                    CheckedBanner.Wrong(
                        expected = exercise.options.getOrElse(expectedIdx) { "" },
                        explanationCs = exercise.explanationCs,
                        grammarRefId = exercise.grammarRefId
                    )
                }
            }

            ExerciseType.FILL_IN_BLANK,
            ExerciseType.TRANSLATION,
            ExerciseType.TENSE_TRANSFORM -> {
                evaluateTextCandidates(typedText.text, exercise.acceptableAnswers, typedText.text)
            }

            ExerciseType.LISTENING -> {
                if (exercise.listeningMode == ListeningMode.CHOICE) {
                    val chosen = selectedOption ?: return
                    val expectedIdx = exercise.correctOptionIndex ?: 0
                    val ok = chosen == expectedIdx
                    recordOutcomeForCurrent(ok)
                    checkedBanner = if (ok) {
                        CheckedBanner.Correct("Správně!", exercise.explanationCs, exercise.grammarRefId)
                    } else {
                        CheckedBanner.Wrong(
                            expected = exercise.options.getOrElse(expectedIdx) { "" },
                            explanationCs = exercise.explanationCs,
                            grammarRefId = exercise.grammarRefId
                        )
                    }
                } else {
                    evaluateTextCandidates(typedText.text, exercise.acceptableAnswers, typedText.text)
                }
            }

            ExerciseType.TILE_BUILDER -> {
                val built = selectedTileIndices.mapNotNull { origIdx ->
                    exercise.tiles.getOrNull(origIdx)
                }.joinToString(" ")
                evaluateTextCandidates(built, exercise.acceptableAnswers, null)
            }

            ExerciseType.MATCHING_PAIRS -> {
                val ok = !matchingHadMistake
                recordOutcomeForCurrent(ok)
                checkedBanner = if (ok) {
                    CheckedBanner.Correct("Všechny dvojice správně!", exercise.explanationCs, exercise.grammarRefId)
                } else {
                    CheckedBanner.Wrong(
                        expected = "Spojit všechny dvojice napoprvé bez chyby",
                        explanationCs = exercise.explanationCs,
                        grammarRefId = exercise.grammarRefId
                    )
                }
            }

            ExerciseType.READING_COMPREHENSION -> {
                val ok = if (exercise.subMode == ReadingSubMode.CLOZE_BANK) {
                    clozeSlotKeys.all { key ->
                        selectedClozeSlots[key] == exercise.correctAnswersBySlot[key]
                    }
                } else {
                    exercise.questions.all { q ->
                        selectedReadingQuestions[q.id] == q.correctOptionIndex
                    }
                }
                recordOutcomeForCurrent(ok)
                val expectedSummary = if (exercise.subMode == ReadingSubMode.CLOZE_BANK) {
                    clozeSlotKeys.joinToString(", ") { k -> "$k=${exercise.correctAnswersBySlot[k]}" }
                } else {
                    exercise.questions.joinToString(" | ") { q -> q.options.getOrElse(q.correctOptionIndex) { "" } }
                }
                checkedBanner = if (ok) {
                    CheckedBanner.Correct("Skvělé porozumění textu!", exercise.explanationCs, exercise.grammarRefId)
                } else {
                    CheckedBanner.Wrong(expectedSummary, exercise.explanationCs, exercise.grammarRefId)
                }
            }

            ExerciseType.SENTENCE_ORDER -> {
                val ok = orderedSentenceIndices.toList() == exercise.correctOrderIndices
                recordOutcomeForCurrent(ok)
                val expectedOrderText = exercise.correctOrderIndices.joinToString("\n") { idx ->
                    exercise.scrambledSentences.getOrElse(idx) { "" }
                }
                checkedBanner = if (ok) {
                    CheckedBanner.Correct("Pořadí vět je přesné!", exercise.explanationCs, exercise.grammarRefId)
                } else {
                    CheckedBanner.Wrong(expectedOrderText, exercise.explanationCs, exercise.grammarRefId)
                }
            }

            ExerciseType.SPEAKING -> Unit
        }
    }

    fun advanceOrFinish() {
        if (mode.enforceLives && lives <= 0) {
            failedByLives = true
            return
        }
        if (currentIndex + 1 < queue.size) {
            currentIndex++
        } else if (!inRepairPhase && repairQueue.isNotEmpty()) {
            inRepairPhase = true
            queue.addAll(repairQueue)
            repairQueue.clear()
            currentIndex++
        } else {
            val total = totalGradedOriginal.coerceAtLeast(1)
            val accuracy = ((correctGradedCount * 100f) / total).toInt().coerceIn(0, 100)
            val passedTestOut = mode is SessionMode.TestOut && lives > 0 && accuracy >= 75
            val cleanBonus = !lostAnyLife && totalGradedOriginal > 0 && mode !is SessionMode.MistakeReview
            val baseXp = when (mode) {
                is SessionMode.Subchapter -> mode.effectiveXpReward
                is SessionMode.Maintenance -> ProgressionRules.MAINTENANCE_XP
                is SessionMode.TestOut -> if (passedTestOut) ProgressionRules.TEST_OUT_XP else 10
                is SessionMode.MistakeReview -> ProgressionRules.SHORT_DRILL_XP
            }
            val totalXp = baseXp + if (cleanBonus) ProgressionRules.CLEAN_ASCENT_BONUS_XP else 0
            finishedOutcome = SessionOutcome(
                mode = mode,
                totalCount = total,
                correctCount = correctGradedCount.coerceAtMost(total),
                xpEarned = totalXp,
                accuracyPercent = accuracy,
                passedTestOut = passedTestOut,
                cleanAscentBonus = cleanBonus
            )
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (inRepairPhase) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "Oprava chyb",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (currentIndex + 1).toFloat() / queue.size.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = requestAbort) {
                        Icon(Icons.Filled.Close, contentDescription = "Ukončit")
                    }
                },
                actions = {
                    if (mode.enforceLives) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            repeat(3) { idx ->
                                val intact = idx < lives
                                Icon(
                                    imageVector = if (intact) Icons.Filled.Link else Icons.Filled.LinkOff,
                                    contentDescription = "Karabinka",
                                    tint = if (intact) Color(0xFF0284C7) else MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            feedbackDialogRequest = FeedbackDialogRequest(
                                reportType = "bug",
                                exerciseId = exercise.id,
                                prompt = exercise.promptCs,
                                expectedAnswers = exercise.acceptableAnswers,
                                userInput = typedText.text.takeIf { it.isNotBlank() }
                            )
                        }
                    ) {
                        Icon(Icons.Filled.BugReport, contentDescription = "Nahlásit chybu")
                    }
                    Text(
                        text = "${currentIndex + 1}/${queue.size}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = exerciseTypeLabel(exercise),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    if (!mode.allowTapTranslate && !exercise.isIntroStep) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "Bez překladu slovíček",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else if (mode.allowTapTranslate && !exercise.isIntroStep) {
                        Text(
                            text = "Klepni na německé slovo pro překlad",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val headingText = exercise.titleCs ?: exercise.promptCs
                if (headingText.isNotBlank()) {
                    Text(
                        text = headingText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!exercise.promptDe.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ClickableGermanText(
                            text = exercise.promptDe,
                            enabled = mode.allowTapTranslate,
                            newWordIds = exercise.newWordIds,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                val isLocked = checkedBanner != null
                when (exercise.type) {
                    ExerciseType.VOCAB_INTRO -> {
                        VocabIntroBody(
                            exercise = exercise,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            onSpeak = onSpeak,
                            warmupSelectedIndex = warmupSelectedIndex,
                            warmupChecked = warmupChecked,
                            onSelectWarmupOption = {
                                warmupSelectedIndex = it
                                warmupChecked = true
                            }
                        )
                    }

                    ExerciseType.GRAMMAR_INTRO -> {
                        GrammarIntroBody(
                            exercise = exercise,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            warmupSelectedIndex = warmupSelectedIndex,
                            warmupChecked = warmupChecked,
                            onSelectWarmupOption = {
                                warmupSelectedIndex = it
                                warmupChecked = true
                            }
                        )
                    }

                    ExerciseType.MULTIPLE_CHOICE -> {
                        MultipleChoiceBody(
                            options = exercise.options,
                            selectedIndex = selectedOption,
                            locked = isLocked,
                            correctIndex = exercise.correctOptionIndex,
                            onSelect = { selectedOption = it }
                        )
                    }

                    ExerciseType.FILL_IN_BLANK -> {
                        FillInBlankBody(
                            before = exercise.sentenceBeforeBlank.orEmpty(),
                            after = exercise.sentenceAfterBlank.orEmpty(),
                            hintCs = exercise.blankHintCs,
                            newWordIds = exercise.newWordIds,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            value = typedText,
                            locked = isLocked,
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText = insertAtCursor(typedText, ch) }
                        )
                    }

                    ExerciseType.TILE_BUILDER -> {
                        TileBuilderBody(
                            allTiles = exercise.tiles,
                            shuffledTiles = shuffledTiles,
                            selectedIndices = selectedTileIndices,
                            locked = isLocked,
                            onAddTile = { origIdx -> selectedTileIndices.add(origIdx) },
                            onRemoveAt = { pos -> selectedTileIndices.removeAt(pos) }
                        )
                    }

                    ExerciseType.TRANSLATION -> {
                        val showGermanBar = exercise.direction != TranslationDirection.DE_TO_CS
                        val sourceDe = if (exercise.direction == TranslationDirection.DE_TO_CS) {
                            exercise.sourceText
                        } else null
                        TranslationBody(
                            sourceDeText = sourceDe,
                            newWordIds = exercise.newWordIds,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            value = typedText,
                            showGermanBar = showGermanBar,
                            locked = isLocked,
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText = insertAtCursor(typedText, ch) }
                        )
                    }

                    ExerciseType.MATCHING_PAIRS -> {
                        MatchingPairsBody(
                            exercise = exercise,
                            shuffledRight = shuffledRightPairs,
                            matchedIds = matchedPairIds,
                            selectedLeftId = selectedLeftId,
                            errorFlash = matchingErrorFlash,
                            locked = isLocked,
                            onSelectLeft = { id ->
                                matchingErrorFlash = null
                                selectedLeftId = if (selectedLeftId == id) null else id
                            },
                            onSelectRight = { rightId ->
                                val leftId = selectedLeftId ?: return@MatchingPairsBody
                                if (leftId == rightId) {
                                    matchedPairIds.add(leftId)
                                    selectedLeftId = null
                                    matchingErrorFlash = null
                                    FeedbackEffects.playAnswerFeedback(view, true, soundEnabled, hapticsEnabled)
                                } else {
                                    matchingHadMistake = true
                                    matchingErrorFlash = "Dvojice k sobě nepatří, zkus jinou."
                                    selectedLeftId = null
                                    FeedbackEffects.playAnswerFeedback(view, false, soundEnabled, hapticsEnabled)
                                }
                            }
                        )
                    }

                    ExerciseType.LISTENING -> {
                        ListeningBody(
                            exercise = exercise,
                            selectedOption = selectedOption,
                            typedText = typedText,
                            locked = isLocked,
                            onSpeak = onSpeak,
                            onSelectOption = { selectedOption = it },
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText = insertAtCursor(typedText, ch) }
                        )
                    }

                    ExerciseType.READING_COMPREHENSION -> {
                        ReadingComprehensionBody(
                            exercise = exercise,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            selectedQuestionOptions = selectedReadingQuestions,
                            selectedClozeSlots = selectedClozeSlots,
                            locked = isLocked,
                            onSelectQuestionOption = { qId, optIdx -> selectedReadingQuestions[qId] = optIdx },
                            onAssignClozeSlot = { slot, word ->
                                if (word == null) selectedClozeSlots.remove(slot)
                                else selectedClozeSlots[slot] = word
                            }
                        )
                    }

                    ExerciseType.SENTENCE_ORDER -> {
                        SentenceOrderBody(
                            exercise = exercise,
                            currentOrder = orderedSentenceIndices,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            locked = isLocked,
                            onMoveUp = { pos ->
                                if (pos > 0) {
                                    val tmp = orderedSentenceIndices[pos - 1]
                                    orderedSentenceIndices[pos - 1] = orderedSentenceIndices[pos]
                                    orderedSentenceIndices[pos] = tmp
                                }
                            },
                            onMoveDown = { pos ->
                                if (pos < orderedSentenceIndices.lastIndex) {
                                    val tmp = orderedSentenceIndices[pos + 1]
                                    orderedSentenceIndices[pos + 1] = orderedSentenceIndices[pos]
                                    orderedSentenceIndices[pos] = tmp
                                }
                            }
                        )
                    }

                    ExerciseType.TENSE_TRANSFORM -> {
                        TenseTransformBody(
                            exercise = exercise,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            value = typedText,
                            locked = isLocked,
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText = insertAtCursor(typedText, ch) }
                        )
                    }

                    ExerciseType.SPEAKING -> {
                        SpeakingBody(
                            exercise = exercise,
                            allowTapTranslate = mode.allowTapTranslate,
                            lookupWord = lookupWord,
                            onWordClick = { tok, entry -> lexiconPopup = tok to entry },
                            onSpeak = onSpeak,
                            lastRecognizedText = speakingLastRecognized,
                            failedAttempts = speakingFailedAttempts,
                            retryHint = speakingRetryHint,
                            locked = isLocked,
                            onSpeechHypotheses = { matches -> evaluateSpeakingAttempt(matches) },
                            onSpeechRecognitionFailed = { msg -> handleSpeakingRecognitionFailure(msg) },
                            onSkipSpeaking = {
                                speakingRetryHint = null
                                speakingFailedAttempts = 0
                                speakingLastRecognized = null
                                advanceOrFinish()
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                checkedBanner?.let { banner ->
                    FeedbackBanner(
                        banner = banner,
                        hasWorkerConfigured = hasWorkerConfigured,
                        judgingInProgress = judgingInProgress,
                        disputeInfoMessage = disputeInfoMessage,
                        disputeExpanded = disputeExpanded,
                        showManualOverrideButton = showManualOverrideButton,
                        onExpandDispute = { disputeExpanded = true },
                        onOpenGrammar = onOpenGrammar,
                        onDisputeWithAi = {
                            val wrongBanner = banner as? CheckedBanner.Wrong ?: return@FeedbackBanner
                            val userText = wrongBanner.userInputForDispute ?: return@FeedbackBanner
                            judgingInProgress = true
                            disputeInfoMessage = null
                            scope.launch {
                                val verdict = onJudgeAnswer(
                                    AnswerJudgeRequest(
                                        exerciseId = exercise.id,
                                        promptCs = exercise.promptCs,
                                        sourceText = exercise.sourceText ?: exercise.sourceDe,
                                        expectedAnswers = exercise.acceptableAnswers + getExtraAnswers(exercise.id),
                                        userInput = userText,
                                        direction = exercise.direction?.name,
                                        strictUmlauts = mode.strictUmlauts
                                    )
                                )
                                judgingInProgress = false
                                when (verdict) {
                                    is AnswerJudgeVerdict.Approved -> {
                                        lastJudgeVerdictString = "approved: ${verdict.reasonCs}"
                                        applyOverriddenSuccess("AI rozhodčí uznal odpověď!", isManual = false)
                                    }
                                    is AnswerJudgeVerdict.Rejected -> {
                                        lastJudgeVerdictString = "rejected: ${verdict.reasonCs}"
                                        disputeInfoMessage = verdict.reasonCs
                                        showManualOverrideButton = false
                                    }
                                    is AnswerJudgeVerdict.Unavailable -> {
                                        lastJudgeVerdictString = "unavailable"
                                        disputeInfoMessage = verdict.reasonCs
                                        showManualOverrideButton = true
                                    }
                                }
                            }
                        },
                        onForceManualAccept = {
                            showForceAcceptConfirm = true
                        },
                        onReportProblem = {
                            feedbackDialogRequest = FeedbackDialogRequest(
                                reportType = if (exercise.isOpenTypedExercise) "answer-report" else "bug",
                                exerciseId = exercise.id,
                                prompt = exercise.promptCs,
                                expectedAnswers = exercise.acceptableAnswers + getExtraAnswers(exercise.id),
                                userInput = typedText.text.takeIf { it.isNotBlank() },
                                aiJudgeVerdict = lastJudgeVerdictString,
                                manualOverrideUsed = manualOverrideUsed
                            )
                        }
                    )
                }

                if (checkedBanner == null) {
                    if (exercise.type != ExerciseType.SPEAKING) {
                        Button(
                            onClick = ::evaluateCurrent,
                            enabled = canSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                if (exercise.isIntroStep) "Rozumím · Pokračovat" else "Zkontrolovat"
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = ::advanceOrFinish,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            when {
                                mode.enforceLives && lives <= 0 -> "Zobrazit výsledek (0 karabinek)"
                                currentIndex + 1 < queue.size || (!inRepairPhase && repairQueue.isNotEmpty()) -> "Pokračovat"
                                else -> "Dokončit"
                            }
                        )
                    }
                }
            }
        }
    }

    lexiconPopup?.let { (token, entry) ->
        LexiconLookupSheet(
            tappedToken = token,
            entry = entry,
            highestReachedLesson = highestReachedLesson,
            onSpeak = onSpeak,
            onDismiss = { lexiconPopup = null }
        )
    }

    feedbackDialogRequest?.let { req ->
        FeedbackDialog(
            initialReportType = req.reportType,
            lessonId = currentItem.lessonId,
            subchapterId = currentItem.subchapterId,
            tier = (mode as? SessionMode.Subchapter)?.tier?.name,
            exerciseId = req.exerciseId,
            prompt = req.prompt,
            expectedAnswers = req.expectedAnswers,
            userInput = req.userInput,
            aiJudgeVerdict = req.aiJudgeVerdict,
            manualOverrideUsed = req.manualOverrideUsed,
            onSubmit = { type, popis, payload, errLog ->
                onSubmitFeedback(type, popis, payload, errLog)
                feedbackDialogRequest = null
            },
            onDismiss = { feedbackDialogRequest = null }
        )
    }

    if (showForceAcceptConfirm) {
        val expectedText = (checkedBanner as? CheckedBanner.Wrong)?.expected.orEmpty()
        CountdownConfirmDialog(
            title = "Jsi si opravdu jistý?",
            message = "Opravdu jsi přesvědčený, že je tvoje odpověď gramaticky i významově správná?\n\n" +
                "Tvoje odpověď: „${typedText.text.trim()}“\n" +
                "Očekávaná odpověď: „$expectedText“\n\n" +
                "Po potvrzení se ti vrátí karabinka a případ se automaticky odešle ke kontrole.",
            confirmLabel = "Ano, uznat silou",
            dismissLabel = "Nechat jako chybu",
            countdownSeconds = 5,
            onConfirm = {
                showForceAcceptConfirm = false
                applyOverriddenSuccess("Odpověď uznána silou a nahlášena", isManual = true)
            },
            onDismiss = { showForceAcceptConfirm = false }
        )
    }

    if (showAbortConfirm) {
        CountdownConfirmDialog(
            title = "Ukončit rozpracovaný průchod?",
            message = "Pokud průchod teď ukončíš, ztratíš veškerý postup v tomto cvičení a budeš muset začít znovu od začátku.",
            confirmLabel = "Ukončit a ztratit postup",
            dismissLabel = "Pokračovat ve cvičení",
            countdownSeconds = 5,
            isDestructive = true,
            onConfirm = {
                showAbortConfirm = false
                onAbort()
            },
            onDismiss = { showAbortConfirm = false }
        )
    }
}

private data class FeedbackDialogRequest(
    val reportType: String,
    val exerciseId: String?,
    val prompt: String?,
    val expectedAnswers: List<String>,
    val userInput: String?,
    val aiJudgeVerdict: String? = null,
    val manualOverrideUsed: Boolean = false
)

@Composable
private fun FeedbackBanner(
    banner: CheckedBanner,
    hasWorkerConfigured: Boolean,
    judgingInProgress: Boolean,
    disputeInfoMessage: String?,
    disputeExpanded: Boolean,
    showManualOverrideButton: Boolean,
    onExpandDispute: () -> Unit,
    onOpenGrammar: (String) -> Unit,
    onDisputeWithAi: () -> Unit,
    onForceManualAccept: () -> Unit,
    onReportProblem: () -> Unit
) {
    val bgColor = when (banner) {
        is CheckedBanner.Correct -> MaterialTheme.colorScheme.primaryContainer
        is CheckedBanner.Almost -> AlmostCorrectBgLight
        is CheckedBanner.Wrong -> MaterialTheme.colorScheme.errorContainer
    }
    val icon = when (banner) {
        is CheckedBanner.Correct -> Icons.Filled.CheckCircle
        is CheckedBanner.Almost -> Icons.Filled.Info
        is CheckedBanner.Wrong -> Icons.Filled.Error
    }
    val title = when (banner) {
        is CheckedBanner.Correct -> banner.message
        is CheckedBanner.Almost -> "Skoro správně! (karabinka zachována)"
        is CheckedBanner.Wrong -> "Chyba"
    }
    val explanation = when (banner) {
        is CheckedBanner.Correct -> banner.explanationCs
        is CheckedBanner.Almost -> "${banner.hintCs}\nSprávně: ${banner.expected}\n${banner.explanationCs}"
        is CheckedBanner.Wrong -> "Správná odpověď:\n${banner.expected}\n${banner.explanationCs}"
    }
    val grammarId = when (banner) {
        is CheckedBanner.Correct -> banner.grammarRefId
        is CheckedBanner.Almost -> banner.grammarRefId
        is CheckedBanner.Wrong -> banner.grammarRefId
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodySmall
            )

            if (banner is CheckedBanner.Wrong && banner.canDisputeAnswer) {
                if (!disputeExpanded && !judgingInProgress) {
                    TextButton(
                        onClick = onExpandDispute,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Nesouhlasím s vyhodnocením")
                    }
                } else if (judgingInProgress) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Ověřuji odpověď…", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    disputeInfoMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!hasWorkerConfigured || showManualOverrideButton) {
                        OutlinedButton(
                            onClick = onForceManualAccept,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Uznat odpověď silou (vrátí karabinku)")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDisputeWithAi,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Moje odpověď měla být uznána")
                        }
                    }
                }
            }

            if (banner is CheckedBanner.Wrong) {
                TextButton(
                    onClick = onReportProblem,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("Nahlásit chybu v úloze")
                }
            }

            if (banner is CheckedBanner.Correct && banner.canReportAcceptedOverride) {
                TextButton(
                    onClick = onReportProblem,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("Nahlásit tuto variantu")
                }
            }

            if (grammarId != null) {
                TextButton(
                    onClick = { onOpenGrammar(grammarId) },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Otevřít gramatické pravidlo")
                }
            }
        }
    }
}

@Composable
private fun FailedLivesScreen(
    modeTitle: String,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.LinkOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Došly karabinky!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "V průchodu „$modeTitle“ jsi ztratil všechny 3 karabinky. Zkus průchod znovu — bez čekání.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Zkusit průchod znovu")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Zpět na horu")
            }
        }
    }
}

@Composable
private fun SessionSummaryScreen(
    outcome: SessionOutcome,
    onDone: () -> Unit
) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = when {
                    outcome.mode is SessionMode.TestOut && outcome.passedTestOut ->
                        "Lekce přeskočena na Bronz!"
                    outcome.mode is SessionMode.TestOut ->
                        "Test zatím neprošel (potřeba alespoň 75 %)"
                    outcome.mode is SessionMode.Maintenance ->
                        "Zlatý stan úspěšně obnoven!"
                    else -> "Výstup dokončen!"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = buildString {
                    append("Správně napoprvé: ${outcome.correctCount} z ${outcome.totalCount} (${outcome.accuracyPercent} %)\n")
                    append("Získáno: +${outcome.xpEarned} XP")
                    if (outcome.cleanAscentBonus) {
                        append("\n(včetně +10 XP za čistý výstup bez ztráty karabinky)")
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Zpět na horu")
            }
        }
    }
}

private fun exerciseTypeLabel(exercise: Exercise): String = when (exercise.type) {
    ExerciseType.VOCAB_INTRO -> "Úvodní slovíčka (bez karabinky)"
    ExerciseType.GRAMMAR_INTRO -> "Gramatický vzor (bez karabinky)"
    ExerciseType.MULTIPLE_CHOICE -> "Výběr z možností"
    ExerciseType.FILL_IN_BLANK -> "Doplň do věty"
    ExerciseType.TILE_BUILDER -> "Sestav větu"
    ExerciseType.TRANSLATION -> when (exercise.direction) {
        TranslationDirection.DE_TO_CS -> "Překlad DE → CZ"
        TranslationDirection.CS_TO_DE, null -> "Překlad CZ → DE"
    }
    ExerciseType.MATCHING_PAIRS -> "Spoj dvojice"
    ExerciseType.LISTENING -> "Poslech (TTS)"
    ExerciseType.READING_COMPREHENSION -> "Čtení s porozuměním"
    ExerciseType.SENTENCE_ORDER -> "Seřaď věty"
    ExerciseType.TENSE_TRANSFORM -> "Převod věty / času"
    ExerciseType.SPEAKING -> "Mluvení (němčina)"
}
