package cz.ingelingo.app.domain

sealed interface EvaluationResult {
    data class Correct(val matchedAnswer: String) : EvaluationResult
    data class AlmostCorrect(val expectedAnswer: String, val hintCs: String) : EvaluationResult
    data class Incorrect(val expectedAnswer: String) : EvaluationResult
}

/**
 * Evaluates typed German/Czech answers with exam-level strictness:
 * case, endings, and articles must match; extra spaces and trailing punctuation are tolerated;
 * ASCII digraphs (ae/oe/ue/ss) instead of ä/ö/ü/ß are flagged as AlmostCorrect.
 */
object AnswerEvaluator {

    private val whitespaceRegex = Regex("\\s+")
    private val trailingPunctuationRegex = Regex("[.!?]+$")

    fun evaluate(userInput: String, acceptableAnswers: List<String>): EvaluationResult {
        require(acceptableAnswers.isNotEmpty()) { "acceptableAnswers must not be empty" }

        val normalizedInput = normalize(userInput)
        if (normalizedInput.isEmpty()) {
            return EvaluationResult.Incorrect(acceptableAnswers.first())
        }

        for (candidate in acceptableAnswers) {
            if (normalizedInput == normalize(candidate)) {
                return EvaluationResult.Correct(candidate)
            }
        }

        val foldedInput = foldUmlauts(normalizedInput)
        for (candidate in acceptableAnswers) {
            val normalizedCandidate = normalize(candidate)
            if (foldedInput == foldUmlauts(normalizedCandidate)) {
                return EvaluationResult.AlmostCorrect(
                    expectedAnswer = candidate,
                    hintCs = "Pozor na přehlásky a ostré s (ä, ö, ü, ß). Použij lištu znaků nad klávesnicí."
                )
            }
        }

        return EvaluationResult.Incorrect(acceptableAnswers.first())
    }

    internal fun normalize(raw: String): String {
        val collapsed = raw.trim().replace(whitespaceRegex, " ")
        return collapsed.replace(trailingPunctuationRegex, "").trimEnd()
    }

    internal fun foldUmlauts(text: String): String =
        buildString(text.length + 4) {
            for (ch in text) {
                when (ch) {
                    'ä' -> append("ae")
                    'ö' -> append("oe")
                    'ü' -> append("ue")
                    'Ä' -> append("Ae")
                    'Ö' -> append("Oe")
                    'Ü' -> append("Ue")
                    'ß' -> append("ss")
                    else -> append(ch)
                }
            }
        }
}
