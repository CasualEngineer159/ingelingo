package cz.ingelingo.app.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.content.ExerciseWithContext
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.model.TranslationDirection
import cz.ingelingo.app.domain.AnswerEvaluator
import cz.ingelingo.app.domain.EvaluationResult
import cz.ingelingo.app.domain.FeedbackEffects
import cz.ingelingo.app.ui.theme.AlmostCorrectBgDark
import cz.ingelingo.app.ui.theme.AlmostCorrectBgLight
import java.util.Random

sealed interface SessionMode {
    val title: String
    val items: List<ExerciseWithContext>

    data class Subchapter(
        val lesson: LessonContent,
        val subchapter: SubchapterContent,
        val pass: SubchapterPass
    ) : SessionMode {
        override val title: String =
            "L${lesson.number}${subchapter.code} · Průchod ${pass.passNumber}/${subchapter.passes.size}"
        override val items: List<ExerciseWithContext> = pass.exercises.map {
            ExerciseWithContext(
                lessonId = lesson.id,
                lessonNumber = lesson.number,
                subchapterId = subchapter.id,
                subchapterCode = subchapter.code,
                exercise = it
            )
        }
    }

    data class TestOut(
        val lesson: LessonContent,
        override val items: List<ExerciseWithContext>
    ) : SessionMode {
        override val title: String = "Rozřazovací test · Lekce ${lesson.number}"
    }

    data class MistakeReview(
        override val items: List<ExerciseWithContext>
    ) : SessionMode {
        override val title: String = "Opakování chyb"
    }
}

data class SessionOutcome(
    val mode: SessionMode,
    val totalCount: Int,
    val correctCount: Int,
    val xpEarned: Int,
    val accuracyPercent: Int,
    val passedTestOut: Boolean
)

private sealed interface CheckedBanner {
    data class Correct(val message: String, val explanationCs: String, val grammarRefId: String?) : CheckedBanner
    data class Almost(val expected: String, val hintCs: String, val explanationCs: String, val grammarRefId: String?) : CheckedBanner
    data class Wrong(val expected: String, val explanationCs: String, val grammarRefId: String?) : CheckedBanner
}

/** Full-screen interactive exercise session supporting all 5 MVP exercise types. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    mode: SessionMode,
    themeMode: ThemeMode,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    onExerciseMistake: (ExerciseWithContext) -> Unit,
    onMistakeReviewResult: (String, Boolean) -> Unit,
    onOpenGrammar: (String) -> Unit,
    onFinish: (SessionOutcome) -> Unit,
    onAbort: () -> Unit
) {
    val items = mode.items
    if (items.isEmpty()) {
        onAbort()
        return
    }

    val view = LocalView.current
    var currentIndex by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var finishedOutcome by remember { mutableStateOf<SessionOutcome?>(null) }

    val currentItem = items[currentIndex]
    val exercise = currentItem.exercise

    var selectedOption by remember(currentIndex) { mutableStateOf<Int?>(null) }
    var typedText by remember(currentIndex) { mutableStateOf("") }
    val selectedTileIndices = remember(currentIndex) { mutableStateListOf<Int>() }

    // Matching pairs state
    val matchedPairIds = remember(currentIndex) { mutableStateListOf<String>() }
    var selectedLeftId by remember(currentIndex) { mutableStateOf<String?>(null) }
    var matchingErrorFlash by remember(currentIndex) { mutableStateOf<String?>(null) }
    var matchingHadMistake by remember(currentIndex) { mutableStateOf(false) }

    var checkedBanner by remember(currentIndex) { mutableStateOf<CheckedBanner?>(null) }

    val outcome = finishedOutcome
    if (outcome != null) {
        SessionSummaryScreen(
            outcome = outcome,
            onDone = { onFinish(outcome) }
        )
        return
    }

    val shuffledTiles = remember(exercise.id) {
        exercise.tiles.mapIndexed { idx, text -> idx to text }
            .shuffled(Random(exercise.id.hashCode().toLong()))
    }
    val shuffledRightPairs = remember(exercise.id) {
        exercise.pairs.shuffled(Random(exercise.id.hashCode().toLong() + 31L))
    }

    val canSubmit = when (exercise.type) {
        ExerciseType.MULTIPLE_CHOICE -> selectedOption != null
        ExerciseType.FILL_IN_BLANK -> typedText.isNotBlank()
        ExerciseType.TILE_BUILDER -> selectedTileIndices.isNotEmpty()
        ExerciseType.TRANSLATION -> typedText.isNotBlank()
        ExerciseType.MATCHING_PAIRS -> matchedPairIds.size == exercise.pairs.size
    }

    fun recordOutcomeForCurrent(isCorrect: Boolean) {
        if (isCorrect) {
            correctCount++
        } else {
            onExerciseMistake(currentItem)
        }
        if (mode is SessionMode.MistakeReview) {
            onMistakeReviewResult(exercise.id, isCorrect)
        }
        FeedbackEffects.playAnswerFeedback(
            view = view,
            isCorrect = isCorrect,
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled
        )
    }

    fun evaluateCurrent() {
        when (exercise.type) {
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
            ExerciseType.TRANSLATION -> {
                when (val result = AnswerEvaluator.evaluate(typedText, exercise.acceptableAnswers)) {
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
                        checkedBanner = CheckedBanner.Wrong(
                            expected = result.expectedAnswer,
                            explanationCs = exercise.explanationCs,
                            grammarRefId = exercise.grammarRefId
                        )
                    }
                }
            }

            ExerciseType.TILE_BUILDER -> {
                val built = selectedTileIndices.mapNotNull { origIdx ->
                    exercise.tiles.getOrNull(origIdx)
                }.joinToString(" ")
                when (val result = AnswerEvaluator.evaluate(built, exercise.acceptableAnswers)) {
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
                        checkedBanner = CheckedBanner.Wrong(
                            expected = result.expectedAnswer,
                            explanationCs = exercise.explanationCs,
                            grammarRefId = exercise.grammarRefId
                        )
                    }
                }
            }

            ExerciseType.MATCHING_PAIRS -> {
                val ok = !matchingHadMistake
                recordOutcomeForCurrent(ok)
                checkedBanner = if (ok) {
                    CheckedBanner.Correct("Všechny dvojice správně!", exercise.explanationCs, exercise.grammarRefId)
                } else {
                    CheckedBanner.Almost(
                        expected = "Všechny dvojice spojeny",
                        hintCs = "Během spojování došlo k chybě — úloha se zařadila k opakování.",
                        explanationCs = exercise.explanationCs,
                        grammarRefId = exercise.grammarRefId
                    )
                }
            }
        }
    }

    fun advanceOrFinish() {
        if (currentIndex + 1 < items.size) {
            currentIndex++
        } else {
            val total = items.size
            val accuracy = ((correctCount * 100f) / total).toInt().coerceIn(0, 100)
            val passedTestOut = mode is SessionMode.TestOut && accuracy >= 80
            val xp = when (mode) {
                is SessionMode.Subchapter -> {
                    val base = mode.pass.xpReward
                    if (accuracy >= 80) base else (base / 2).coerceAtLeast(10)
                }
                is SessionMode.TestOut -> if (passedTestOut) 40 else 10
                is SessionMode.MistakeReview -> (correctCount * 5).coerceAtLeast(5)
            }
            finishedOutcome = SessionOutcome(
                mode = mode,
                totalCount = total,
                correctCount = correctCount,
                xpEarned = xp,
                accuracyPercent = accuracy,
                passedTestOut = passedTestOut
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
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (currentIndex + 1).toFloat() / items.size.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onAbort) {
                        Icon(Icons.Filled.Close, contentDescription = "Ukončit")
                    }
                },
                actions = {
                    Text(
                        text = "${currentIndex + 1}/${items.size}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(end = 12.dp)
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
                Text(
                    text = exerciseTypeLabel(exercise),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = exercise.promptCs,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )

                val isLocked = checkedBanner != null
                when (exercise.type) {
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
                            value = typedText,
                            locked = isLocked,
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText += ch }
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
                        val showGermanBar = exercise.direction == TranslationDirection.CS_TO_DE
                        TranslationBody(
                            value = typedText,
                            showGermanBar = showGermanBar,
                            locked = isLocked,
                            onValueChange = { typedText = it },
                            onInsertChar = { ch -> typedText += ch }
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
                                    FeedbackEffects.playAnswerFeedback(
                                        view = view,
                                        isCorrect = true,
                                        soundEnabled = soundEnabled,
                                        hapticsEnabled = hapticsEnabled
                                    )
                                } else {
                                    matchingHadMistake = true
                                    matchingErrorFlash = "Dvojice k sobě nepatří, zkus jinou."
                                    selectedLeftId = null
                                    FeedbackEffects.playAnswerFeedback(
                                        view = view,
                                        isCorrect = false,
                                        soundEnabled = soundEnabled,
                                        hapticsEnabled = hapticsEnabled
                                    )
                                }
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
                        themeMode = themeMode,
                        onOpenGrammar = onOpenGrammar
                    )
                }

                if (checkedBanner == null) {
                    Button(
                        onClick = ::evaluateCurrent,
                        enabled = canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Zkontrolovat")
                    }
                } else {
                    Button(
                        onClick = ::advanceOrFinish,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            if (currentIndex + 1 < items.size) "Pokračovat" else "Dokončit"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultipleChoiceBody(
    options: List<String>,
    selectedIndex: Int?,
    locked: Boolean,
    correctIndex: Int?,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { index, option ->
            val isSelected = selectedIndex == index
            val border = when {
                locked && index == correctIndex ->
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                locked && isSelected && index != correctIndex ->
                    BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                isSelected ->
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                else ->
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            }
            OutlinedCard(
                onClick = { if (!locked) onSelect(index) },
                border = border,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FillInBlankBody(
    before: String,
    after: String,
    hintCs: String?,
    value: String,
    locked: Boolean,
    onValueChange: (String) -> Unit,
    onInsertChar: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        val displayBlank = value.ifBlank { "_____" }
        Text(
            text = "$before[$displayBlank]$after",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp)
        )
    }

    OutlinedTextField(
        value = value,
        onValueChange = { if (!locked) onValueChange(it) },
        enabled = !locked,
        singleLine = true,
        label = { Text(hintCs ?: "Doplň chybějící tvar") },
        modifier = Modifier.fillMaxWidth()
    )

    if (!locked) {
        GermanCharacterBar(onInsertChar = onInsertChar)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileBuilderBody(
    allTiles: List<String>,
    shuffledTiles: List<Pair<Int, String>>,
    selectedIndices: List<Int>,
    locked: Boolean,
    onAddTile: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        if (selectedIndices.isEmpty()) {
            BoxCenteredHint("Klepnutím na dlaždice níže sestav větu…")
        } else {
            FlowRow(
                modifier = Modifier
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectedIndices.forEachIndexed { pos, origIdx ->
                    val word = allTiles.getOrElse(origIdx) { "" }
                    SuggestionChip(
                        onClick = { if (!locked) onRemoveAt(pos) },
                        label = { Text(word) }
                    )
                }
            }
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        shuffledTiles.forEach { (origIdx, word) ->
            val used = selectedIndices.contains(origIdx)
            OutlinedButton(
                onClick = { if (!locked && !used) onAddTile(origIdx) },
                enabled = !locked && !used
            ) {
                Text(if (used) "·" else word)
            }
        }
    }
}

@Composable
private fun TranslationBody(
    value: String,
    showGermanBar: Boolean,
    locked: Boolean,
    onValueChange: (String) -> Unit,
    onInsertChar: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (!locked) onValueChange(it) },
        enabled = !locked,
        minLines = 2,
        maxLines = 4,
        label = { Text("Napiš překlad") },
        modifier = Modifier.fillMaxWidth()
    )

    if (!locked && showGermanBar) {
        GermanCharacterBar(onInsertChar = onInsertChar)
    }
}

@Composable
private fun MatchingPairsBody(
    exercise: Exercise,
    shuffledRight: List<cz.ingelingo.app.data.model.MatchingPair>,
    matchedIds: List<String>,
    selectedLeftId: String?,
    errorFlash: String?,
    locked: Boolean,
    onSelectLeft: (String) -> Unit,
    onSelectRight: (String) -> Unit
) {
    if (errorFlash != null) {
        Text(
            text = errorFlash,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            exercise.pairs.forEach { pair ->
                val isMatched = matchedIds.contains(pair.id)
                val isSelected = selectedLeftId == pair.id
                OutlinedCard(
                    onClick = { if (!locked && !isMatched) onSelectLeft(pair.id) },
                    border = when {
                        isMatched -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
                        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    },
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = if (isMatched) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pair.left,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shuffledRight.forEach { pair ->
                val isMatched = matchedIds.contains(pair.id)
                OutlinedCard(
                    onClick = { if (!locked && !isMatched) onSelectRight(pair.id) },
                    border = if (isMatched) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    },
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = if (isMatched) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pair.right,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GermanCharacterBar(onInsertChar: (String) -> Unit) {
    val chars = listOf("ä", "ö", "ü", "ß", "Ä", "Ö", "Ü")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        chars.forEach { ch ->
            OutlinedButton(
                onClick = { onInsertChar(ch) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Text(ch, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FeedbackBanner(
    banner: CheckedBanner,
    themeMode: ThemeMode,
    onOpenGrammar: (String) -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val bgColor = when (banner) {
        is CheckedBanner.Correct -> MaterialTheme.colorScheme.primaryContainer
        is CheckedBanner.Almost -> if (isDark) AlmostCorrectBgDark else AlmostCorrectBgLight
        is CheckedBanner.Wrong -> MaterialTheme.colorScheme.errorContainer
    }
    val icon = when (banner) {
        is CheckedBanner.Correct -> Icons.Filled.CheckCircle
        is CheckedBanner.Almost -> Icons.Filled.Info
        is CheckedBanner.Wrong -> Icons.Filled.Error
    }
    val title = when (banner) {
        is CheckedBanner.Correct -> banner.message
        is CheckedBanner.Almost -> "Skoro správně!"
        is CheckedBanner.Wrong -> "Chyba"
    }
    val explanation = when (banner) {
        is CheckedBanner.Correct -> banner.explanationCs
        is CheckedBanner.Almost -> "${banner.hintCs}\nSprávně: ${banner.expected}\n${banner.explanationCs}"
        is CheckedBanner.Wrong -> "Správná odpověď: ${banner.expected}\n${banner.explanationCs}"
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
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodySmall
            )
            if (grammarId != null) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { onOpenGrammar(grammarId) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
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
                        "Lekce úspěšně přeskočena!"
                    outcome.mode is SessionMode.TestOut ->
                        "Test zatím neprošel (potřeba alespoň 80 %)"
                    else -> "Skvělá práce!"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Správně: ${outcome.correctCount} z ${outcome.totalCount} (${outcome.accuracyPercent} %)\nZískáno: +${outcome.xpEarned} XP",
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
                Text("Zpět na přehled")
            }
        }
    }
}

@Composable
private fun BoxCenteredHint(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun exerciseTypeLabel(exercise: Exercise): String = when (exercise.type) {
    ExerciseType.MULTIPLE_CHOICE -> "Výběr z možností"
    ExerciseType.FILL_IN_BLANK -> "Doplň do věty"
    ExerciseType.TILE_BUILDER -> "Sestav větu"
    ExerciseType.TRANSLATION -> when (exercise.direction) {
        TranslationDirection.DE_TO_CS -> "Překlad DE → CZ"
        TranslationDirection.CS_TO_DE, null -> "Překlad CZ → DE"
    }
    ExerciseType.MATCHING_PAIRS -> "Spoj dvojice"
}
