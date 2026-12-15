package cz.ingelingo.app.data

import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.data.model.TranslationDirection
import cz.ingelingo.app.data.repository.StreakCalculator
import cz.ingelingo.app.domain.AnswerEvaluator
import cz.ingelingo.app.domain.SessionGenerator
import cz.ingelingo.app.ui.learn.mountain3d.Camera3DState
import cz.ingelingo.app.ui.learn.mountain3d.GlbMountainLoader
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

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
        val tentBaseBatch = scene3d.tentBaseBatch
        assertNotNull("Expected 16 tent base slices extracted from GLB", tentBaseBatch)
        assertEquals(16, tentBaseBatch!!.slicesBySubchapterId.size)
        assertTrue(
            "Expected 24 indices (8 triangles) per tent podsada",
            tentBaseBatch.slicesBySubchapterId.values.all { it.second == 24 }
        )
        val tentRoofBatch = scene3d.tentRoofBatch
        assertNotNull("Expected 16 tent roof slices extracted from GLB", tentRoofBatch)
        assertEquals(16, tentRoofBatch!!.slicesBySubchapterId.size)
        assertTrue(
            "Expected 18 indices (6 triangles) per tent roof+gables",
            tentRoofBatch.slicesBySubchapterId.values.all { it.second == 18 }
        )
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
            val matWithSheet = Mountain3DCamera.compute(
                scene = scene3d,
                state = Camera3DState(
                    closeupBlend = 1f,
                    closeupSheetFraction = 1f,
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
                val projSheet = Mountain3DCamera.projectToScreen(n.labelAnchor, matWithSheet, 1080f, 2424f)
                assertTrue(
                    "Node ${n.subchapterId} should remain visible with expanded drawer",
                    projSheet.visible
                )
                assertTrue(
                    "Node ${n.subchapterId} should shift upward (${projSheet.screenY} vs ${proj.screenY})",
                    projSheet.screenY < proj.screenY
                )
                assertTrue(
                    "Node ${n.subchapterId} should be in upper half (${projSheet.screenY}) with drawer open",
                    projSheet.screenY <= 2424f * 0.56f
                )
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
        val forbiddenSpeakingProperNouns = setOf(
            "prag", "brünn", "wien", "münchen", "berlin", "zürich", "linz", "pilsen",
            "dresden", "hamburg", "stuttgart", "basel", "pressburg", "frankfurt", "köln",
            "leipzig", "graz", "salzburg", "bern", "ostrava", "olomouc",
            "techmech", "alpenantrieb", "vltavacad", "rheinturbinen", "nordgetriebe",
            "bohemiatools", "čvut", "cvut", "gmbh", "siemens", "bosch", "škoda", "skoda",
            "volkswagen", "audi", "bmw", "porsche",
            "tomáš", "tomas", "novák", "novak", "nováková", "svoboda", "svobodová",
            "lukáš", "dvořák", "dvorak", "dvořáková", "král", "kral", "králová",
            "marek", "klára", "horák", "horáková", "jakub", "veselý", "vesely",
            "tereza", "černá", "černý"
        )
        val forbiddenSpeakingLexIds = setOf("lex_mesta", "lex_firmy_original")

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
                    val textsToCheck = listOfNotNull(ex.targetSentenceDe) + ex.acceptableVariants
                    for (txt in textsToCheck) {
                        for (m in wordTokenRegex.findAll(txt)) {
                            val tok = m.value
                            val tokLower = tok.lowercase()
                            val lexEntryId = repo.lookupLexiconWord(tok)?.id
                            assertFalse(
                                "SPEAKING step ${ex.id} must not use city/company/Czech proper noun '$tok' (found in '$txt')",
                                tokLower in forbiddenSpeakingProperNouns || lexEntryId in forbiddenSpeakingLexIds
                            )
                        }
                    }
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
    fun validatesLesson01AuthoringGuideCompliance() {
        val repo = CourseContentRepository(::openContentAsset)
        val l1 = repo.loadLesson("lesson_01")
        assertNotNull(l1)
        l1!!

        assertTrue("L1 vocabulary size ${l1.vocabulary.size} should be 40..55", l1.vocabulary.size in 40..55)
        assertTrue("L1 grammar sections ${l1.grammar.size} should be >= 4", l1.grammar.size >= 4)
        assertEquals(5, l1.subchapters.size)
        assertEquals(listOf("A", "B", "C", "D", "E"), l1.subchapters.map { it.code })

        val grammarIds = l1.grammar.map { it.id }.toSet()
        val lexicon = repo.loadLexicon()
        val lexiconIds = lexicon.entries.map { it.id }.toSet()
        val wordTokenRegex = Regex("[A-Za-zÀ-žß]+")
        val allStepIds = HashSet<String>()
        val bdNewWordIds = HashSet<String>()

        fun extractGermanSnippets(ex: Exercise): List<String> = buildList {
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
            addAll(ex.extraWordBankDistractors)
            ex.patternExamples.forEach { add(it.de) }
            ex.vocabCards.forEach { card -> card.exampleDe?.let { add(it) } }
        }

        fun canConstructFromTiles(tiles: List<String>, patterns: List<String>): Boolean {
            val expanded = AnswerEvaluator.expandTemplates(patterns)
            if (expanded.isEmpty()) return false
            for (cand in expanded) {
                val targetTokens = cand.trim().split(Regex("\\s+"))
                val used = BooleanArray(tiles.size)
                fun dfs(pos: Int): Boolean {
                    if (pos == targetTokens.size) return true
                    for (i in tiles.indices) {
                        if (!used[i] && tiles[i] == targetTokens[pos]) {
                            used[i] = true
                            if (dfs(pos + 1)) return true
                            used[i] = false
                        }
                    }
                    return false
                }
                if (dfs(0)) return true
            }
            return false
        }

        fun validateDeep(ex: Exercise, subCode: String, isTopLevel: Boolean) {
            assertTrue("Duplicate step id ${ex.id}", allStepIds.add(ex.id))
            ex.grammarRefId?.let { ref ->
                assertTrue("Missing grammarRefId $ref in ${ex.id}", grammarIds.contains(ref))
            }
            val snippets = extractGermanSnippets(ex)
            val tokensLower = HashSet<String>()
            for (snip in snippets) {
                val cleaned = snip.replace(Regex("\\{\\{\\d+\\}\\}|___"), " ")
                for (m in wordTokenRegex.findAll(cleaned)) {
                    val tok = m.value
                    tokensLower.add(tok.lowercase())
                    assertNotNull("Token '$tok' in ${ex.id} missing in lexicon.json", repo.lookupLexiconWord(tok))
                }
            }
            if (isTopLevel && ex.newWordIds.isNotEmpty()) {
                assertTrue("Max 2 newWordIds per step in ${ex.id}", ex.newWordIds.size <= 2)
                for (nw in ex.newWordIds) {
                    assertTrue("Unknown newWordId $nw in ${ex.id}", lexiconIds.contains(nw))
                    if (subCode in setOf("B", "C", "D")) {
                        bdNewWordIds.add(nw)
                    }
                    assertTrue(
                        "newWordId $nw in ${ex.id} not resolved by clickable token",
                        tokensLower.any { tok -> repo.lookupLexiconWord(tok)?.id == nw }
                    )
                }
            }
            when (ex.type) {
                ExerciseType.VOCAB_INTRO -> {
                    assertTrue(ex.vocabCards.isNotEmpty())
                    ex.vocabCards.forEach { card ->
                        assertTrue("Unknown vocabCard lexiconId ${card.lexiconId}", lexiconIds.contains(card.lexiconId))
                    }
                    ex.warmupExercise?.let { validateDeep(it, subCode, isTopLevel = false) }
                }
                ExerciseType.GRAMMAR_INTRO -> {
                    assertTrue(ex.patternExamples.isNotEmpty() || !ex.ruleSummaryCs.isNullOrBlank())
                    ex.warmupSteps.forEach { validateDeep(it, subCode, isTopLevel = false) }
                }
                ExerciseType.MULTIPLE_CHOICE -> {
                    val ci = ex.correctOptionIndex
                    if (ci != null && ci in ex.options.indices) {
                        assertFalse(
                            "extraDistractors in ${ex.id} contains correct answer",
                            ex.options[ci] in ex.extraDistractors
                        )
                    }
                }
                ExerciseType.MATCHING_PAIRS -> {
                    ex.displayPairCount?.let { dpc ->
                        assertTrue("Invalid displayPairCount $dpc in ${ex.id}", dpc in 2..ex.pairs.size)
                    }
                }
                ExerciseType.FILL_IN_BLANK,
                ExerciseType.TENSE_TRANSFORM -> {
                    assertTrue(AnswerEvaluator.expandTemplates(ex.acceptableAnswers).isNotEmpty())
                }
                ExerciseType.TILE_BUILDER -> {
                    assertFalse("Standalone comma tile forbidden in ${ex.id}", ex.tiles.contains(",") || ex.extraDistractorTiles.contains(","))
                    assertTrue(
                        "TILE_BUILDER ${ex.id} cannot construct any acceptableAnswer",
                        canConstructFromTiles(ex.tiles, ex.acceptableAnswers)
                    )
                }
                ExerciseType.TRANSLATION -> {
                    assertTrue("TRANSLATION ${ex.id} promptCs blank", ex.promptCs.isNotBlank())
                    if (ex.direction == TranslationDirection.DE_TO_CS) {
                        assertFalse("DE_TO_CS ${ex.id} missing sourceText", ex.sourceText.isNullOrBlank())
                    }
                    assertTrue(AnswerEvaluator.expandTemplates(ex.acceptableAnswers).isNotEmpty())
                }
                ExerciseType.LISTENING -> {
                    assertFalse(ex.audioTextDe.isNullOrBlank())
                    if (ex.listeningMode == ListeningMode.DICTATION) {
                        assertTrue(AnswerEvaluator.expandTemplates(ex.acceptableAnswers).isNotEmpty())
                    } else {
                        val ci = ex.correctOptionIndex
                        if (ci != null && ci in ex.options.indices) {
                            assertFalse(
                                "extraDistractors in ${ex.id} contains correct answer",
                                ex.options[ci] in ex.extraDistractors
                            )
                        }
                    }
                }
                ExerciseType.READING_COMPREHENSION -> {
                    val raw = ex.readingTextDe.orEmpty()
                    assertTrue(raw.isNotBlank())
                    if (ex.subMode == ReadingSubMode.CLOZE_BANK) {
                        assertEquals("Duplicate items in CLOZE_BANK wordBank in ${ex.id}", ex.wordBank.size, ex.wordBank.distinct().size)
                        val slots = Regex("\\{\\{(\\d+)\\}\\}").findAll(raw).map { it.groupValues[1] }.toSet()
                        assertEquals("CLOZE_BANK slots mismatch in ${ex.id}", slots, ex.correctAnswersBySlot.keys)
                        val requiredAnswers = ex.correctAnswersBySlot.values.toList()
                        assertEquals("CLOZE_BANK duplicate required answer in ${ex.id}", requiredAnswers.size, requiredAnswers.distinct().size)
                        assertTrue("CLOZE_BANK missing answer in wordBank in ${ex.id}", requiredAnswers.all { it in ex.wordBank })
                        val overlap = ex.extraWordBankDistractors.toSet() intersect (requiredAnswers.toSet() + ex.wordBank.toSet())
                        assertTrue("extraWordBankDistractors overlap in ${ex.id}: $overlap", overlap.isEmpty())
                    } else {
                        assertTrue(ex.questions.isNotEmpty())
                    }
                }
                ExerciseType.SENTENCE_ORDER -> {
                    val expectedSorted = ex.scrambledSentences.indices.toList()
                    assertEquals(expectedSorted, ex.correctOrderIndices.sorted())
                    assertFalse("SENTENCE_ORDER ${ex.id} is already sorted", ex.correctOrderIndices == expectedSorted)
                }
                ExerciseType.SPEAKING -> {
                    assertFalse(ex.targetSentenceDe.isNullOrBlank())
                    val fb = ex.speakingFallback
                    assertNotNull("SPEAKING ${ex.id} missing speakingFallback", fb)
                    validateDeep(fb!!, subCode, isTopLevel = false)
                }
                else -> {}
            }
        }

        val expectedXp = mapOf(
            ("A" to 1) to 40, ("A" to 2) to 50, ("A" to 3) to 60,
            ("B" to 1) to 40, ("B" to 2) to 50, ("B" to 3) to 60,
            ("C" to 1) to 40, ("C" to 2) to 50, ("C" to 3) to 60,
            ("D" to 1) to 40, ("D" to 2) to 50, ("D" to 3) to 60,
            ("E" to 1) to 80, ("E" to 2) to 100, ("E" to 3) to 120
        )

        for (sub in l1.subchapters) {
            assertEquals(3, sub.passes.size)
            for (pass in sub.passes) {
                val steps = pass.resolvedSteps()
                assertEquals(expectedXp[sub.code to pass.passNumber], pass.xpReward)
                val introIndices = steps.indices.filter { steps[it].isIntroStep }
                for (i in 0 until introIndices.size - 1) {
                    assertTrue(
                        "Consecutive intro steps in ${sub.id} pass ${pass.passNumber}",
                        introIndices[i + 1] > introIndices[i] + 1
                    )
                }
                val effSteps = if (pass.blockSizes.isNotEmpty()) {
                    introIndices.size + pass.blockSizes.values.sum()
                } else {
                    pass.sessionSize ?: steps.size
                }
                assertTrue(
                    "Pool size ${steps.size} should be >= 2 * session size $effSteps in ${sub.id} pass ${pass.passNumber}",
                    steps.size >= 2 * effSteps
                )
                val generated = SessionGenerator.generateSubchapterPass(l1, sub, pass, emptyMap(), Random(42 + pass.passNumber))
                assertEquals("Generated session size mismatch in ${sub.id} p${pass.passNumber}", effSteps, generated.size)
                val gradedCount = generated.count { !it.exercise.isNonPunitiveStep }
                if (sub.code in setOf("A", "B", "C", "D")) {
                    assertTrue(
                        "Expected >= 1 SPEAKING in pool of ${sub.id} pass ${pass.passNumber}",
                        steps.any { it.type == ExerciseType.SPEAKING }
                    )
                    when (pass.passNumber) {
                        1 -> {
                            assertTrue("Bronz ${sub.id} effSteps=$effSteps", effSteps in 22..26)
                            assertTrue("Bronz ${sub.id} graded=$gradedCount", gradedCount in 18..24)
                            if (sub.code == "A") assertTrue(introIndices.size in 3..4)
                            else assertTrue(introIndices.size in 2..4)
                        }
                        2 -> {
                            assertTrue("Stříbro ${sub.id} effSteps=$effSteps", effSteps in 20..24)
                            if (sub.code == "A") assertTrue(introIndices.size in 1..2)
                            else assertEquals(1, introIndices.size)
                        }
                        3 -> {
                            assertTrue("Zlato ${sub.id} effSteps=$effSteps", effSteps in 20..25)
                            assertEquals(0, introIndices.size)
                        }
                    }
                } else {
                    assertEquals(0, introIndices.size)
                    assertTrue("Tent E should not contain SPEAKING", steps.none { it.type == ExerciseType.SPEAKING })
                    when (pass.passNumber) {
                        1 -> assertTrue("E Bronz effSteps=$effSteps", effSteps in 25..28)
                        2 -> {
                            assertTrue("E Stříbro effSteps=$effSteps", effSteps in 26..30)
                            assertTrue(steps.any { it.type == ExerciseType.READING_COMPREHENSION })
                            assertTrue(steps.any { it.type == ExerciseType.SENTENCE_ORDER })
                            assertTrue(steps.any { it.type == ExerciseType.LISTENING })
                        }
                        3 -> {
                            assertTrue("E Zlato effSteps=$effSteps", effSteps in 28..30)
                            assertTrue(steps.any { it.type == ExerciseType.READING_COMPREHENSION && it.subMode == ReadingSubMode.QUESTIONS })
                            assertTrue(steps.any { it.type == ExerciseType.READING_COMPREHENSION && it.subMode == ReadingSubMode.CLOZE_BANK })
                            assertTrue(steps.any { it.type == ExerciseType.SENTENCE_ORDER })
                            assertTrue(steps.any { it.type == ExerciseType.LISTENING })
                            assertTrue(steps.any { it.type == ExerciseType.TENSE_TRANSFORM })
                        }
                    }
                }
                steps.forEach { validateDeep(it, sub.code, isTopLevel = true) }
            }
        }

        assertTrue("B-D newWordIds ${bdNewWordIds.size} should be 15..25", bdNewWordIds.size in 15..25)
        assertTrue("maintenanceSessionSize ${l1.maintenanceSessionSize} should be 10..12", l1.maintenanceSessionSize in 10..12)
        assertTrue("maintenancePool size ${l1.maintenancePool.size} should be >= 30", l1.maintenancePool.size >= 30)
        assertTrue(l1.maintenancePool.none { it.isNonPunitiveStep })
        l1.maintenancePool.forEach { validateDeep(it, "E", isTopLevel = true) }

        assertTrue("testOutSessionSize ${l1.testOutSessionSize} should be 18..22", l1.testOutSessionSize in 18..22)
        assertTrue("testOutExercises size ${l1.testOutExercises.size} should be >= 50", l1.testOutExercises.size >= 50)
        assertTrue(l1.testOutExercises.none { it.isNonPunitiveStep })
        l1.testOutExercises.forEach { validateDeep(it, "E", isTopLevel = true) }
        assertEquals(l1.testOutSessionSize, repo.buildTestOutExercises("lesson_01").size)
        assertTrue("Total unique L1 IDs ${allStepIds.size} should be >= 1050", allStepIds.size >= 1050)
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
