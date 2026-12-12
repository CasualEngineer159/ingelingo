package cz.ingelingo.app.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

/** Displays dialogs for available updates, download progress, install permission, and update errors. */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    currentVersionName: String,
    onConfirmUpdate: (AppReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallSettings: () -> Unit
) {
    when (state) {
        is UpdateUiState.UpdateAvailable -> {
            val release = state.release
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Dostupná nová verze") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "Aktuální verze: $currentVersionName\nNová verze: ${release.versionName}" +
                                formatSizeSuffix(release.apkSizeBytes)
                        )
                        if (release.releaseNotes.isNotBlank()) {
                            Text(
                                text = "Co je nového:",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = release.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "Chceš aplikaci automaticky stáhnout a aktualizovat? Tvůj postup zůstane zachován.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { onConfirmUpdate(release) }) {
                        Text("Aktualizovat")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Později")
                    }
                }
            )
        }

        is UpdateUiState.Downloading -> {
            val progress = state.progress
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Stahuji aktualizaci ${state.release.versionName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${(progress * 100).roundToInt()} %")
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Stahování probíhá…")
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onCancelDownload) {
                        Text("Zrušit")
                    }
                }
            )
        }

        is UpdateUiState.NeedsInstallPermission -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Povolení instalace") },
                text = {
                    Text(
                        "Pro instalaci stažené aktualizace povol v nastavení Androidu volbu „Instalovat neznámé aplikace“ pro IngeLingo. Po návratu se instalace spustí automaticky."
                    )
                },
                confirmButton = {
                    Button(onClick = onOpenInstallSettings) {
                        Text("Otevřít nastavení")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Zrušit")
                    }
                }
            )
        }

        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Chyba aktualizace") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Zavřít")
                    }
                }
            )
        }

        UpdateUiState.Idle,
        UpdateUiState.Checking,
        UpdateUiState.UpToDate -> Unit
    }
}

private fun formatSizeSuffix(sizeBytes: Long): String {
    if (sizeBytes <= 0L) return ""
    val mb = sizeBytes / (1024.0 * 1024.0)
    return String.format(Locale.forLanguageTag("cs-CZ"), " (%.1f MB)", mb)
}
