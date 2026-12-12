package cz.ingelingo.app.data

import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.repository.StreakCalculator
import cz.ingelingo.app.ui.learn.MountainGeometry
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

    @Test
    fun validatesCatalogMountainNodesPassesAndExercises() {
        val repo = CourseContentRepository(::openContentAsset)
        val catalog = repo.loadCatalog()
        assertEquals(16, catalog.lessons.size)
        catalog.lessons.forEach { meta ->
            assertEquals("Lesson ${meta.number} missing 5 subchapter titles", 5, meta.subchapterTitlesDe.size)
        }

        val nodes = MountainGeometry.buildNodes(catalog)
        assertEquals(80, nodes.size)
        assertEquals(16, nodes.count { it.isPlateau })
        assertTrue(nodes.last().worldPoint.y < nodes.first().worldPoint.y)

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
