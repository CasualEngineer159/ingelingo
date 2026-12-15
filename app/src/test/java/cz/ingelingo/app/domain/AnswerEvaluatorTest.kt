package cz.ingelingo.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerEvaluatorTest {

    @Test
    fun acceptsExactMatchAndToleratesSpacesAndTrailingPunctuation() {
        val result1 = AnswerEvaluator.evaluate(
            "  Ich komme   aus   Tschechien! ",
            listOf("Ich komme aus Tschechien.")
        )
        assertTrue(result1 is EvaluationResult.Correct)

        val result2 = AnswerEvaluator.evaluate(
            "Woher kommst du?",
            listOf("Woher kommst du")
        )
        assertTrue(result2 is EvaluationResult.Correct)
    }

    @Test
    fun rejectsWrongNounCapitalizationOrWrongEnding() {
        val wrongCase = AnswerEvaluator.evaluate(
            "mein familienname ist Horák",
            listOf("Mein Familienname ist Horák")
        )
        assertTrue(wrongCase is EvaluationResult.Incorrect)

        val wrongEnding = AnswerEvaluator.evaluate(
            "Er arbeite in Prag.",
            listOf("Er arbeitet in Prag.")
        )
        assertTrue(wrongEnding is EvaluationResult.Incorrect)
    }

    @Test
    fun flagsAsciiUmlautsAndEszettAsAlmostCorrectOrStrictIncorrect() {
        val eszettResult = AnswerEvaluator.evaluate(
            "heisse",
            listOf("heiße"),
            strictUmlauts = false
        )
        assertTrue(eszettResult is EvaluationResult.AlmostCorrect)

        val strictEszett = AnswerEvaluator.evaluate(
            "heisse",
            listOf("heiße"),
            strictUmlauts = true
        )
        assertTrue(strictEszett is EvaluationResult.Incorrect)

        val umlautResult = AnswerEvaluator.evaluate(
            "Sie kommt aus Oesterreich",
            listOf("Sie kommt aus Österreich"),
            strictUmlauts = false
        )
        assertTrue(umlautResult is EvaluationResult.AlmostCorrect)

        val strictUmlaut = AnswerEvaluator.evaluate(
            "Sie kommt aus Oesterreich",
            listOf("Sie kommt aus Österreich"),
            strictUmlauts = true
        )
        assertTrue(strictUmlaut is EvaluationResult.Incorrect)

        val wrongCaseUmlaut = AnswerEvaluator.evaluate(
            "Sie kommt aus oesterreich",
            listOf("Sie kommt aus Österreich")
        )
        assertTrue(wrongCaseUmlaut is EvaluationResult.Incorrect)
    }

    @Test
    fun supportsTemplatesAndExternalOverrides() {
        val patterns = listOf("[(Dobrý den|Ahoj),] (jmenuji se|moje jméno je) Lukas")
        assertTrue(AnswerEvaluator.evaluate("jmenuji se Lukas", patterns) is EvaluationResult.Correct)
        assertTrue(AnswerEvaluator.evaluate("Dobrý den, moje jméno je Lukas!", patterns) is EvaluationResult.Correct)
        assertTrue(AnswerEvaluator.evaluate("Ahoj, jmenuji se Lukas", patterns) is EvaluationResult.Correct)
        assertTrue(AnswerEvaluator.evaluate("Jmenuji se Lukas", patterns) is EvaluationResult.Incorrect)

        val withOverride = AnswerEvaluator.evaluate(
            "Zdravím, jmenuji se Lukas",
            patterns,
            extraOverrides = listOf("Zdravím, jmenuji se Lukas")
        )
        assertTrue(withOverride is EvaluationResult.Correct)
    }

    @Test
    fun evaluatesSpeakingWithCaseFoldingDiacriticsAndHypotheses() {
        assertTrue(
            AnswerEvaluator.evaluateSpeaking(
                recognizedHypotheses = listOf("guten tag ich heisse tomas"),
                targetCandidates = listOf("Guten Tag, ich heiße Tomáš!")
            )
        )
        assertTrue(
            AnswerEvaluator.evaluateSpeaking(
                recognizedHypotheses = listOf("ich komme aus oesterreich", "ich komme aus österreich"),
                targetCandidates = listOf("Ich komme aus Österreich.")
            )
        )
        assertFalse(
            AnswerEvaluator.evaluateSpeaking(
                recognizedHypotheses = listOf("ich komme aus deutschland"),
                targetCandidates = listOf("Ich komme aus Tschechien.")
            )
        )
        assertFalse(
            AnswerEvaluator.evaluateSpeaking(
                recognizedHypotheses = listOf("   "),
                targetCandidates = listOf("Hallo")
            )
        )
    }

    @Test
    fun extractsSpeakingTargetsFromVocabDisplayFormats() {
        assertEquals(
            listOf("der Ingenieur", "Ingenieur"),
            AnswerEvaluator.extractSpeakingTargetsFromVocabDisplay("der Ingenieur (-e)")
        )
        assertEquals(
            listOf("kommen", "kommen aus"),
            AnswerEvaluator.extractSpeakingTargetsFromVocabDisplay("kommen (aus)")
        )
        assertEquals(
            listOf("Vielen Dank!", "Danke!"),
            AnswerEvaluator.extractSpeakingTargetsFromVocabDisplay("Vielen Dank! / Danke!")
        )
    }

    @Test
    fun speakingSkipUnlocksAfterThreeAttemptsOrWhenMicUnavailable() {
        assertFalse(AnswerEvaluator.canSkipSpeaking(failedAttempts = 0, sttAvailable = true, micPermissionDenied = false))
        assertFalse(AnswerEvaluator.canSkipSpeaking(failedAttempts = 1, sttAvailable = true, micPermissionDenied = false))
        assertFalse(AnswerEvaluator.canSkipSpeaking(failedAttempts = 2, sttAvailable = true, micPermissionDenied = false))
        assertTrue(AnswerEvaluator.canSkipSpeaking(failedAttempts = 3, sttAvailable = true, micPermissionDenied = false))
        assertTrue(AnswerEvaluator.canSkipSpeaking(failedAttempts = 4, sttAvailable = true, micPermissionDenied = false))
        assertTrue(AnswerEvaluator.canSkipSpeaking(failedAttempts = 0, sttAvailable = false, micPermissionDenied = false))
        assertTrue(AnswerEvaluator.canSkipSpeaking(failedAttempts = 0, sttAvailable = true, micPermissionDenied = true))
    }
}
