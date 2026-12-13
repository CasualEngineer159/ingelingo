package cz.ingelingo.app.domain

sealed interface EvaluationResult {
    data class Correct(val matchedAnswer: String) : EvaluationResult
    data class AlmostCorrect(val expectedAnswer: String, val hintCs: String) : EvaluationResult
    data class Incorrect(val expectedAnswer: String, val reasonCs: String? = null) : EvaluationResult
}

/**
 * Evaluates typed German/Czech answers with exam-level strictness:
 * - case, endings, and articles must match;
 * - supports compact answer templates `(opt1|opt2)` and `[optional]` plus external overrides;
 * - extra whitespace and trailing punctuation (.!?) are tolerated;
 * - ASCII digraphs (ae/oe/ue/ss) instead of ä/ö/ü/ß are flagged as AlmostCorrect in Bronze/Silver,
 *   or rejected as Incorrect when [strictUmlauts] is true (Gold, Tent, Test-out).
 */
object AnswerEvaluator {

    private const val MAX_EXPANSIONS_PER_PATTERN = 128
    private val whitespaceRegex = Regex("\\s+")
    private val spaceBeforePunctRegex = Regex("\\s+([,;:.!?])")
    private val trailingPunctuationRegex = Regex("[.!?]+$")
    private val leadingPunctuationRegex = Regex("^[,;:\\s]+")

    fun expandTemplates(patterns: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (pattern in patterns) {
            expandSingle(pattern).forEach { expanded ->
                val cleaned = cleanExpanded(expanded)
                if (cleaned.isNotEmpty()) {
                    out.add(cleaned)
                }
            }
        }
        return out.toList()
    }

    fun evaluate(
        userInput: String,
        acceptableAnswers: List<String>,
        extraOverrides: List<String> = emptyList(),
        strictUmlauts: Boolean = false
    ): EvaluationResult {
        val mergedPatterns = if (extraOverrides.isEmpty()) {
            acceptableAnswers
        } else {
            acceptableAnswers + extraOverrides
        }
        require(mergedPatterns.isNotEmpty()) { "acceptableAnswers must not be empty" }

        val candidates = expandTemplates(mergedPatterns).ifEmpty { mergedPatterns }
        val normalizedInput = normalize(userInput)
        if (normalizedInput.isEmpty()) {
            return EvaluationResult.Incorrect(candidates.first())
        }

        for (candidate in candidates) {
            if (normalizedInput == normalize(candidate)) {
                return EvaluationResult.Correct(candidate)
            }
        }

        val foldedInput = foldUmlauts(normalizedInput)
        for (candidate in candidates) {
            val normalizedCandidate = normalize(candidate)
            if (foldedInput == foldUmlauts(normalizedCandidate)) {
                return if (strictUmlauts) {
                    EvaluationResult.Incorrect(
                        expectedAnswer = candidate,
                        reasonCs = "Ve Zlaté úrovni a ve stanu je nutné psát přesně přehlásky a ß (ä, ö, ü, ß)."
                    )
                } else {
                    EvaluationResult.AlmostCorrect(
                        expectedAnswer = candidate,
                        hintCs = "Pozor na přehlásky a ostré s (ä, ö, ü, ß). Použij lištu znaků nad klávesnicí."
                    )
                }
            }
        }

        return EvaluationResult.Incorrect(candidates.first())
    }

    private fun expandSingle(pattern: String): List<String> {
        val firstParen = pattern.indexOf('(')
        val firstBracket = pattern.indexOf('[')
        val openIdx = when {
            firstParen == -1 && firstBracket == -1 -> return listOf(pattern)
            firstParen == -1 -> firstBracket
            firstBracket == -1 -> firstParen
            else -> minOf(firstParen, firstBracket)
        }
        val openChar = pattern[openIdx]
        val closeChar = if (openChar == '(') ')' else ']'
        val closeIdx = findMatchingDelimiter(pattern, openIdx, openChar, closeChar)
            ?: return listOf(pattern)

        val prefix = pattern.substring(0, openIdx)
        val inner = pattern.substring(openIdx + 1, closeIdx)
        val suffix = pattern.substring(closeIdx + 1)

        val innerOptions: List<String> = if (openChar == '(') {
            splitTopLevelAlternatives(inner).flatMap { expandSingle(it) }
        } else {
            // Optional block: both omitted and included alternatives
            val expandedInner = splitTopLevelAlternatives(inner).flatMap { expandSingle(it) }
            listOf("") + expandedInner
        }

        val suffixExpansions = expandSingle(suffix)
        val results = ArrayList<String>(
            (innerOptions.size * suffixExpansions.size).coerceAtMost(MAX_EXPANSIONS_PER_PATTERN)
        )
        for (opt in innerOptions) {
            for (suf in suffixExpansions) {
                if (results.size >= MAX_EXPANSIONS_PER_PATTERN) return results
                results.add(prefix + opt + suf)
            }
        }
        return results
    }

    private fun findMatchingDelimiter(text: String, start: Int, openCh: Char, closeCh: Char): Int? {
        var depthParen = 0
        var depthBracket = 0
        for (i in start until text.length) {
            when (text[i]) {
                '(' -> depthParen++
                ')' -> {
                    depthParen--
                    if (closeCh == ')' && depthParen == 0 && depthBracket == 0) return i
                }
                '[' -> depthBracket++
                ']' -> {
                    depthBracket--
                    if (closeCh == ']' && depthBracket == 0 && depthParen == 0) return i
                }
            }
        }
        return null
    }

    private fun splitTopLevelAlternatives(text: String): List<String> {
        val parts = ArrayList<String>()
        var depthParen = 0
        var depthBracket = 0
        var lastSplit = 0
        for (i in text.indices) {
            when (text[i]) {
                '(' -> depthParen++
                ')' -> depthParen--
                '[' -> depthBracket++
                ']' -> depthBracket--
                '|' -> if (depthParen == 0 && depthBracket == 0) {
                    parts.add(text.substring(lastSplit, i))
                    lastSplit = i + 1
                }
            }
        }
        parts.add(text.substring(lastSplit))
        return parts
    }

    private fun cleanExpanded(raw: String): String {
        return raw
            .replace(whitespaceRegex, " ")
            .replace(spaceBeforePunctRegex, "$1")
            .replace(leadingPunctuationRegex, "")
            .trim()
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
