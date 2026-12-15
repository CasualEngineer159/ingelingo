package cz.ingelingo.app.domain

import cz.ingelingo.app.data.content.ExerciseWithContext
import cz.ingelingo.app.data.model.Exercise
import cz.ingelingo.app.data.model.ExerciseType
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.ListeningMode
import cz.ingelingo.app.data.model.MatchingPair
import cz.ingelingo.app.data.model.PassTier
import cz.ingelingo.app.data.model.ReadingQuestion
import cz.ingelingo.app.data.model.ReadingSubMode
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.model.VocabIntroCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SessionGeneratorTest {

    private fun sampleLesson(subchapters: List<SubchapterContent> = emptyList()) = LessonContent(
        id = "lesson_test",
        number = 1,
        level = "A1",
        titleDe = "Test",
        titleCs = "Test",
        subchapters = subchapters,
        maintenanceSessionSize = 12,
        testOutSessionSize = 20
    )

    private fun dummyMc(
        id: String,
        grammarRefId: String = "g1",
        conceptTag: String? = null,
        extraDistractors: List<String> = emptyList()
    ) = Exercise(
        id = id,
        type = ExerciseType.MULTIPLE_CHOICE,
        promptCs = "Vyber $id",
        options = listOf("správně", "špatně1", "špatně2", "špatně3"),
        correctOptionIndex = 0,
        extraDistractors = extraDistractors,
        grammarRefId = grammarRefId,
        conceptTag = conceptTag
    )

    @Test
    fun shuffleBagServesUnseenFirstAndPushesPreviousAttemptBack() {
        val pool = (1..9).map { "ex_$it" }
        val history = mutableMapOf<String, SessionGenerator.ExposureState>()

        val first = SessionGenerator.pickFromBag(pool, 3, { it }, history, Random(11))
        assertEquals(3, first.size)
        first.forEach { id -> history[id] = SessionGenerator.ExposureState(seenCount = 1, lastAttemptId = 1L) }

        val second = SessionGenerator.pickFromBag(pool, 3, { it }, history, Random(22))
        assertTrue("Second draw must serve only unseen items", second.none { it in first })
        second.forEach { id -> history[id] = SessionGenerator.ExposureState(seenCount = 1, lastAttemptId = 2L) }

        val third = SessionGenerator.pickFromBag(pool, 3, { it }, history, Random(33))
        assertTrue("Third draw must exhaust remaining unseen items", third.none { it in first || it in second })
        third.forEach { id -> history[id] = SessionGenerator.ExposureState(seenCount = 1, lastAttemptId = 3L) }

        // Wrap-around: attempt 4 must NOT contain anything from immediately preceding attempt 3
        val fourth = SessionGenerator.pickFromBag(pool, 3, { it }, history, Random(44))
        assertEquals(3, fourth.size)
        assertTrue(
            "Wrap-around must push immediately preceding attempt items to the back",
            fourth.none { it in third }
        )
    }

    @Test
    fun introPassPreservesIntroCardsOrderAndRespectsBlockSizes() {
        val intro1 = Exercise(
            id = "intro_1",
            type = ExerciseType.VOCAB_INTRO,
            vocabCards = listOf(VocabIntroCard("lex_1", "a", "a"))
        )
        val intro2 = Exercise(
            id = "intro_2",
            type = ExerciseType.VOCAB_INTRO,
            vocabCards = listOf(VocabIntroCard("lex_2", "b", "b"))
        )
        val b1Pool = (1..9).map { i ->
            if (i % 3 == 0) Exercise(id = "b1_f$i", type = ExerciseType.FILL_IN_BLANK, sentenceBeforeBlank = "Ich ", sentenceAfterBlank = ".", acceptableAnswers = listOf("bin"))
            else dummyMc("b1_m$i")
        }
        val b2Pool = (1..12).map { i ->
            if (i == 12) Exercise(id = "b2_spk", type = ExerciseType.SPEAKING, targetSentenceDe = "Hallo", acceptableVariants = listOf("Hallo"))
            else dummyMc("b2_m$i")
        }
        val pass = SubchapterPass(
            passNumber = 1,
            tier = PassTier.BRONZE,
            titleCs = "Bronz",
            difficultyLabelCs = "Bronz",
            xpReward = 40,
            steps = listOf(intro1) + b1Pool + listOf(intro2) + b2Pool,
            blockSizes = mapOf("b1" to 3, "b2" to 4)
        )
        val sub = SubchapterContent(
            id = "l01_a",
            code = "A",
            titleDe = "A",
            titleCs = "A",
            focusCs = "Test focus",
            passes = listOf(pass)
        )
        val session = SessionGenerator.generateSubchapterPass(
            lesson = sampleLesson(listOf(sub)),
            subchapter = sub,
            pass = pass,
            history = emptyMap(),
            random = Random(7)
        )

        assertEquals(1 + 3 + 1 + 4, session.size)
        assertEquals("intro_1", session[0].exercise.id)
        assertEquals("intro_2", session[4].exercise.id)
        assertTrue(session.subList(1, 4).all { it.exercise.id.startsWith("b1_") })
        assertTrue(session.subList(5, 9).all { it.exercise.id.startsWith("b2_") })
    }

    @Test
    fun tentEStratifiedSamplingExcludesSpeakingAndCoversGrammarRefs() {
        val pool = mutableListOf<Exercise>()
        val refs = listOf("g1", "g2", "g3", "g4", "g5")
        refs.forEachIndexed { idx, ref ->
            repeat(8) { k ->
                pool += dummyMc("mc_${ref}_$k", grammarRefId = ref, conceptTag = "tag_$idx")
            }
        }
        pool += Exercise(id = "read_1", type = ExerciseType.READING_COMPREHENSION, readingTextDe = "Text", questions = listOf(ReadingQuestion("q1", "Q?", options = listOf("A", "B", "C", "D"), correctOptionIndex = 0)), grammarRefId = "g2")
        pool += Exercise(id = "order_1", type = ExerciseType.SENTENCE_ORDER, scrambledSentences = listOf("b", "a", "c"), correctOrderIndices = listOf(1, 0, 2), grammarRefId = "g3")
        pool += Exercise(id = "listen_1", type = ExerciseType.LISTENING, listeningMode = ListeningMode.DICTATION, audioTextDe = "Hallo", acceptableAnswers = listOf("Hallo"), grammarRefId = "g1")
        pool += Exercise(id = "spk_forbidden", type = ExerciseType.SPEAKING, targetSentenceDe = "Hallo", acceptableVariants = listOf("Hallo"), grammarRefId = "g1")

        val pass = SubchapterPass(
            passNumber = 3,
            tier = PassTier.GOLD,
            titleCs = "Zlato",
            difficultyLabelCs = "Zlato",
            xpReward = 120,
            steps = pool,
            sessionSize = 20
        )
        val sub = SubchapterContent(id = "l01_e", code = "E", titleDe = "E", titleCs = "E", focusCs = "Test", passes = listOf(pass))
        val session = SessionGenerator.generateSubchapterPass(sampleLesson(listOf(sub)), sub, pass, emptyMap(), Random(99))

        assertEquals(20, session.size)
        assertTrue(session.none { it.exercise.type == ExerciseType.SPEAKING })
        assertTrue(session.any { it.exercise.type == ExerciseType.READING_COMPREHENSION })
        assertTrue(session.any { it.exercise.type == ExerciseType.SENTENCE_ORDER })
        assertTrue(session.any { it.exercise.type == ExerciseType.LISTENING })
        val coveredRefs = session.mapNotNull { it.exercise.grammarRefId }.toSet()
        assertEquals(refs.toSet(), coveredRefs)
    }

    @Test
    fun antiStreakPreventsThreeIdenticalTypesAndBalancesMcSlots() {
        val items = listOf(
            dummyMc("m1", conceptTag = "a"),
            dummyMc("m2", conceptTag = "a"),
            dummyMc("m3", conceptTag = "b"),
            dummyMc("m4", conceptTag = "c"),
            Exercise(id = "f1", type = ExerciseType.FILL_IN_BLANK, conceptTag = "d"),
            Exercise(id = "f2", type = ExerciseType.FILL_IN_BLANK, conceptTag = "e"),
            Exercise(id = "t1", type = ExerciseType.TRANSLATION, conceptTag = "f"),
            Exercise(id = "t2", type = ExerciseType.TRANSLATION, conceptTag = "g"),
            Exercise(id = "l1", type = ExerciseType.LISTENING, conceptTag = "h"),
            Exercise(id = "p1", type = ExerciseType.MATCHING_PAIRS, conceptTag = "i")
        )
        val scheduled = SessionGenerator.scheduleAntiStreak(items)
        for (i in 0 until scheduled.size - 2) {
            assertFalse(
                "3 identical exercise types in a row at $i",
                scheduled[i].type == scheduled[i + 1].type && scheduled[i + 1].type == scheduled[i + 2].type
            )
        }

        val tracker = SessionGenerator.SlotTracker()
        val chosenSlots = (1..24).map { idx ->
            val mat = SessionGenerator.materializeExercise(
                dummyMc("mc_$idx", extraDistractors = listOf("extra1", "extra2", "extra3")),
                tracker = tracker,
                random = Random(idx)
            )
            assertEquals("správně", mat.options[mat.correctOptionIndex!!])
            mat.correctOptionIndex!!
        }
        for (i in 0 until chosenSlots.size - 2) {
            assertFalse(
                "3 identical MC button slots in a row at $i",
                chosenSlots[i] == chosenSlots[i + 1] && chosenSlots[i + 1] == chosenSlots[i + 2]
            )
        }
        assertTrue("All 4 slots should be exercised", chosenSlots.toSet().size == 4)
    }

    @Test
    fun internalPoolsMaterializeSafelyForPairsTilesClozeAndSentenceOrder() {
        val pairsEx = Exercise(
            id = "mp",
            type = ExerciseType.MATCHING_PAIRS,
            pairs = (1..7).map { MatchingPair("p$it", "de$it", "cs$it") },
            displayPairCount = 5
        )
        val matPairs = SessionGenerator.materializeExercise(pairsEx, random = Random(5))
        assertEquals(5, matPairs.pairs.size)
        assertEquals(5, matPairs.pairs.map { it.id }.distinct().size)

        val tileEx = Exercise(
            id = "tb",
            type = ExerciseType.TILE_BUILDER,
            tiles = listOf("Ich", "komme", "aus", "Prag."),
            acceptableAnswers = listOf("Ich komme aus Prag."),
            extraDistractorTiles = listOf("bist", "sind", "in")
        )
        val matTiles = SessionGenerator.materializeExercise(tileEx, random = Random(6))
        assertEquals(6, matTiles.tiles.size)
        assertTrue(listOf("Ich", "komme", "aus", "Prag.").all { it in matTiles.tiles })

        val clozeEx = Exercise(
            id = "cl",
            type = ExerciseType.READING_COMPREHENSION,
            subMode = ReadingSubMode.CLOZE_BANK,
            readingTextDe = "Ich {{1}} aus {{2}}.",
            wordBank = listOf("komme", "Prag", "bin", "Wien"),
            correctAnswersBySlot = mapOf("1" to "komme", "2" to "Prag"),
            extraWordBankDistractors = listOf("sind", "Berlin", "arbeitet")
        )
        val matCloze = SessionGenerator.materializeExercise(clozeEx, random = Random(8))
        assertEquals(4, matCloze.wordBank.size)
        assertTrue(listOf("komme", "Prag").all { it in matCloze.wordBank })

        val orderEx = Exercise(
            id = "ord",
            type = ExerciseType.SENTENCE_ORDER,
            scrambledSentences = listOf("S1", "S2", "S3", "S4"),
            correctOrderIndices = listOf(0, 1, 2, 3)
        )
        val matOrder = SessionGenerator.materializeExercise(orderEx, random = Random(12))
        assertNotEquals(listOf(0, 1, 2, 3), matOrder.correctOrderIndices)
        assertEquals(
            listOf("S1", "S2", "S3", "S4"),
            matOrder.correctOrderIndices.map { matOrder.scrambledSentences[it] }
        )

        val maintPool = (1..20).map {
            ExerciseWithContext("l1", 1, "l01_e", "E", dummyMc("m_$it", grammarRefId = "g${(it % 4) + 1}"))
        }
        val maintSession = SessionGenerator.generateMaintenance(sampleLesson(), maintPool, emptyMap(), Random(15))
        assertEquals(12, maintSession.size)
    }
}
