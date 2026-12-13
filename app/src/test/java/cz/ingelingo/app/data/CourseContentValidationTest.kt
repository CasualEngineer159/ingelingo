package cz.ingelingo.app.data

import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.model.ExerciseType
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
    fun validatesCatalogPassesExercisesAnd3DMountainGlb() {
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

        // Verify all 80 nodes sit outside tunnel & are grounded on terrain (including L7-L9 north shelf!)
        scene3d.nodes.forEach { node ->
            val trailSample = scene3d.sampleTrailAt(node.trailProgress)
            assertFalse(
                "Node ${node.subchapterId} should not be inside the rock tunnel",
                trailSample.inTunnel
            )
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
                assertTrue(
                    "Node ${node.subchapterId} floats/clips (gap=$minGap) at (${node.position.x},${node.position.z})",
                    minGap!! < 0.45f
                )
            }
            val nLen = kotlin.math.sqrt(
                node.normal.x * node.normal.x +
                    node.normal.y * node.normal.y +
                    node.normal.z * node.normal.z
            )
            assertTrue("Normal length out of range ($nLen) at ${node.subchapterId}", nLen in 0.95f..1.05f)
            assertTrue("Normal y should face upward/outward at ${node.subchapterId}", node.normal.y > 0.1f)
        }

        // Verify smooth terrain continuity along custom waypoints, tunnel & bridge
        for (i in 1 until scene3d.trailSamples.size) {
            val dy = kotlin.math.abs(scene3d.trailSamples[i].position.y - scene3d.trailSamples[i - 1].position.y)
            assertTrue("Trail jump |dy|=$dy at step $i", dy < 0.60f)
        }

        // Verify generous 3D spacing between non-adjacent nodes
        for (i in scene3d.nodes.indices) {
            for (j in i + 3 until scene3d.nodes.size) {
                val a = scene3d.nodes[i].position
                val b = scene3d.nodes[j].position
                val dist = kotlin.math.sqrt(
                    (a.x - b.x) * (a.x - b.x) +
                        (a.y - b.y) * (a.y - b.y) +
                        (a.z - b.z) * (a.z - b.z)
                )
                assertTrue("Nodes $i & $j too close ($dist)", dist > 0.85f)
            }
        }

        // Verify lesson-by-lesson camera frames every lesson 1..16 (flags + bounding tents) in viewport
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
            val lessonNodes = scene3d.nodes.filter { it.lessonNumber == lessonNum }
            lessonNodes.forEach { n ->
                val proj = Mountain3DCamera.projectToScreen(n.labelAnchor, mat, 1080f, 2424f)
                assertTrue("Node ${n.subchapterId} should be framed in lesson $lessonNum view", proj.visible)
            }
            if (lessonNum > 1) {
                val prevTent = scene3d.nodes.first { it.lessonNumber == lessonNum - 1 && it.isPlateau }
                val prevProj = Mountain3DCamera.projectToScreen(prevTent.labelAnchor, mat, 1080f, 2424f)
                assertTrue("Previous tent L${lessonNum - 1}E should be framed in lesson $lessonNum view", prevProj.visible)
            }
        }

        // Verify 3D projection puts both overview peak and Lesson 1A inside portrait viewport
        val overviewMat = Mountain3DCamera.compute(
            scene = scene3d,
            state = Camera3DState(trailProgress = 0.01f, closeupBlend = 0f),
            viewWidthPx = 1080f,
            viewHeightPx = 2424f
        )
        val peakProj = Mountain3DCamera.projectToScreen(scene3d.peakPosition, overviewMat, 1080f, 2424f)
        assertTrue("Peak should be visible in whole-mountain overview", peakProj.visible)
        val firstNodeProj = Mountain3DCamera.projectToScreen(scene3d.nodes.first().position, overviewMat, 1080f, 2424f)
        assertTrue("Lesson 1A should be visible in whole-mountain overview", firstNodeProj.visible)

        // Verify close-up mode frames Lesson 1A inside viewport and produces a unit tangent vector
        val closeupMat = Mountain3DCamera.compute(
            scene = scene3d,
            state = Camera3DState(trailProgress = 0.01f, closeupBlend = 1f),
            viewWidthPx = 1080f,
            viewHeightPx = 2424f
        )
        val closeupFirstProj = Mountain3DCamera.projectToScreen(scene3d.nodes.first().position, closeupMat, 1080f, 2424f)
        assertTrue("Lesson 1A should be visible in trail close-up", closeupFirstProj.visible)
        val (tx, ty) = Mountain3DCamera.computeScreenTrailTangent(
            scene = scene3d,
            progress = 0.01f,
            matrices = closeupMat,
            viewWidthPx = 1080f,
            viewHeightPx = 2424f
        )
        val tLen = kotlin.math.hypot(tx, ty)
        assertTrue("Screen trail tangent should be unit length ($tLen)", tLen in 0.99f..1.01f)

        val available = repo.getAvailableLessons()
        assertEquals(1, available.size)
        assertEquals("lesson_01", available.first().id)

        val allExerciseIds = HashSet<String>()
        val allVocabIds = HashSet<String>()

        for (lesson in available) {
            assertEquals(5, lesson.subchapters.size)
            assertEquals(listOf("A", "B", "C", "D", "E"), lesson.subchapters.map { it.code })
            assertTrue(lesson.vocabulary.isNotEmpty())
            assertTrue(lesson.grammar.isNotEmpty())

            val grammarIds = lesson.grammar.map { it.id }.toSet()
            for (vocab in lesson.vocabulary) {
                assertTrue("Duplicate vocab id ${vocab.id}", allVocabIds.add(vocab.id))
                assertTrue(vocab.german.isNotBlank())
                assertTrue(vocab.czech.isNotBlank())
            }

            for (sub in lesson.subchapters) {
                assertEquals(3, sub.passes.size)
                assertEquals(listOf(1, 2, 3), sub.passes.map { it.passNumber })
                for (pass in sub.passes) {
                    assertTrue(pass.exercises.isNotEmpty())
                    for (ex in pass.exercises) {
                        assertTrue("Duplicate exercise id ${ex.id}", allExerciseIds.add(ex.id))
                        assertTrue(ex.promptCs.isNotBlank())
                        assertTrue(ex.explanationCs.isNotBlank())
                        ex.grammarRefId?.let { refId ->
                            assertTrue("Missing grammarRefId $refId in ${ex.id}", grammarIds.contains(refId))
                        }
                        when (ex.type) {
                            ExerciseType.MULTIPLE_CHOICE -> {
                                assertTrue(ex.options.size >= 2)
                                val idx = ex.correctOptionIndex
                                assertNotNull(idx)
                                assertTrue(idx!! in ex.options.indices)
                            }
                            ExerciseType.FILL_IN_BLANK -> {
                                assertTrue(ex.acceptableAnswers.isNotEmpty())
                            }
                            ExerciseType.TILE_BUILDER -> {
                                assertTrue(ex.tiles.isNotEmpty())
                                assertTrue(ex.acceptableAnswers.isNotEmpty())
                            }
                            ExerciseType.TRANSLATION -> {
                                assertNotNull(ex.direction)
                                assertTrue(ex.acceptableAnswers.isNotEmpty())
                            }
                            ExerciseType.MATCHING_PAIRS -> {
                                assertTrue(ex.pairs.size >= 2)
                            }
                        }
                    }
                }
            }
        }

        val testOut = repo.buildTestOutExercises("lesson_01", maxCount = 10)
        assertEquals(10, testOut.size)
        assertFalse(repo.getAllVocabulary().isEmpty())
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
