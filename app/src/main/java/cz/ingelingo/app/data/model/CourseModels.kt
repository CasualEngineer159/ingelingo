package cz.ingelingo.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class CourseCatalog(
    val lessons: List<LessonMeta>
)

@Serializable
data class LessonMeta(
    val id: String,
    val number: Int,
    val level: String,
    val titleDe: String,
    val titleCs: String,
    val subtitleCs: String,
    val grammarSummaryCs: String,
    val subchapterTitlesDe: List<String> = emptyList(),
    val assetFile: String? = null,
    val available: Boolean = false
)

@Serializable
data class LessonContent(
    val id: String,
    val number: Int,
    val level: String,
    val titleDe: String,
    val titleCs: String,
    val subchapters: List<SubchapterContent>,
    val vocabulary: List<VocabItem> = emptyList(),
    val grammar: List<GrammarSection> = emptyList(),
    val maintenancePool: List<Exercise> = emptyList(),
    val testOutExercises: List<Exercise> = emptyList(),
    val maintenanceSessionSize: Int = 12,
    val testOutSessionSize: Int = 20
)

@Serializable
enum class PassTier(
    val passNumber: Int,
    val labelCs: String
) {
    BRONZE(1, "Bronz"),
    SILVER(2, "Stříbro"),
    GOLD(3, "Zlato");

    companion object {
        fun fromPassNumber(passNumber: Int): PassTier = when (passNumber) {
            1 -> BRONZE
            2 -> SILVER
            else -> GOLD
        }
    }
}

@Serializable
data class SubchapterPass(
    val passNumber: Int,
    val tier: PassTier? = null,
    val titleCs: String,
    val difficultyLabelCs: String,
    val xpReward: Int = 40,
    val steps: List<Exercise> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val sessionSize: Int? = null,
    val blockSizes: Map<String, Int> = emptyMap()
) {
    fun resolvedTier(): PassTier = tier ?: PassTier.fromPassNumber(passNumber)

    fun resolvedSteps(): List<Exercise> = steps.ifEmpty { exercises }
}

@Serializable
data class SubchapterContent(
    val id: String,
    val code: String,
    val titleDe: String,
    val titleCs: String,
    val focusCs: String,
    val passes: List<SubchapterPass>
) {
    fun allExercises(): List<Exercise> = passes.flatMap { it.resolvedSteps() }
}

@Serializable
enum class ExerciseType {
    VOCAB_INTRO,
    GRAMMAR_INTRO,
    MULTIPLE_CHOICE,
    FILL_IN_BLANK,
    TILE_BUILDER,
    TRANSLATION,
    MATCHING_PAIRS,
    LISTENING,
    READING_COMPREHENSION,
    SENTENCE_ORDER,
    TENSE_TRANSFORM,
    SPEAKING
}

@Serializable
enum class TranslationDirection {
    CS_TO_DE,
    DE_TO_CS
}

@Serializable
enum class ListeningMode {
    DICTATION,
    CHOICE
}

@Serializable
enum class ReadingSubMode {
    QUESTIONS,
    CLOZE_BANK
}

@Serializable
data class MatchingPair(
    val id: String,
    val left: String,
    val right: String
)

@Serializable
data class VocabIntroCard(
    val lexiconId: String,
    val germanDisplay: String,
    val czechDisplay: String,
    val exampleDe: String? = null,
    val exampleCs: String? = null
)

@Serializable
data class GrammarPatternExample(
    val de: String,
    val highlight: String = "",
    val cs: String
)

@Serializable
data class ReadingQuestion(
    val id: String,
    val questionCs: String,
    val questionDe: String? = null,
    val options: List<String>,
    val correctOptionIndex: Int,
    val extraDistractors: List<String> = emptyList()
)

@Serializable
data class Exercise(
    val id: String,
    val type: ExerciseType,
    val promptCs: String = "",
    val promptDe: String? = null,
    val explanationCs: String = "",
    val grammarRefId: String? = null,
    // Shared pedagogical hints & metadata
    val newWordIds: List<String> = emptyList(),
    val reviewFromLesson: Int? = null,
    val conceptTag: String? = null,
    // VOCAB_INTRO & GRAMMAR_INTRO
    val titleCs: String? = null,
    val introNoteCs: String? = null,
    val vocabCards: List<VocabIntroCard> = emptyList(),
    val warmupExercise: Exercise? = null,
    val patternExamples: List<GrammarPatternExample> = emptyList(),
    val ruleSummaryCs: String? = null,
    val table: GrammarTable? = null,
    val warmupSteps: List<Exercise> = emptyList(),
    // MULTIPLE_CHOICE
    val options: List<String> = emptyList(),
    val correctOptionIndex: Int? = null,
    val extraDistractors: List<String> = emptyList(),
    // FILL_IN_BLANK
    val sentenceBeforeBlank: String? = null,
    val sentenceAfterBlank: String? = null,
    val blankHintCs: String? = null,
    val acceptableAnswers: List<String> = emptyList(),
    // TILE_BUILDER
    val tiles: List<String> = emptyList(),
    val extraDistractorTiles: List<String> = emptyList(),
    // TRANSLATION
    val direction: TranslationDirection? = null,
    val sourceText: String? = null,
    // MATCHING_PAIRS
    val pairs: List<MatchingPair> = emptyList(),
    val displayPairCount: Int? = null,
    // LISTENING
    val audioTextDe: String? = null,
    val listeningMode: ListeningMode? = null,
    val hintPromptCs: String? = null,
    // READING_COMPREHENSION
    val readingTitleDe: String? = null,
    val readingTextDe: String? = null,
    val subMode: ReadingSubMode? = null,
    val questions: List<ReadingQuestion> = emptyList(),
    val wordBank: List<String> = emptyList(),
    val correctAnswersBySlot: Map<String, String> = emptyMap(),
    val extraWordBankDistractors: List<String> = emptyList(),
    // SENTENCE_ORDER
    val contextCs: String? = null,
    val scrambledSentences: List<String> = emptyList(),
    val correctOrderIndices: List<Int> = emptyList(),
    // TENSE_TRANSFORM
    val sourceDe: String? = null,
    val targetInstructionCs: String? = null,
    // SPEAKING
    val targetSentenceDe: String? = null,
    val acceptableVariants: List<String> = emptyList(),
    val speakingFallback: Exercise? = null
) {
    val isIntroStep: Boolean
        get() = type == ExerciseType.VOCAB_INTRO || type == ExerciseType.GRAMMAR_INTRO

    val isNonPunitiveStep: Boolean
        get() = isIntroStep || type == ExerciseType.SPEAKING

    val isOpenTypedExercise: Boolean
        get() = when (type) {
            ExerciseType.TRANSLATION,
            ExerciseType.FILL_IN_BLANK,
            ExerciseType.TENSE_TRANSFORM -> true
            ExerciseType.LISTENING -> listeningMode == ListeningMode.DICTATION
            else -> false
        }
}

@Serializable
data class VocabItem(
    val id: String,
    val lessonNumber: Int,
    val subchapterCode: String,
    val article: String? = null,
    val german: String,
    val plural: String? = null,
    val czech: String,
    val partOfSpeech: String,
    val exampleDe: String? = null,
    val exampleCs: String? = null
)

@Serializable
data class GrammarExample(
    val de: String,
    val cs: String
)

@Serializable
data class GrammarTable(
    val headers: List<String>,
    val rows: List<List<String>>
)

@Serializable
data class GrammarSection(
    val id: String,
    val lessonNumber: Int,
    val titleCs: String,
    val summaryCs: String,
    val rulesCs: List<String>,
    val tables: List<GrammarTable> = emptyList(),
    val examples: List<GrammarExample> = emptyList()
)

@Serializable
data class LexiconMorphologyRow(
    val minLesson: Int,
    val labelCs: String,
    val value: String
)

@Serializable
data class LexiconEntry(
    val id: String,
    val lemma: String,
    val article: String? = null,
    val plural: String? = null,
    val partOfSpeech: String,
    val translationCs: String,
    val introducedInLesson: Int = 1,
    val surfaceForms: List<String> = emptyList(),
    val morphology: List<LexiconMorphologyRow> = emptyList()
)

@Serializable
data class LexiconFile(
    val version: Int = 1,
    val entries: List<LexiconEntry>
)

@Serializable
data class AnswerOverridesFile(
    val version: Int = 1,
    val updatedAt: String = "",
    val overrides: Map<String, List<String>> = emptyMap()
)
