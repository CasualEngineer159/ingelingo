package cz.ingelingo.app.data.content

import android.content.Context
import cz.ingelingo.app.data.model.AnswerOverridesFile
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.GrammarSection
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.LexiconEntry
import cz.ingelingo.app.data.model.LexiconFile
import cz.ingelingo.app.data.model.VocabItem
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.util.Locale

data class ExerciseWithContext(
    val lessonId: String,
    val lessonNumber: Int,
    val subchapterId: String,
    val subchapterCode: String,
    val exercise: Exercise
)

/** Loads and caches course catalog, lessons, vocabulary, grammar, lexicon, and answer overrides. */
class CourseContentRepository(
    private val openAsset: (String) -> InputStream,
    private val cacheDir: File? = null
) {
    constructor(context: Context) : this(
        openAsset = { fileName -> context.assets.open("content/$fileName") },
        cacheDir = context.filesDir
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private var cachedCatalog: CourseCatalog? = null
    private val cachedLessons = LinkedHashMap<String, LessonContent>()
    private var cachedLexicon: LexiconFile? = null
    private var lexiconById: Map<String, LexiconEntry>? = null
    private var lexiconBySurface: Map<String, List<LexiconEntry>>? = null
    private var cachedOverrides: Map<String, List<String>>? = null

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
                    val match = pass.resolvedSteps().firstOrNull { it.id == exerciseId }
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
            lesson.maintenancePool.firstOrNull { it.id == exerciseId }?.let { match ->
                val tentId = lesson.subchapters.lastOrNull()?.id ?: "${lesson.id}_e"
                return ExerciseWithContext(
                    lessonId = lesson.id,
                    lessonNumber = lesson.number,
                    subchapterId = tentId,
                    subchapterCode = "E",
                    exercise = match
                )
            }
            lesson.testOutExercises.firstOrNull { it.id == exerciseId }?.let { match ->
                val tentId = lesson.subchapters.lastOrNull()?.id ?: "${lesson.id}_e"
                return ExerciseWithContext(
                    lessonId = lesson.id,
                    lessonNumber = lesson.number,
                    subchapterId = tentId,
                    subchapterCode = "E",
                    exercise = match
                )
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

    fun loadLexicon(): LexiconFile {
        cachedLexicon?.let { return it }
        val parsed = runCatching {
            val raw = openAsset("lexicon.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<LexiconFile>(raw)
        }.getOrElse { LexiconFile(version = 1, entries = emptyList()) }
        cachedLexicon = parsed
        lexiconById = parsed.entries.associateBy { it.id }
        val surfaceIndex = LinkedHashMap<String, MutableList<LexiconEntry>>()
        for (entry in parsed.entries) {
            surfaceIndex.getOrPut(entry.lemma.lowercase(Locale.GERMAN)) { ArrayList() }.add(entry)
            for (form in entry.surfaceForms) {
                surfaceIndex.getOrPut(form.lowercase(Locale.GERMAN)) { ArrayList() }.add(entry)
            }
        }
        lexiconBySurface = surfaceIndex
        return parsed
    }

    fun findLexiconEntry(id: String): LexiconEntry? {
        loadLexicon()
        return lexiconById?.get(id)
    }

    fun lookupLexiconWord(token: String): LexiconEntry? {
        loadLexicon()
        val normalized = token.trim().lowercase(Locale.GERMAN)
        if (normalized.isEmpty()) return null
        val matches = lexiconBySurface?.get(normalized) ?: return null
        return matches.firstOrNull()
    }

    fun getAllOverrides(): Map<String, List<String>> {
        cachedOverrides?.let { return it }
        val bundled = runCatching {
            val raw = openAsset("answer_overrides.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<AnswerOverridesFile>(raw).overrides
        }.getOrElse { emptyMap() }

        val cachedRemote = runCatching {
            val file = cachedOverridesFile() ?: return@runCatching emptyMap()
            if (!file.isFile) return@runCatching emptyMap()
            val raw = file.readText(Charsets.UTF_8)
            json.decodeFromString<AnswerOverridesFile>(raw).overrides
        }.getOrElse { emptyMap() }

        val merged = LinkedHashMap<String, List<String>>()
        for ((k, v) in bundled) {
            merged[k] = v
        }
        for ((k, v) in cachedRemote) {
            val existing = merged[k].orEmpty()
            merged[k] = (existing + v).distinct()
        }
        cachedOverrides = merged
        return merged
    }

    fun getExtraAnswers(exerciseId: String): List<String> =
        getAllOverrides()[exerciseId].orEmpty()

    fun updateCachedOverrides(rawJson: String): Boolean {
        return runCatching {
            json.decodeFromString<AnswerOverridesFile>(rawJson)
            val file = cachedOverridesFile() ?: return@runCatching false
            file.parentFile?.mkdirs()
            file.writeText(rawJson, Charsets.UTF_8)
            cachedOverrides = null
            true
        }.getOrDefault(false)
    }

    private fun cachedOverridesFile(): File? =
        cacheDir?.let { File(it, "content_cache/answer_overrides.json") }

    /** Returns the full candidate pool for Test-out in [lessonId]. */
    fun getTestOutPool(lessonId: String): List<ExerciseWithContext> {
        val lesson = loadLesson(lessonId) ?: return emptyList()
        if (lesson.testOutExercises.isNotEmpty()) {
            val tentId = lesson.subchapters.lastOrNull()?.id ?: "${lesson.id}_e"
            return lesson.testOutExercises.map { ex ->
                ExerciseWithContext(
                    lessonId = lesson.id,
                    lessonNumber = lesson.number,
                    subchapterId = tentId,
                    subchapterCode = "E",
                    exercise = ex
                )
            }
        }
        return lesson.subchapters.flatMap { sub ->
            sub.passes.asReversed()
                .flatMap { it.resolvedSteps() }
                .filter { !it.isNonPunitiveStep }
                .map { ex ->
                    ExerciseWithContext(
                        lessonId = lesson.id,
                        lessonNumber = lesson.number,
                        subchapterId = sub.id,
                        subchapterCode = sub.code,
                        exercise = ex
                    )
                }
        }
    }

    /** Returns the full candidate pool for Tent maintenance in [lessonId]. */
    fun getMaintenancePool(lessonId: String): List<ExerciseWithContext> {
        val lesson = loadLesson(lessonId) ?: return emptyList()
        if (lesson.maintenancePool.isNotEmpty()) {
            val tentId = lesson.subchapters.lastOrNull()?.id ?: "${lesson.id}_e"
            return lesson.maintenancePool.map { ex ->
                ExerciseWithContext(
                    lessonId = lesson.id,
                    lessonNumber = lesson.number,
                    subchapterId = tentId,
                    subchapterCode = "E",
                    exercise = ex
                )
            }
        }
        return getTestOutPool(lessonId)
    }

    /**
     * Builds a test-out exercise list for [lessonId]. Uses curated `testOutExercises` when present,
     * otherwise collects balanced non-intro steps across subchapters.
     */
    fun buildTestOutExercises(lessonId: String, maxCount: Int = 22): List<ExerciseWithContext> {
        val lesson = loadLesson(lessonId) ?: return emptyList()
        val limit = maxCount.coerceAtMost(lesson.testOutSessionSize.coerceAtLeast(1))
        if (lesson.testOutExercises.isNotEmpty()) {
            return getTestOutPool(lessonId).take(limit)
        }
        val buckets = lesson.subchapters.map { sub ->
            sub.passes.asReversed()
                .flatMap { it.resolvedSteps() }
                .filter { !it.isNonPunitiveStep }
                .map { ex ->
                    ExerciseWithContext(
                        lessonId = lesson.id,
                        lessonNumber = lesson.number,
                        subchapterId = sub.id,
                        subchapterCode = sub.code,
                        exercise = ex
                    )
                }.iterator()
        }
        val selected = ArrayList<ExerciseWithContext>(limit)
        var addedInRound = true
        while (selected.size < limit && addedInRound) {
            addedInRound = false
            for (bucket in buckets) {
                if (selected.size >= limit) break
                if (bucket.hasNext()) {
                    selected.add(bucket.next())
                    addedInRound = true
                }
            }
        }
        return selected
    }

    /**
     * Builds the shorter maintenance test for a decayed gold tent.
     */
    fun buildMaintenanceExercises(lessonId: String, maxCount: Int = 12): List<ExerciseWithContext> {
        val lesson = loadLesson(lessonId) ?: return emptyList()
        val limit = maxCount.coerceAtMost(lesson.maintenanceSessionSize.coerceAtLeast(1))
        if (lesson.maintenancePool.isNotEmpty()) {
            return getMaintenancePool(lessonId).take(limit)
        }
        return buildTestOutExercises(lessonId, maxCount = limit)
    }
}
