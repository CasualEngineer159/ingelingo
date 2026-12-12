package cz.ingelingo.app.data.content

import android.content.Context
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.GrammarSection
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.VocabItem
import kotlinx.serialization.json.Json
import java.io.InputStream

data class ExerciseWithContext(
    val lessonId: String,
    val lessonNumber: Int,
    val subchapterId: String,
    val subchapterCode: String,
    val exercise: Exercise
)

/** Loads and caches course catalog, lessons, vocabulary, and grammar from bundled JSON assets. */
class CourseContentRepository(
    private val openAsset: (String) -> InputStream
) {
    constructor(context: Context) : this({ fileName ->
        context.assets.open("content/$fileName")
    })

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private var cachedCatalog: CourseCatalog? = null
    private val cachedLessons = LinkedHashMap<String, LessonContent>()

    fun loadCatalog(): CourseCatalog {
        cachedCatalog?.let { return it }
        val raw = openAsset("catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return json.decodeFromString<CourseCatalog>(raw).also { cachedCatalog = it }
    }

    fun loadLesson(lessonId: String): LessonContent? {
        cachedLessons[lessonId]?.let { return it }
        val meta = loadCatalog().lessons.firstOrNull { it.id == lessonId } ?: return null
        val assetFile = meta.assetFile?.takeIf { meta.available } ?: return null
        val raw = openAsset(assetFile).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return json.decodeFromString<LessonContent>(raw).also { cachedLessons[lessonId] = it }
    }

    fun getAvailableLessons(): List<LessonContent> =
        loadCatalog().lessons
            .filter { it.available && it.assetFile != null }
            .mapNotNull { loadLesson(it.id) }

    fun findExercise(exerciseId: String): ExerciseWithContext? {
        for (lesson in getAvailableLessons()) {
            for (subchapter in lesson.subchapters) {
                for (pass in subchapter.passes) {
                    val match = pass.exercises.firstOrNull { it.id == exerciseId }
                    if (match != null) {
                        return ExerciseWithContext(
                            lessonId = lesson.id,
                            lessonNumber = lesson.number,
                            subchapterId = subchapter.id,
                            subchapterCode = subchapter.code,
                            exercise = match
                        )
                    }
                }
            }
        }
        return null
    }

    fun getAllVocabulary(): List<VocabItem> =
        getAvailableLessons().flatMap { it.vocabulary }

    fun getAllGrammar(): List<GrammarSection> =
        getAvailableLessons().flatMap { it.grammar }

    fun findGrammar(grammarId: String): GrammarSection? =
        getAllGrammar().firstOrNull { it.id == grammarId }

    /**
     * Builds a balanced test-out exercise list across all subchapters of [lessonId],
     * prioritizing higher-difficulty passes.
     */
    fun buildTestOutExercises(lessonId: String, maxCount: Int = 10): List<ExerciseWithContext> {
        val lesson = loadLesson(lessonId) ?: return emptyList()
        val buckets = lesson.subchapters.map { sub ->
            sub.passes.asReversed().flatMap { it.exercises }.map { ex ->
                ExerciseWithContext(
                    lessonId = lesson.id,
                    lessonNumber = lesson.number,
                    subchapterId = sub.id,
                    subchapterCode = sub.code,
                    exercise = ex
                )
            }.iterator()
        }
        val selected = ArrayList<ExerciseWithContext>(maxCount)
        var addedInRound = true
        while (selected.size < maxCount && addedInRound) {
            addedInRound = false
            for (bucket in buckets) {
                if (selected.size >= maxCount) break
                if (bucket.hasNext()) {
                    selected.add(bucket.next())
                    addedInRound = true
                }
            }
        }
        return selected
    }
}
