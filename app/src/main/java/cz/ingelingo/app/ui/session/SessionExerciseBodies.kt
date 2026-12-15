package cz.ingelingo.app.ui.session

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.LexiconEntry
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.MatchingPair
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.domain.AnswerEvaluator
import cz.ingelingo.app.ui.common.ClickableGermanText

private sealed interface VocabMicFeedback {
    data class Matched(val recognized: String) : VocabMicFeedback
    data class Retry(val recognized: String) : VocabMicFeedback
    data class Info(val message: String) : VocabMicFeedback
}

@Composable
internal fun VocabIntroBody(
    exercise: Exercise,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    onSpeak: (String, Float) -> Unit,
    warmupSelectedIndex: Int?,
    warmupChecked: Boolean,
    onSelectWarmupOption: (Int) -> Unit
) {
    val context = LocalContext.current
    var listeningCardIndex by remember(exercise.id) { mutableStateOf<Int?>(null) }
    var pendingCardIndex by remember(exercise.id) { mutableStateOf<Int?>(null) }
    val cardFeedback = remember(exercise.id) { mutableStateMapOf<Int, VocabMicFeedback>() }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(recognizer) {
        onDispose { recognizer?.destroy() }
    }

    fun startCardSpeech(idx: Int) {
        val card = exercise.vocabCards.getOrNull(idx) ?: return
        val sr = recognizer
        if (sr == null) {
            cardFeedback[idx] = VocabMicFeedback.Info(
                "Rozpoznávání řeči není na tomto zařízení dostupné — můžeš pokračovat bez postihu."
            )
            return
        }
        sr.cancel()
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listeningCardIndex = idx
                cardFeedback.remove(idx)
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (listeningCardIndex == idx) listeningCardIndex = null
            }
            override fun onError(error: Int) {
                if (listeningCardIndex == idx) listeningCardIndex = null
                cardFeedback[idx] = VocabMicFeedback.Info(
                    "Rozpoznání se nepovedlo — zkus to znovu nebo pokračuj dál (nebere karabinky)."
                )
            }
            override fun onResults(results: Bundle?) {
                if (listeningCardIndex == idx) listeningCardIndex = null
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val first = matches.firstOrNull().orEmpty()
                if (first.isBlank()) {
                    cardFeedback[idx] = VocabMicFeedback.Info("Nic nebylo rozpoznáno — zkus to znovu.")
                    return
                }
                val targets = buildList {
                    addAll(AnswerEvaluator.extractSpeakingTargetsFromVocabDisplay(card.germanDisplay))
                    card.exampleDe?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                if (AnswerEvaluator.evaluateSpeaking(matches, targets)) {
                    cardFeedback[idx] = VocabMicFeedback.Matched(first)
                } else {
                    cardFeedback[idx] = VocabMicFeedback.Retry(first)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        sr.startListening(intent)
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val idx = pendingCardIndex
        pendingCardIndex = null
        if (idx != null) {
            if (granted) {
                startCardSpeech(idx)
            } else {
                cardFeedback[idx] = VocabMicFeedback.Info("Oprávnění mikrofonu zamítnuto.")
            }
        }
    }

    exercise.introNoteCs?.takeIf { it.isNotBlank() }?.let { note ->
        Text(
            text = note,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Text(
        text = "Tip: U každého slovíčka si můžeš mikrofonem dobrovolně vyzkoušet výslovnost (bez ztráty karabinek).",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )

    exercise.vocabCards.forEachIndexed { idx, card ->
        val feedback = cardFeedback[idx]
        val isListeningHere = listeningCardIndex == idx
        ElevatedCard(
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.germanDisplay,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = card.czechDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row {
                        IconButton(onClick = { onSpeak(card.germanDisplay, 1.0f) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Přehrát")
                        }
                        IconButton(onClick = { onSpeak(card.germanDisplay, 0.7f) }) {
                            Icon(Icons.Filled.SlowMotionVideo, contentDescription = "Pomalu")
                        }
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    startCardSpeech(idx)
                                } else {
                                    pendingCardIndex = idx
                                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (feedback is VocabMicFeedback.Matched) {
                                    Icons.Filled.CheckCircle
                                } else {
                                    Icons.Filled.Mic
                                },
                                contentDescription = "Vyzkoušet výslovnost",
                                tint = when {
                                    isListeningHere -> MaterialTheme.colorScheme.primary
                                    feedback is VocabMicFeedback.Matched -> Color(0xFF15803D)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                if (isListeningHere) {
                    Text(
                        text = "Poslouchám německy… vyslov slovíčko.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (feedback != null) {
                    val (msg, tint) = when (feedback) {
                        is VocabMicFeedback.Matched ->
                            "✓ Výborně! („${feedback.recognized}“)" to Color(0xFF15803D)
                        is VocabMicFeedback.Retry ->
                            "Rozpoznáno: „${feedback.recognized}“ — zkus to ještě jednou (nebere karabinky)." to MaterialTheme.colorScheme.onSurfaceVariant
                        is VocabMicFeedback.Info ->
                            feedback.message to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint
                    )
                }
                if (!card.exampleDe.isNullOrBlank()) {
                    HorizontalDivider()
                    ClickableGermanText(
                        text = card.exampleDe,
                        enabled = allowTapTranslate,
                        newWordIds = emptyList(),
                        lookupWord = lookupWord,
                        onWordClick = onWordClick,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (!card.exampleCs.isNullOrBlank()) {
                        Text(
                            text = card.exampleCs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    exercise.warmupExercise?.let { warmup ->
        InlineWarmupCard(
            warmup = warmup,
            selectedIndex = warmupSelectedIndex,
            checked = warmupChecked,
            onSelectOption = onSelectWarmupOption
        )
    }
}

@Composable
internal fun GrammarIntroBody(
    exercise: Exercise,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    warmupSelectedIndex: Int?,
    warmupChecked: Boolean,
    onSelectWarmupOption: (Int) -> Unit
) {
    if (exercise.patternExamples.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Všimni si vzorce:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                exercise.patternExamples.forEach { ex ->
                    Column {
                        ClickableGermanText(
                            text = ex.de,
                            enabled = allowTapTranslate,
                            newWordIds = emptyList(),
                            lookupWord = lookupWord,
                            onWordClick = onWordClick,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = ex.cs + if (ex.highlight.isNotBlank()) " (vzor: ${ex.highlight})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    exercise.ruleSummaryCs?.takeIf { it.isNotBlank() }?.let { summary ->
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(14.dp)
            )
        }
    }

    exercise.table?.let { table ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    table.headers.forEach { header ->
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider()
                table.rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    exercise.warmupSteps.firstOrNull()?.let { warmup ->
        InlineWarmupCard(
            warmup = warmup,
            selectedIndex = warmupSelectedIndex,
            checked = warmupChecked,
            onSelectOption = onSelectWarmupOption
        )
    }
}

@Composable
private fun InlineWarmupCard(
    warmup: Exercise,
    selectedIndex: Int?,
    checked: Boolean,
    onSelectOption: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = warmup.promptCs,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (warmup.options.isNotEmpty()) {
                warmup.options.forEachIndexed { idx, opt ->
                    val isSelected = selectedIndex == idx
                    val isRight = idx == warmup.correctOptionIndex
                    OutlinedCard(
                        onClick = { if (!checked) onSelectOption(idx) },
                        border = when {
                            checked && isRight -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            checked && isSelected && !isRight -> BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                            isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
            if (checked) {
                Text(
                    text = warmup.explanationCs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun MultipleChoiceBody(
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

internal fun insertAtCursor(current: TextFieldValue, inserted: String): TextFieldValue {
    val start = current.selection.min.coerceIn(0, current.text.length)
    val end = current.selection.max.coerceIn(start, current.text.length)
    val updatedText = buildString(current.text.length - (end - start) + inserted.length) {
        append(current.text, 0, start)
        append(inserted)
        append(current.text, end, current.text.length)
    }
    val nextCursor = start + inserted.length
    return TextFieldValue(
        text = updatedText,
        selection = TextRange(nextCursor)
    )
}

@Composable
internal fun FillInBlankBody(
    before: String,
    after: String,
    hintCs: String?,
    newWordIds: List<String>,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    value: TextFieldValue,
    locked: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertChar: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        val displayBlank = value.text.ifBlank { "_____" }
        ClickableGermanText(
            text = "$before[$displayBlank]$after",
            enabled = allowTapTranslate,
            newWordIds = newWordIds,
            lookupWord = lookupWord,
            onWordClick = onWordClick,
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
internal fun TileBuilderBody(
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
internal fun TranslationBody(
    sourceDeText: String?,
    newWordIds: List<String>,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    value: TextFieldValue,
    showGermanBar: Boolean,
    locked: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertChar: (String) -> Unit
) {
    if (!sourceDeText.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            ClickableGermanText(
                text = sourceDeText,
                enabled = allowTapTranslate,
                newWordIds = newWordIds,
                lookupWord = lookupWord,
                onWordClick = onWordClick,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(16.dp)
            )
        }
    }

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
internal fun ListeningBody(
    exercise: Exercise,
    selectedOption: Int?,
    typedText: TextFieldValue,
    locked: Boolean,
    onSpeak: (String, Float) -> Unit,
    onSelectOption: (Int) -> Unit,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertChar: (String) -> Unit
) {
    val audio = exercise.audioTextDe.orEmpty()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(onClick = { onSpeak(audio, 1.0f) }) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Přehrát")
            }
            OutlinedButton(onClick = { onSpeak(audio, 0.7f) }) {
                Icon(Icons.Filled.SlowMotionVideo, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pomalu 0.7×")
            }
        }
    }

    if (exercise.listeningMode == ListeningMode.CHOICE) {
        MultipleChoiceBody(
            options = exercise.options,
            selectedIndex = selectedOption,
            locked = locked,
            correctIndex = exercise.correctOptionIndex,
            onSelect = onSelectOption
        )
    } else {
        OutlinedTextField(
            value = typedText,
            onValueChange = { if (!locked) onValueChange(it) },
            enabled = !locked,
            minLines = 2,
            maxLines = 3,
            label = { Text(exercise.hintPromptCs ?: "Napiš přesně, co jsi slyšel") },
            modifier = Modifier.fillMaxWidth()
        )
        if (!locked) {
            GermanCharacterBar(onInsertChar = onInsertChar)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingComprehensionBody(
    exercise: Exercise,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    selectedQuestionOptions: Map<String, Int>,
    selectedClozeSlots: Map<String, String>,
    locked: Boolean,
    onSelectQuestionOption: (String, Int) -> Unit,
    onAssignClozeSlot: (String, String?) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            exercise.readingTitleDe?.takeIf { it.isNotBlank() }?.let { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            val displayText = if (exercise.subMode == ReadingSubMode.CLOZE_BANK) {
                var t = exercise.readingTextDe.orEmpty()
                val slotKeys = Regex("\\{\\{(\\d+)\\}\\}").findAll(t).map { it.groupValues[1] }.distinct().toList()
                slotKeys.forEach { slot ->
                    val chosen = selectedClozeSlots[slot]
                    t = t.replace("{{$slot}}", if (chosen != null) "[$slot: $chosen]" else "[$slot: ____]")
                }
                t
            } else {
                exercise.readingTextDe.orEmpty()
            }
            ClickableGermanText(
                text = displayText,
                enabled = allowTapTranslate,
                newWordIds = exercise.newWordIds,
                lookupWord = lookupWord,
                onWordClick = onWordClick,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }

    if (exercise.subMode == ReadingSubMode.CLOZE_BANK) {
        val rawText = exercise.readingTextDe.orEmpty()
        val slots = remember(rawText) {
            Regex("\\{\\{(\\d+)\\}\\}").findAll(rawText).map { it.groupValues[1] }.distinct().toList()
        }
        val activeSlot = slots.firstOrNull { selectedClozeSlots[it] == null } ?: slots.firstOrNull()

        Text(
            text = if (activeSlot != null) "Klepni na slovo pro mezeru [$activeSlot] (nebo klepni na obsazenou mezeru níže pro vymazání):" else "Všechny mezery doplněny:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            slots.forEach { slot ->
                val word = selectedClozeSlots[slot]
                SuggestionChip(
                    onClick = { if (!locked && word != null) onAssignClozeSlot(slot, null) },
                    label = { Text("[$slot] ${word ?: "____"}") }
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val usedWords = selectedClozeSlots.values.toSet()
            exercise.wordBank.forEach { word ->
                val alreadyUsed = usedWords.contains(word)
                OutlinedButton(
                    onClick = {
                        if (!locked && !alreadyUsed && activeSlot != null) {
                            onAssignClozeSlot(activeSlot, word)
                        }
                    },
                    enabled = !locked && !alreadyUsed && activeSlot != null
                ) {
                    Text(word)
                }
            }
        }
    } else {
        exercise.questions.forEachIndexed { qIdx, q ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${qIdx + 1}. ${q.questionCs}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                q.options.forEachIndexed { optIdx, opt ->
                    val isSel = selectedQuestionOptions[q.id] == optIdx
                    OutlinedCard(
                        onClick = { if (!locked) onSelectQuestionOption(q.id, optIdx) },
                        border = when {
                            locked && optIdx == q.correctOptionIndex ->
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            locked && isSel && optIdx != q.correctOptionIndex ->
                                BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                            isSel ->
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            else ->
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SentenceOrderBody(
    exercise: Exercise,
    currentOrder: List<Int>,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    locked: Boolean,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit
) {
    exercise.contextCs?.takeIf { it.isNotBlank() }?.let { ctx ->
        Text(
            text = ctx,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        currentOrder.forEachIndexed { pos, origIdx ->
            val sentence = exercise.scrambledSentences.getOrElse(origIdx) { "" }
            val isCorrectPos = locked && exercise.correctOrderIndices.getOrNull(pos) == origIdx
            OutlinedCard(
                border = when {
                    locked && isCorrectPos -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    locked -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
                    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pos + 1}.",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(24.dp)
                    )
                    ClickableGermanText(
                        text = sentence,
                        enabled = allowTapTranslate,
                        newWordIds = emptyList(),
                        lookupWord = lookupWord,
                        onWordClick = onWordClick,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (!locked) {
                        IconButton(
                            onClick = { onMoveUp(pos) },
                            enabled = pos > 0,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Nahoru", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onMoveDown(pos) },
                            enabled = pos < currentOrder.lastIndex,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Dolů", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TenseTransformBody(
    exercise: Exercise,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    value: TextFieldValue,
    locked: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertChar: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ClickableGermanText(
                text = exercise.sourceDe.orEmpty(),
                enabled = allowTapTranslate,
                newWordIds = exercise.newWordIds,
                lookupWord = lookupWord,
                onWordClick = onWordClick,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            exercise.targetInstructionCs?.takeIf { it.isNotBlank() }?.let { instr ->
                Text(
                    text = instr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = { if (!locked) onValueChange(it) },
        enabled = !locked,
        minLines = 2,
        maxLines = 3,
        label = { Text("Napiš převedenou větu") },
        modifier = Modifier.fillMaxWidth()
    )

    if (!locked) {
        GermanCharacterBar(onInsertChar = onInsertChar)
    }
}

@Composable
internal fun SpeakingBody(
    exercise: Exercise,
    allowTapTranslate: Boolean,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    onSpeak: (String, Float) -> Unit,
    lastRecognizedText: String?,
    failedAttempts: Int,
    retryHint: String?,
    locked: Boolean,
    onSpeechHypotheses: (List<String>) -> Unit,
    onSpeechRecognitionFailed: (String) -> Unit,
    onSkipSpeaking: () -> Unit,
    maxAttemptsBeforeSkip: Int = AnswerEvaluator.SPEAKING_ATTEMPTS_BEFORE_SKIP
) {
    val context = LocalContext.current
    var isListening by remember(exercise.id) { mutableStateOf(false) }
    var sttStatus by remember(exercise.id) { mutableStateOf<String?>(null) }
    var micPermissionDenied by remember(exercise.id) { mutableStateOf(false) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }
    val sttAvailable = recognizer != null
    val canSkip = AnswerEvaluator.canSkipSpeaking(
        failedAttempts = failedAttempts,
        sttAvailable = sttAvailable,
        micPermissionDenied = micPermissionDenied
    )

    DisposableEffect(recognizer) {
        onDispose { recognizer?.destroy() }
    }

    fun startSpeechRecognition() {
        val sr = recognizer
        if (sr == null) {
            sttStatus = "Rozpoznávání řeči není na tomto zařízení dostupné — můžeš cvičení bez penalizace přeskočit."
            return
        }
        isListening = false
        sr.cancel()
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                sttStatus = "Poslouchám německy…"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }
            override fun onError(error: Int) {
                isListening = false
                val msg = "Rozpoznání se nepovedlo (kód $error) — zkus to ještě jednou."
                sttStatus = msg
                onSpeechRecognitionFailed(msg)
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val first = matches.firstOrNull { it.isNotBlank() }.orEmpty()
                if (first.isNotBlank()) {
                    sttStatus = null
                    onSpeechHypotheses(matches)
                } else {
                    val msg = "Nic nebylo rozpoznáno — zkus to ještě jednou."
                    sttStatus = msg
                    onSpeechRecognitionFailed(msg)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        sr.startListening(intent)
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            startSpeechRecognition()
        } else {
            micPermissionDenied = true
            sttStatus = "Oprávnění mikrofonu zamítnuto. Cvičení můžeš bez penalizace přeskočit."
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Procvičování výslovnosti · bez ztráty karabinek · po $maxAttemptsBeforeSkip neúspěšných pokusech lze přeskočit",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClickableGermanText(
                    text = exercise.targetSentenceDe.orEmpty(),
                    enabled = allowTapTranslate,
                    newWordIds = exercise.newWordIds,
                    lookupWord = lookupWord,
                    onWordClick = onWordClick,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onSpeak(exercise.targetSentenceDe.orEmpty(), 0.9f) }) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Poslechnout vzor")
                }
            }
            if (!lastRecognizedText.isNullOrBlank()) {
                Text(
                    text = "Poslední rozpoznaný text: „$lastRecognizedText“",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sttStatus?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (!locked && sttAvailable && !micPermissionDenied) {
        val displayedAttempts = failedAttempts.coerceAtMost(maxAttemptsBeforeSkip)
        Text(
            text = if (failedAttempts < maxAttemptsBeforeSkip) {
                "Pokusy: $displayedAttempts / $maxAttemptsBeforeSkip (po $maxAttemptsBeforeSkip neúspěšných pokusech se odemkne Přeskočit)"
            } else {
                "Pokusy: $displayedAttempts / $maxAttemptsBeforeSkip · Můžeš zkoušet dál nebo cvičení přeskočit bez penalizace."
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else if (!sttAvailable && !locked) {
        Text(
            text = "Rozpoznávání řeči není na tomto zařízení dostupné — můžeš cvičení bez penalizace přeskočit.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (retryHint != null && !locked) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = retryHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startSpeechRecognition()
                } else {
                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            enabled = !locked && !isListening && sttAvailable,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Filled.Mic, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isListening) "Poslouchám…" else "Mluvit německy")
        }
        if (!locked && canSkip) {
            OutlinedButton(onClick = onSkipSpeaking) {
                Icon(Icons.Filled.MicOff, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Přeskočit")
            }
        }
    }
}

@Composable
internal fun MatchingPairsBody(
    exercise: Exercise,
    shuffledRight: List<MatchingPair>,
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
internal fun GermanCharacterBar(onInsertChar: (String) -> Unit) {
    val chars = listOf("ä", "ö", "ü", "ß", "Ä", "Ö", "Ü")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        chars.forEach { ch ->
            OutlinedButton(
                onClick = { onInsertChar(ch) },
                contentPadding = PaddingValues(0.dp),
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
internal fun BoxCenteredHint(text: String) {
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
