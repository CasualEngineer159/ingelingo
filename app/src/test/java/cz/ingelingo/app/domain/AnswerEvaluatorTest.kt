package cz.ingelingo.app.domain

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
    fun flagsAsciiUmlautsAndEszettAsAlmostCorrect() {
        val eszettResult = AnswerEvaluator.evaluate(
            "heisse",
            listOf("heiße")
        )
        assertTrue(eszettResult is EvaluationResult.AlmostCorrect)

        val umlautResult = AnswerEvaluator.evaluate(
            "Sie kommt aus Oesterreich",
            listOf("Sie kommt aus Österreich")
        )
        assertTrue(umlautResult is EvaluationResult.AlmostCorrect)

        val wrongCaseUmlaut = AnswerEvaluator.evaluate(
            "Sie kommt aus oesterreich",
            listOf("Sie kommt aus Österreich")
        )
        assertTrue(wrongCaseUmlaut is EvaluationResult.Incorrect)
    }
}
