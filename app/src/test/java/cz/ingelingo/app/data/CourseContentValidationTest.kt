package cz.ingelingo.app.data

import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.data.model.TranslationDirection
import cz.ingelingo.app.data.repository.StreakCalculator
import cz.ingelingo.app.ui.learn.mountain3d.Camera3DState
import cz.ingelingo.app.ui.learn.mountain3d.GlbMountainLoader
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CourseContentValidationTest {

    private fun openContentAsset(fileName: String) =
        listOf(
            File("src/main/assets/content/$fileName"),
            File("app/src/main/assets/content/$fileName")
        ).first { it.isFile }.inputStream()

    private fun openModelAsset(fileName: String) =
        listOf(
            File("src/main/assets/models/$fileName"),
            File("app/src/main/assets/models/$fileName")
        ).first { it.isFile }.inputStream()

    @Test
    fun validatesCatalogPassesExercisesLexiconOverridesAnd3DMountainGlb() {
        val repo = CourseContentRepository(::openContentAsset)
        val catalog = repo.loadCatalog()
        assertEquals(16, catalog.lessons.size)
        catalog.lessons.forEach { meta ->
            assertEquals("Lesson ${meta.number} missing 5 subchapter titles", 5, meta.subchapterTitlesDe.size)
        }

        val scene3d = openModelAsset("ingelingo_mountain.glb").use { stream ->
            GlbMountainLoader.load(stream, catalog)
        }
        assertTrue("Expected >= 10 primitives across terrain/bridge/decor", scene3d.meshes.size >= 10)
        assertTrue(
            "Expected Checkpoint_Tents_Decor meshes in GLB",
            scene3d.meshes.any { it.name.contains("Checkpoint_Tents_Decor") }
        )
        assertTrue(
            "Expected Subchapter_Flags_Decor pole meshes in GLB",
            scene3d.meshes.any { it.name.contains("Subchapter_Flags_Decor") }
        )
        assertTrue(
            "Expected Climbing_Pitons_Decor meshes in GLB",
            scene3d.meshes.any { it.name.contains("Climbing_Pitons_Decor") }
        )
        val flagBatch = scene3d.flagClothBatch
        assertNotNull("Expected 64 flag cloth slices extracted from GLB", flagBatch)
        assertEquals(64, flagBatch!!.slicesBySubchapterId.size)
        val dotsBatch = scene3d.trailDotsBatch
        assertNotNull("Expected subtle trail dots batch extracted from GLB", dotsBatch)
        assertTrue("Expected trail dots before L15", dotsBatch!!.dotProgresses.size > 100)
        assertEquals(80, scene3d.nodes.size)
        assertEquals(16, scene3d.nodes.count { it.isPlateau })
        assertEquals(360, scene3d.trailSamples.size)
        assertTrue("Custom mountain peak should exceed 15.5 units", scene3d.peakPosition.y > 15.5f)
        assertTrue(scene3d.nodes.last().position.y > scene3d.nodes.first().position.y)

        // Verify all 80 nodes sit outside tunnel & are grounded on terrain
        scene3d.nodes.forEach { node ->
            val trailSample = scene3d.sampleTrailAt(node.trailProgress)
            assertFalse("Node ${node.subchapterId} should not be inside tunnel", trailSample.inTunnel)
            if (!trailSample.onBridge) {
                val baseY = if (node.isPlateau) node.position.y else node.position.y - 0.24f
                val minGap = if (node.lessonNumber == 16) {
                    val radii = listOf(0f, 0.18f, 0.35f)
                    val pts = ArrayList<Float>()
                    for (dx in radii + listOf(-0.18f, -0.35f)) {
                        for (dz in radii + listOf(-0.18f, -0.35f)) {
                            scene3d.heightfield.sampleHeight(node.position.x + dx, node.position.z + dz)?.let { ty ->
                                val dy = baseY - ty
                                pts.add(kotlin.math.sqrt(dx * dx + dy * dy + dz * dz))
                            }
                        }
                    }
                    pts.minOrNull()
                } else {
                    scene3d.heightfield.sampleHeight(node.position.x, node.position.z)?.let { ty ->
                        kotlin.math.abs(baseY - ty)
                    }
                }
                assertNotNull("Terrain height missing under ${node.subchapterId}", minGap)
                assertTrue("Node ${node.subchapterId} floats/clips ($minGap)", minGap!! < 0.45f)
            }
        }

        // Verify lesson-by-lesson camera frames every lesson 1..16
        for (lessonNum in 1..16) {
            val pose = Mountain3DCamera.computeLessonPose(scene3d, lessonNum, 1080f, 2424f)
            val mat = Mountain3DCamera.compute(
                scene = scene3d,
                state = Camera3DState(
                    closeupBlend = 1f,
                    useLessonPose = true,
                    lessonTarget = pose.target,
                    lessonAzimuthRad = pose.azimuthRad,
                    lessonElevationRad = pose.elevationRad,
                    lessonDistance = pose.distance
                ),
                viewWidthPx = 1080f,
                viewHeightPx = 2424f
            )
            scene3d.nodes.filter { it.lessonNumber == lessonNum }.forEach { n ->
                val proj = Mountain3DCamera.projectToScreen(n.labelAnchor, mat, 1080f, 2424f)
                assertTrue("Node ${n.subchapterId} should be framed in lesson $lessonNum view", proj.visible)
            }
        }

        val lexicon = repo.loadLexicon()
        assertTrue("Expected non-empty lexicon.json", lexicon.entries.size >= 25)
        val overrides = repo.getAllOverrides()
        assertTrue("Expected answer_overrides.json loaded", overrides.isNotEmpty())

        val available = repo.getAvailableLessons()
        assertEquals(listOf("lesson_01", "lesson_02"), available.map { it.id })

        val allStepIds = HashSet<String>()
        val seenTypes = HashSet<ExerciseType>()
        val wordTokenRegex = Regex("[A-Za-zÀ-žß]+")

        fun validateStep(ex: Exercise, grammarIds: Set<String>) {
            assertTrue("Duplicate step id ${ex.id}", allStepIds.add(ex.id))
            seenTypes.add(ex.type)
            ex.grammarRefId?.let { refId ->
                assertTrue("Missing grammarRefId $refId in ${ex.id}", grammarIds.contains(refId))
            }
            // Verify German tokens in prompts/readings exist in lexicon
            val germanSnippets = buildList {
                ex.promptDe?.let { add(it) }
                ex.readingTextDe?.let { add(it) }
                ex.sourceDe?.let { add(it) }
                ex.audioTextDe?.let { add(it) }
                ex.targetSentenceDe?.let { add(it) }
                if (ex.type == ExerciseType.TRANSLATION && ex.direction == TranslationDirection.DE_TO_CS) {
                    ex.sourceText?.let { add(it) }
                }
                if (ex.type == ExerciseType.FILL_IN_BLANK) {
                    ex.sentenceBeforeBlank?.let { add(it) }
                    ex.sentenceAfterBlank?.let { add(it) }
                }
                addAll(ex.scrambledSentences)
                ex.patternExamples.forEach { add(it.de) }
            }
            for (snippet in germanSnippets) {
                val cleaned = snippet.replace(Regex("\\{\\{\\d+\\}\\}|___"), " ")
                for (m in wordTokenRegex.findAll(cleaned)) {
                    val tok = m.value
                    assertNotNull(
                        "Token '$tok' in exercise ${ex.id} is missing from lexicon.json",
                        repo.lookupLexiconWord(tok)
                    )
                }
            }
            when (ex.type) {
                ExerciseType.VOCAB_INTRO -> assertTrue(ex.vocabCards.isNotEmpty())
                ExerciseType.GRAMMAR_INTRO -> assertTrue(ex.patternExamples.isNotEmpty() || !ex.ruleSummaryCs.isNullOrBlank())
                ExerciseType.MULTIPLE_CHOICE -> {
                    assertTrue(ex.options.size >= 2)
                    assertTrue(ex.correctOptionIndex!! in ex.options.indices)
                }
                ExerciseType.FILL_IN_BLANK,
                ExerciseType.TENSE_TRANSFORM -> assertTrue(ex.acceptableAnswers.isNotEmpty())
                ExerciseType.TILE_BUILDER -> {
                    assertTrue(ex.tiles.isNotEmpty())
                    assertTrue(ex.acceptableAnswers.isNotEmpty())
                }
                ExerciseType.TRANSLATION -> {
                    assertNotNull(ex.direction)
                    assertTrue(ex.acceptableAnswers.isNotEmpty())
                }
                ExerciseType.MATCHING_PAIRS -> assertTrue(ex.pairs.size >= 2)
                ExerciseType.LISTENING -> {
                    assertFalse(ex.audioTextDe.isNullOrBlank())
                    if (ex.listeningMode == ListeningMode.CHOICE) {
                        assertTrue(ex.options.size >= 2)
                    } else {
                        assertTrue(ex.acceptableAnswers.isNotEmpty())
                    }
                }
                ExerciseType.READING_COMPREHENSION -> {
                    assertFalse(ex.readingTextDe.isNullOrBlank())
                    if (ex.subMode == ReadingSubMode.CLOZE_BANK) {
                        assertTrue(ex.wordBank.isNotEmpty())
                        assertTrue(ex.correctAnswersBySlot.isNotEmpty())
                    } else {
                        assertTrue(ex.questions.isNotEmpty())
                    }
                }
                ExerciseType.SENTENCE_ORDER -> {
                    assertTrue(ex.scrambledSentences.size >= 3)
                    assertEquals(ex.scrambledSentences.size, ex.correctOrderIndices.size)
                }
                ExerciseType.SPEAKING -> {
                    assertFalse(ex.targetSentenceDe.isNullOrBlank())
                    assertNotNull("SPEAKING step ${ex.id} must provide speakingFallback", ex.speakingFallback)
                }
            }
        }

        for (lesson in available) {
            assertEquals(5, lesson.subchapters.size)
            assertEquals(listOf("A", "B", "C", "D", "E"), lesson.subchapters.map { it.code })
            assertTrue(lesson.grammar.isNotEmpty())
            assertTrue("Missing maintenancePool in ${lesson.id}", lesson.maintenancePool.isNotEmpty())
            assertTrue("Missing testOutExercises in ${lesson.id}", lesson.testOutExercises.isNotEmpty())
            val grammarIds = lesson.grammar.map { it.id }.toSet()

            for (sub in lesson.subchapters) {
                assertEquals(3, sub.passes.size)
                assertEquals(listOf(1, 2, 3), sub.passes.map { it.passNumber })
                for (pass in sub.passes) {
                    val steps = pass.resolvedSteps()
                    assertTrue("Empty steps in ${sub.id} pass ${pass.passNumber}", steps.isNotEmpty())
                    steps.forEach { validateStep(it, grammarIds) }
                }
            }
            lesson.maintenancePool.forEach { validateStep(it, grammarIds) }
            lesson.testOutExercises.forEach { validateStep(it, grammarIds) }
        }

        // Verify placeholder lessons demonstrate all 12 step types
        assertEquals(ExerciseType.entries.toSet(), seenTypes)
        val testOut = repo.buildTestOutExercises("lesson_01")
        assertTrue(testOut.isNotEmpty())
        assertTrue(testOut.all { it.subchapterId == "l01_e" })

        val maintenance = repo.buildMaintenanceExercises("lesson_01")
        assertTrue(maintenance.isNotEmpty())
        assertTrue(maintenance.all { it.subchapterId == "l01_e" })
    }

    @Test
    fun streakCalculatorHandlesTodayAndYesterday() {
        val today = "2026-12-12"
        assertEquals(0, StreakCalculator.calculateStreak(emptySet(), today))
        assertEquals(3, StreakCalculator.calculateStreak(setOf("2026-12-12", "2026-12-11", "2026-12-10"), today))
        assertEquals(2, StreakCalculator.calculateStreak(setOf("2026-12-11", "2026-12-10"), today))
        assertEquals(0, StreakCalculator.calculateStreak(setOf("2026-12-09"), today))
    }
}
