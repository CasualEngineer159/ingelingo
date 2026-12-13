package cz.ingelingo.app.ui.common

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.BuildConfig
import cz.ingelingo.app.domain.AppErrorLogger
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class FeedbackPayload(
    val reportType: String,
    val appVersion: String,
    val deviceInfo: String,
    val lessonId: String? = null,
    val subchapterId: String? = null,
    val tier: String? = null,
    val exerciseId: String? = null,
    val prompt: String? = null,
    val expectedAnswers: List<String> = emptyList(),
    val userInput: String? = null,
    val aiJudgeVerdict: String? = null,
    val manualOverrideUsed: Boolean = false,
    val userComment: String = ""
)

private val feedbackJson = Json {
    prettyPrint = true
    encodeDefaults = true
}

fun buildFeedbackPayloadJson(
    reportType: String,
    lessonId: String? = null,
    subchapterId: String? = null,
    tier: String? = null,
    exerciseId: String? = null,
    prompt: String? = null,
    expectedAnswers: List<String> = emptyList(),
    userInput: String? = null,
    aiJudgeVerdict: String? = null,
    manualOverrideUsed: Boolean = false,
    userComment: String = ""
): String = feedbackJson.encodeToString(
    FeedbackPayload(
        reportType = reportType,
        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}",
        lessonId = lessonId,
        subchapterId = subchapterId,
        tier = tier,
        exerciseId = exerciseId,
        prompt = prompt,
        expectedAnswers = expectedAnswers,
        userInput = userInput,
        aiJudgeVerdict = aiJudgeVerdict,
        manualOverrideUsed = manualOverrideUsed,
        userComment = userComment
    )
)

/**
 * Simple single-field feedback dialog for end users: only asks "Co se stalo?",
 * while JSON diagnostic context and error/crash log are attached silently in the background.
 */
@Composable
fun FeedbackDialog(
    initialReportType: String,
    lessonId: String? = null,
    subchapterId: String? = null,
    tier: String? = null,
    exerciseId: String? = null,
    prompt: String? = null,
    expectedAnswers: List<String> = emptyList(),
    userInput: String? = null,
    aiJudgeVerdict: String? = null,
    manualOverrideUsed: Boolean = false,
    onSubmit: (reportType: String, popis: String, payloadJson: String, errorLog: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var comment by remember { mutableStateOf("") }
    val recentErrorLog = remember { AppErrorLogger.collectRecentLog(context).orEmpty() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialReportType == "answer-report") {
                    "Nahlásit neuznanou odpověď"
                } else {
                    "Nahlásit chybu"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Napiš nám, co se stalo. Technické údaje se přiloží automaticky na pozadí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Co se stalo?") },
                    placeholder = {
                        Text(
                            if (initialReportType == "answer-report") {
                                "Např. proč by měla být tato odpověď uznána…"
                            } else {
                                "Popiš krátce chybu nebo problém…"
                            }
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = comment.trim().ifBlank {
                        if (initialReportType == "answer-report") {
                            "Uživatel nahlásil neuznanou odpověď."
                        } else {
                            "Uživatel nahlásil chybu bez dalšího textu."
                        }
                    }
                    val payload = buildFeedbackPayloadJson(
                        reportType = initialReportType,
                        lessonId = lessonId,
                        subchapterId = subchapterId,
                        tier = tier,
                        exerciseId = exerciseId,
                        prompt = prompt,
                        expectedAnswers = expectedAnswers,
                        userInput = userInput,
                        aiJudgeVerdict = aiJudgeVerdict,
                        manualOverrideUsed = manualOverrideUsed,
                        userComment = trimmed
                    )
                    onSubmit(initialReportType, trimmed, payload, recentErrorLog)
                }
            ) {
                Text("Odeslat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zavřít")
            }
        }
    )
}
