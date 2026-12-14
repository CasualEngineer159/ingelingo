package cz.ingelingo.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.BuildConfig
import cz.ingelingo.app.data.local.MountainNavigationMode
import cz.ingelingo.app.data.local.UserSettings
import cz.ingelingo.app.domain.AppErrorLogger
import cz.ingelingo.app.domain.SkyTheme
import cz.ingelingo.app.ui.common.CountdownConfirmDialog
import cz.ingelingo.app.update.UpdateUiState

/** Application settings screen: daily goal, mountain view/sky, feedback, optional AI judge, and Debug Simulator. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    currentStreak: Int,
    todayIso: String,
    pendingFeedbackCount: Int,
    updateState: UpdateUiState,
    onDailyGoalChange: (Int) -> Unit,
    onMountainNavModeChange: (MountainNavigationMode) -> Unit,
    onSkyThemeChange: (SkyTheme) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onWorkerUrlSave: (String) -> Unit,
    onFlushPendingFeedback: () -> Unit,
    onSyncOverrides: () -> Unit,
    onOpenFeedbackDialog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDebugAddDays: (Int) -> Unit,
    onDebugSeedStreak: (Int) -> Unit,
    onDebugForceL1Decayed: () -> Unit,
    onDebugResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var workerDraft by remember(settings.workerBaseUrl) { mutableStateOf(settings.workerBaseUrl) }
    var showResetProgressConfirm by remember { mutableStateOf(false) }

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
            SettingsCard(title = "Denní cíl XP (podmínka série)") {
                val goals = listOf(25 to "Pohodový 25 XP", 50 to "Standardní 50 XP", 100 to "Intenzivní 100 XP")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    goals.forEach { (goal, label) ->
                        FilterChip(
                            selected = settings.dailyXpGoal == goal,
                            onClick = { onDailyGoalChange(goal) },
                            label = { Text(label) }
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
            SettingsCard(title = "Motiv oblohy 3D hory") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkyTheme.entries.forEach { sky ->
                        val unlocked = BuildConfig.DEBUG || currentStreak >= sky.requiredStreak
                        FilterChip(
                            selected = settings.skyTheme == sky,
                            onClick = { if (unlocked) onSkyThemeChange(sky) },
                            enabled = unlocked,
                            label = {
                                Text(
                                    if (unlocked || sky.requiredStreak == 0) sky.labelCs
                                    else "${sky.labelCs} (${sky.requiredStreak}d)"
                                )
                            }
                        )
                    }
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
            SettingsCard(title = "Zpětná vazba & odpovědi") {
                Text(
                    text = "Pokud narazíš na chybu nebo neuznanou odpověď, stačí krátce napsat, co se stalo — odešle se to automaticky bez přihlašování.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOpenFeedbackDialog,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Nahlásit chybu")
                }
                if (pendingFeedbackCount > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onFlushPendingFeedback,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Odeslat čekající hlášení ($pendingFeedbackCount)")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onSyncOverrides,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Obnovit uznávané odpovědi")
                }
            }
        }

        item {
            SettingsCard(title = "AI rozhodčí sporných odpovědí (volitelné)") {
                Text(
                    text = "Slouží výhradně pro okamžité AI posouzení sporné odpovědi během cvičení. Hlášení chyb funguje nezávisle bez něj.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = workerDraft,
                    onValueChange = { workerDraft = it },
                    singleLine = true,
                    label = { Text("Cloudflare Worker URL (nepovinné)") },
                    placeholder = { Text("https://ingelingo-worker.workers.dev") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onWorkerUrlSave(workerDraft)
                        Toast.makeText(context, "URL AI rozhodčího uložena", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Uložit URL")
                }
            }
        }

        if (BuildConfig.DEBUG) {
            item {
                SettingsCard(title = "Debug Simulátor mechanik") {
                    Text(
                        text = "Simulovaný posun času: +${settings.debugDayOffset} dní (dnes = $todayIso) · Série: ${currentStreak}d · Bivaky: ${settings.bivakTokens}/5",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onDebugAddDays(1) }) { Text("+1 den") }
                        OutlinedButton(onClick = { onDebugAddDays(3) }) { Text("+3 dny") }
                        OutlinedButton(onClick = { onDebugAddDays(15) }) { Text("+15 dní") }
                        OutlinedButton(onClick = { onDebugAddDays(-settings.debugDayOffset) }) { Text("Reset času") }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onDebugSeedStreak(7) }) { Text("Streak 7d") }
                        OutlinedButton(onClick = { onDebugSeedStreak(14) }) { Text("Streak 14d") }
                        OutlinedButton(onClick = { onDebugSeedStreak(21) }) { Text("Streak 21d") }
                        OutlinedButton(
                            onClick = {
                                AppErrorLogger.record("DebugSim", "Testovací chyba pro ověření error logu v reportu")
                                Toast.makeText(context, "Chyba zapsána do logu", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text("Simulovat chybu v logu") }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onDebugForceL1Decayed,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Nastavit L1 na odrolené Zlato (+ odemkne L2)")
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Správa dat") {
                Text(
                    text = "Veškerý postup je uložený lokálně v tomto telefonu. Smazáním začneš od nuly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showResetProgressConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Smazat veškerý postup")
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

    if (showResetProgressConfirm) {
        CountdownConfirmDialog(
            title = "Smazat veškerý postup?",
            message = "Tato akce nevratně vymaže všechny splněné lekce, úrovně vlajek a stanů, získané XP, denní sérii, bivaky i uložené chyby. Opravdu chceš začít úplně od nuly?",
            confirmLabel = "Smazat postup",
            dismissLabel = "Zrušit",
            countdownSeconds = 5,
            isDestructive = true,
            onConfirm = {
                showResetProgressConfirm = false
                onDebugResetAll()
            },
            onDismiss = { showResetProgressConfirm = false }
        )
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
