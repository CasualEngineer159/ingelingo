package cz.ingelingo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cz.ingelingo.app.ui.theme.IngeLingoTheme
import cz.ingelingo.app.update.ApkInstaller
import cz.ingelingo.app.update.AppReleaseInfo
import cz.ingelingo.app.update.GitHubUpdateClient
import cz.ingelingo.app.update.UpdateDialog
import cz.ingelingo.app.update.UpdateUiState
import cz.ingelingo.app.update.VersionComparator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IngeLingoTheme {
                IngeLingoHomeScreen()
            }
        }
    }
}

@Composable
fun IngeLingoHomeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val updateClient = remember { GitHubUpdateClient() }

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun checkForUpdates(silentOnError: Boolean) {
        if (updateState is UpdateUiState.Checking || updateState is UpdateUiState.Downloading) {
            return
        }
        scope.launch {
            updateState = UpdateUiState.Checking
            try {
                val release = updateClient.fetchLatestRelease()
                updateState = if (release != null &&
                    VersionComparator.isNewer(release.versionName, BuildConfig.VERSION_NAME)
                ) {
                    UpdateUiState.UpdateAvailable(release)
                } else {
                    UpdateUiState.UpToDate
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                updateState = if (silentOnError) {
                    UpdateUiState.Idle
                } else {
                    UpdateUiState.Error(
                        e.localizedMessage ?: "Nepodařilo se zkontrolovat aktualizace."
                    )
                }
            }
        }
    }

    fun startDownloadAndInstall(release: AppReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            updateState = UpdateUiState.Downloading(release, progress = null)
            try {
                val destination = File(
                    ApkInstaller.updatesDirectory(context),
                    "IngeLingo-${release.tagName}.apk"
                )
                val downloadedFile = updateClient.downloadApk(
                    url = release.apkDownloadUrl,
                    destination = destination,
                    onProgress = { progress ->
                        updateState = UpdateUiState.Downloading(release, progress)
                    }
                )
                if (ApkInstaller.canInstallPackages(context)) {
                    updateState = UpdateUiState.Idle
                    ApkInstaller.installApk(context, downloadedFile)
                } else {
                    updateState = UpdateUiState.NeedsInstallPermission(release, downloadedFile)
                }
            } catch (ce: CancellationException) {
                updateState = UpdateUiState.Idle
                throw ce
            } catch (e: Exception) {
                updateState = UpdateUiState.Error(
                    e.localizedMessage ?: "Stahování aktualizace selhalo."
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        ApkInstaller.cleanupOldUpdates(context)
        checkForUpdates(silentOnError = true)
    }

    val latestState by rememberUpdatedState(updateState)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pending = latestState as? UpdateUiState.NeedsInstallPermission
                if (pending != null && ApkInstaller.canInstallPackages(context)) {
                    updateState = UpdateUiState.Idle
                    ApkInstaller.installApk(context, pending.apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        HomeContent(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            updateState = updateState,
            onCheckUpdatesClick = { checkForUpdates(silentOnError = false) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp)
        )
    }

    UpdateDialog(
        state = updateState,
        currentVersionName = BuildConfig.VERSION_NAME,
        onConfirmUpdate = { release -> startDownloadAndInstall(release) },
        onDismiss = { updateState = UpdateUiState.Idle },
        onCancelDownload = {
            downloadJob?.cancel()
            downloadJob = null
            updateState = UpdateUiState.Idle
        },
        onOpenInstallSettings = { ApkInstaller.openUnknownSourcesSettings(context) }
    )
}

@Composable
private fun HomeContent(
    versionName: String,
    versionCode: Int,
    updateState: UpdateUiState,
    onCheckUpdatesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "IngeLingo",
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Němčina pro strojaře (ČVUT FS)",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Verze $versionName (build $versionCode)",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        val statusText = when (updateState) {
            UpdateUiState.Checking -> "Kontroluji aktualizace…"
            UpdateUiState.UpToDate -> "Aplikace je aktuální."
            is UpdateUiState.UpdateAvailable -> "Je dostupná nová verze ${updateState.release.versionName}."
            is UpdateUiState.Downloading -> "Stahuji aktualizaci…"
            is UpdateUiState.NeedsInstallPermission -> "Čekám na povolení instalace."
            is UpdateUiState.Error -> "Kontrola aktualizací se nezdařila."
            UpdateUiState.Idle -> ""
        }
        if (statusText.isNotEmpty()) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onCheckUpdatesClick,
            enabled = updateState !is UpdateUiState.Checking &&
                updateState !is UpdateUiState.Downloading
        ) {
            Text("Zkontrolovat aktualizace")
        }
    }
}

@Preview(showBackground = true)
@Composable
fun IngeLingoHomePreview() {
    IngeLingoTheme {
        HomeContent(
            versionName = "0.1.1",
            versionCode = 2,
            updateState = UpdateUiState.UpToDate,
            onCheckUpdatesClick = {},
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        )
    }
}
