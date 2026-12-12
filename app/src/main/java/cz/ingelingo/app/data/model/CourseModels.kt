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
    val vocabulary: List<VocabItem>,
    val grammar: List<GrammarSection>
)

@Serializable
data class SubchapterPass(
    val passNumber: Int,
    val titleCs: String,
    val difficultyLabelCs: String,
    val xpReward: Int = 20,
    val exercises: List<Exercise>
)

@Serializable
data class SubchapterContent(
    val id: String,
    val code: String,
    val titleDe: String,
    val titleCs: String,
    val focusCs: String,
    val passes: List<SubchapterPass>
) {
    fun allExercises(): List<Exercise> = passes.flatMap { it.exercises }
}

@Serializable
enum class ExerciseType {
    MULTIPLE_CHOICE,
    FILL_IN_BLANK,
    TILE_BUILDER,
    TRANSLATION,
    MATCHING_PAIRS
}

@Serializable
enum class TranslationDirection {
    CS_TO_DE,
    DE_TO_CS
}

@Serializable
data class MatchingPair(
    val id: String,
    val left: String,
    val right: String
)

@Serializable
data class Exercise(
    val id: String,
    val type: ExerciseType,
    val promptCs: String,
    val promptDe: String? = null,
    val options: List<String> = emptyList(),
    val correctOptionIndex: Int? = null,
    val sentenceBeforeBlank: String? = null,
    val sentenceAfterBlank: String? = null,
    val blankHintCs: String? = null,
    val acceptableAnswers: List<String> = emptyList(),
    val tiles: List<String> = emptyList(),
    val direction: TranslationDirection? = null,
    val pairs: List<MatchingPair> = emptyList(),
    val explanationCs: String,
    val grammarRefId: String? = null
)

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
