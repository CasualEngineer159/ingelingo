package cz.ingelingo.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.BuildConfig
import cz.ingelingo.app.data.local.MountainNavigationMode
import cz.ingelingo.app.data.local.UserSettings
import cz.ingelingo.app.update.UpdateUiState

/** Application settings screen: daily goal, mountain navigation, sound/haptics, and update check. */
@Composable
fun SettingsScreen(
    settings: UserSettings,
    updateState: UpdateUiState,
    onDailyGoalChange: (Int) -> Unit,
    onMountainNavModeChange: (MountainNavigationMode) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Nastavení",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            SettingsCard(title = "Denní cíl XP") {
                val goals = listOf(20, 50, 100)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    goals.forEach { goal ->
                        FilterChip(
                            selected = settings.dailyXpGoal == goal,
                            onClick = { onDailyGoalChange(goal) },
                            label = { Text("$goal XP") }
                        )
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Orientace na hoře") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MountainNavigationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.mountainNavigationMode == mode,
                            onClick = { onMountainNavModeChange(mode) },
                            label = { Text(mode.labelCs) }
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = settings.mountainNavigationMode.descriptionCs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Odezva při cvičení") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Zvukové efekty", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.soundEnabled,
                        onCheckedChange = onSoundChange
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vibrace (haptika)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onHapticsChange
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Aplikace a aktualizace") {
                Text(
                    text = "Verze ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (BuildConfig.DEBUG) {
                    Text(
                        text = "Izolovaný debug build (${BuildConfig.APPLICATION_ID}). Kontrola release aktualizací je vypnuta, aby nezasahovala do hlavní verze.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val statusLabel = when (updateState) {
                        UpdateUiState.Checking -> "Kontroluji dostupnost nové verze…"
                        UpdateUiState.UpToDate -> "Máš nejnovější verzi aplikace."
                        is UpdateUiState.UpdateAvailable -> "Dostupná aktualizace: ${updateState.release.versionName}"
                        is UpdateUiState.Downloading -> "Stahuji aktualizaci…"
                        is UpdateUiState.NeedsInstallPermission -> "Čekám na povolení instalace."
                        is UpdateUiState.Error -> "Kontrola aktualizací selhala."
                        UpdateUiState.Idle -> "Aktualizace jsou kontrolovány automaticky přes GitHub Releases."
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onCheckUpdates,
                        enabled = updateState !is UpdateUiState.Checking &&
                            updateState !is UpdateUiState.Downloading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Zkontrolovat aktualizace")
                    }
                }
            }
        }

        item {
            SettingsCard(title = "O aplikaci") {
                Text(
                    text = "Vlastní low-poly 3D model alpské hory vytvořený v Blenderu přímo pro IngeLingo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
