package cz.ingelingo.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal fun formatCountdownConfirmLabel(confirmLabel: String, remainingSeconds: Int): String =
    if (remainingSeconds > 0) "$confirmLabel ($remainingSeconds s)" else confirmLabel

/**
 * Confirmation dialog with a mandatory countdown timer before critical or irreversible
 * actions can be confirmed. Dismissing/cancelling is always immediately available.
 */
@Composable
fun CountdownConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Zrušit",
    countdownSeconds: Int = 5,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalSeconds = countdownSeconds.coerceAtLeast(0)
    var remaining by remember(totalSeconds) { mutableIntStateOf(totalSeconds) }

    LaunchedEffect(totalSeconds) {
        while (remaining > 0) {
            delay(1000L)
            remaining--
        }
    }

    val confirmButtonText = formatCountdownConfirmLabel(confirmLabel, remaining)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                if (totalSeconds > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { 1f - remaining.toFloat() / totalSeconds.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = if (remaining > 0) {
                                "Čas na promyšlení: $remaining s"
                            } else {
                                "Teď můžeš akci potvrdit."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isDestructive) {
                Button(
                    onClick = onConfirm,
                    enabled = remaining == 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(confirmButtonText)
                }
            } else {
                TextButton(
                    onClick = onConfirm,
                    enabled = remaining == 0
                ) {
                    Text(confirmButtonText)
                }
            }
        },
        dismissButton = {
            if (isDestructive) {
                OutlinedButton(onClick = onDismiss) {
                    Text(dismissLabel)
                }
            } else {
                Button(onClick = onDismiss) {
                    Text(dismissLabel)
                }
            }
        }
    )
}
