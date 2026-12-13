package cz.ingelingo.app.data.remote

import cz.ingelingo.app.domain.AppErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
data class AnswerJudgeRequest(
    val exerciseId: String,
    val promptCs: String,
    val sourceText: String? = null,
    val expectedAnswers: List<String>,
    val userInput: String,
    val direction: String? = null,
    val strictUmlauts: Boolean = false
)

@Serializable
data class QueuedFormSubmission(
    val popis: String,
    val payloadJson: String,
    val errorLog: String
)

@Serializable
private data class WorkerJudgeResponse(
    val accepted: Boolean = false,
    val reasonCs: String = ""
)

sealed interface AnswerJudgeVerdict {
    data class Approved(val reasonCs: String) : AnswerJudgeVerdict
    data class Rejected(val reasonCs: String) : AnswerJudgeVerdict
    data class Unavailable(val reasonCs: String) : AnswerJudgeVerdict
}

/**
 * HTTP client for:
 * - direct anonymous feedback submission via Google Form (`formResponse`),
 * - silent syncing of `answer_overrides.json` from GitHub,
 * - optional real-time AI answer judge (Cloudflare Worker).
 */
class FeedbackAndJudgeClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun submitToGoogleForm(
        popis: String,
        payloadJson: String,
        errorLog: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val formBody = buildGoogleFormEncodedBody(
                popis = popis,
                payloadJson = payloadJson,
                errorLog = errorLog
            )
            val conn = (URL(GOOGLE_FORM_ACTION_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 10000
                doOutput = true
                instanceFollowRedirects = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            }
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use {
                it.write(formBody)
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                true
            } else {
                AppErrorLogger.record("GoogleFormFeedback", "Google Form returned HTTP $code")
                false
            }
        }.getOrElse { err ->
            AppErrorLogger.record("GoogleFormFeedback", "Failed to post feedback to Google Form", err)
            false
        }
    }

    suspend fun judgeAnswer(
        workerBaseUrl: String,
        request: AnswerJudgeRequest
    ): AnswerJudgeVerdict = withContext(Dispatchers.IO) {
        val base = workerBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) {
            return@withContext AnswerJudgeVerdict.Unavailable(
                "AI rozhodčí není připojen. Můžeš odpověď uznat silou."
            )
        }
        runCatching {
            val conn = (URL("$base/judge-answer").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use {
                it.write(json.encodeToString(request))
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                AppErrorLogger.record("AnswerJudge", "Worker returned HTTP $code")
                return@runCatching AnswerJudgeVerdict.Unavailable("Server vrátil HTTP $code. Lze uznat silou.")
            }
            val parsed = json.decodeFromString<WorkerJudgeResponse>(body)
            if (parsed.accepted) {
                AnswerJudgeVerdict.Approved(
                    parsed.reasonCs.ifBlank { "AI vyhodnotila odpověď jako jazykově správnou." }
                )
            } else {
                AnswerJudgeVerdict.Rejected(
                    parsed.reasonCs.ifBlank { "AI doporučuje tuto odpověď neuznat kvůli chybě." }
                )
            }
        }.getOrElse { err ->
            AppErrorLogger.record("AnswerJudge", "Network/parse failure calling judge-answer", err)
            AnswerJudgeVerdict.Unavailable("Nepodařilo se spojit s AI rozhodčím. Můžeš odpověď uznat silou.")
        }
    }

    suspend fun fetchRemoteOverrides(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(REMOTE_OVERRIDES_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                // Ignore 404 quietly when file has not been pushed to main yet
                if (code != 404) {
                    AppErrorLogger.record("OverridesSync", "GitHub raw returned HTTP $code")
                }
                return@runCatching null
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            body
        }.getOrElse { err ->
            AppErrorLogger.record("OverridesSync", "Failed to fetch remote answer_overrides.json", err)
            null
        }
    }

    companion object {
        const val GOOGLE_FORM_ACTION_URL =
            "https://docs.google.com/forms/d/e/1FAIpQLScg-Fnmz51heYEEj6cLfc5flv80K1axFSzJcwZjuCjrpj3ZhA/formResponse"
        const val ENTRY_POPIS = "entry.1259707156"
        const val ENTRY_JSON = "entry.1724688073"
        const val ENTRY_LOG = "entry.1488453809"

        private const val REMOTE_OVERRIDES_URL =
            "https://raw.githubusercontent.com/CasualEngineer159/ingelingo/main/app/src/main/assets/content/answer_overrides.json"

        fun buildGoogleFormEncodedBody(
            popis: String,
            payloadJson: String,
            errorLog: String
        ): String {
            val cleanLog = errorLog.ifBlank { "(bez chyb v logu)" }
            return "$ENTRY_POPIS=${URLEncoder.encode(popis, "UTF-8")}" +
                "&$ENTRY_JSON=${URLEncoder.encode(payloadJson, "UTF-8")}" +
                "&$ENTRY_LOG=${URLEncoder.encode(cleanLog, "UTF-8")}"
        }
    }
}
