package cz.ingelingo.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cz.ingelingo.app.AppContainer
import cz.ingelingo.app.BuildConfig
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.local.UserSettings
import cz.ingelingo.app.data.model.GrammarSection
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.data.repository.SUMMIT_ALTITUDE_METERS
import cz.ingelingo.app.domain.PronunciationSpeaker
import cz.ingelingo.app.ui.learn.MountainMapScreen
import cz.ingelingo.app.ui.practice.PracticeScreen
import cz.ingelingo.app.ui.reference.GrammarDetailDialog
import cz.ingelingo.app.ui.reference.ReferenceScreen
import cz.ingelingo.app.ui.session.SessionMode
import cz.ingelingo.app.ui.session.SessionScreen
import cz.ingelingo.app.ui.settings.SettingsScreen
import cz.ingelingo.app.ui.theme.IngeLingoTheme
import cz.ingelingo.app.update.ApkInstaller
import cz.ingelingo.app.update.AppReleaseInfo
import cz.ingelingo.app.update.UpdateDialog
import cz.ingelingo.app.update.UpdateUiState
import cz.ingelingo.app.update.VersionComparator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private enum class MainTab(val label: String, val icon: ImageVector) {
    LEARN("Výstup na horu", Icons.Filled.Terrain),
    PRACTICE("Procvičování", Icons.Filled.FitnessCenter),
    REFERENCE("Slovník a gramatika", Icons.AutoMirrored.Filled.MenuBook),
    SETTINGS("Nastavení", Icons.Filled.Settings)
}

/** Root Compose application shell with top-left navigation drawer, mountain map, and exercise sessions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngeLingoApp(container: AppContainer) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settings by container.settingsRepository.settings.collectAsState(initial = UserSettings())
    val catalog = remember { container.contentRepository.loadCatalog() }
    val availableLessonsList = remember { container.contentRepository.getAvailableLessons() }
    val loadedLessonsMap = remember(availableLessonsList) {
        availableLessonsList.associateBy { it.id }
    }
    val allVocabulary = remember { container.contentRepository.getAllVocabulary() }
    val allGrammar = remember { container.contentRepository.getAllGrammar() }

    val emptyProgress = remember {
        DashboardProgress(
            totalXp = 0,
            todayXp = 0,
            currentStreak = 0,
            subchapterProgress = emptyMap(),
            unlockedLessonIds = setOf("lesson_01"),
            unlockedSubchapterIds = setOf("l01_a"),
            completedSubchapterIds = emptySet(),
            dueMistakesCount = 0,
            totalMistakesCount = 0,
            currentAltitudeMeters = 0,
            summitAltitudeMeters = SUMMIT_ALTITUDE_METERS,
            completedPassesTotal = 0,
            totalCoursePasses = 240
        )
    }
    val progress by remember(catalog, loadedLessonsMap) {
        container.progressRepository.observeDashboardProgress(catalog, loadedLessonsMap)
    }.collectAsState(initial = emptyProgress)

    val speaker = remember { PronunciationSpeaker(context) }
    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }

    var currentTab by remember { mutableStateOf(MainTab.LEARN) }
    var activeSession by remember { mutableStateOf<SessionMode?>(null) }
    var activeGrammar by remember { mutableStateOf<GrammarSection?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun checkForUpdates(silentOnError: Boolean) {
        if (BuildConfig.DEBUG) return
        if (updateState is UpdateUiState.Checking || updateState is UpdateUiState.Downloading) {
            return
        }
        scope.launch {
            updateState = UpdateUiState.Checking
            try {
                val release = container.updateClient.fetchLatestRelease()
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
                val downloadedFile = container.updateClient.downloadApk(
                    url = release.apkDownloadUrl,
                    destination = destination,
                    onProgress = { progressValue ->
                        updateState = UpdateUiState.Downloading(release, progressValue)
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
        if (!BuildConfig.DEBUG) {
            checkForUpdates(silentOnError = true)
        }
    }

    val latestUpdateState by rememberUpdatedState(updateState)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pending = latestUpdateState as? UpdateUiState.NeedsInstallPermission
                if (pending != null && ApkInstaller.canInstallPackages(context)) {
                    updateState = UpdateUiState.Idle
                    ApkInstaller.installApk(context, pending.apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    IngeLingoTheme(themeMode = ThemeMode.LIGHT) {
        val session = activeSession
        if (session != null) {
            SessionScreen(
                mode = session,
                themeMode = ThemeMode.LIGHT,
                soundEnabled = settings.soundEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                onExerciseMistake = { item ->
                    scope.launch {
                        container.progressRepository.recordMistake(
                            exerciseId = item.exercise.id,
                            lessonId = item.lessonId,
                            subchapterId = item.subchapterId
                        )
                    }
                },
                onMistakeReviewResult = { exerciseId, wasCorrect ->
                    scope.launch {
                        container.progressRepository.recordMistakeReviewed(exerciseId, wasCorrect)
                    }
                },
                onOpenGrammar = { grammarId ->
                    activeGrammar = container.contentRepository.findGrammar(grammarId)
                },
                onFinish = { outcome ->
                    scope.launch {
                        when (val m = outcome.mode) {
                            is SessionMode.Subchapter -> {
                                container.progressRepository.recordPassCompletion(
                                    lessonId = m.lesson.id,
                                    subchapterId = m.subchapter.id,
                                    passNumber = m.pass.passNumber,
                                    xpEarned = outcome.xpEarned,
                                    accuracyPercent = outcome.accuracyPercent
                                )
                            }
                            is SessionMode.TestOut -> {
                                if (outcome.passedTestOut) {
                                    container.progressRepository.recordTestOutPassed(
                                        lesson = m.lesson,
                                        xpEarned = outcome.xpEarned,
                                        accuracyPercent = outcome.accuracyPercent
                                    )
                                } else {
                                    container.progressRepository.addDailyXp(outcome.xpEarned)
                                }
                            }
                            is SessionMode.MistakeReview -> {
                                container.progressRepository.addDailyXp(outcome.xpEarned)
                            }
                        }
                    }
                    activeSession = null
                },
                onAbort = { activeSession = null }
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = currentTab != MainTab.LEARN,
                drawerContent = {
                    ModalDrawerSheet {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                            Text(
                                text = if (BuildConfig.DEBUG) "IngeLingo Debug" else "IngeLingo",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Výška ${progress.currentAltitudeMeters} / ${progress.summitAltitudeMeters} m · ${progress.totalXp} XP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        MainTab.entries.forEach { tab ->
                            NavigationDrawerItem(
                                label = { Text(tab.label) },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                selected = currentTab == tab,
                                onClick = {
                                    currentTab = tab
                                    scope.launch { drawerState.close() }
                                },
                                badge = if (tab == MainTab.PRACTICE && progress.dueMistakesCount > 0) {
                                    { Text("${progress.dueMistakesCount}") }
                                } else null,
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }
                    }
                }
            ) {
                if (currentTab == MainTab.LEARN) {
                    MountainMapScreen(
                        catalog = catalog,
                        loadedLessons = loadedLessonsMap,
                        progress = progress,
                        dailyXpGoal = settings.dailyXpGoal,
                        navigationMode = settings.mountainNavigationMode,
                        themeMode = ThemeMode.LIGHT,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onStartPass = { lesson, sub, pass ->
                            activeSession = SessionMode.Subchapter(lesson, sub, pass)
                        },
                        onStartTestOut = { lesson ->
                            val items = container.contentRepository.buildTestOutExercises(lesson.id)
                            if (items.isNotEmpty()) {
                                activeSession = SessionMode.TestOut(lesson, items)
                            }
                        }
                    )
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        topBar = {
                            TopAppBar(
                                title = { Text(currentTab.label) },
                                navigationIcon = {
                                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                        Icon(Icons.Filled.Menu, contentDescription = "Otevřít menu")
                                    }
                                }
                            )
                        }
                    ) { innerPadding ->
                        val contentModifier = Modifier.padding(innerPadding)
                        when (currentTab) {
                            MainTab.PRACTICE -> {
                                PracticeScreen(
                                    dueMistakesCount = progress.dueMistakesCount,
                                    totalMistakesCount = progress.totalMistakesCount,
                                    onStartMistakeReview = {
                                        scope.launch {
                                            val due = container.progressRepository.getDueMistakes()
                                            val items = due.mapNotNull {
                                                container.contentRepository.findExercise(it.exerciseId)
                                            }
                                            if (items.isNotEmpty()) {
                                                activeSession = SessionMode.MistakeReview(items)
                                            }
                                        }
                                    },
                                    modifier = contentModifier
                                )
                            }
                            MainTab.REFERENCE -> {
                                ReferenceScreen(
                                    vocabulary = allVocabulary,
                                    grammarSections = allGrammar,
                                    onSpeakGerman = { text -> speaker.speak(text) },
                                    onOpenGrammar = { section -> activeGrammar = section },
                                    modifier = contentModifier
                                )
                            }
                            MainTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    updateState = updateState,
                                    onDailyGoalChange = { goal ->
                                        scope.launch { container.settingsRepository.setDailyXpGoal(goal) }
                                    },
                                    onMountainNavModeChange = { mode ->
                                        scope.launch { container.settingsRepository.setMountainNavigationMode(mode) }
                                    },
                                    onSoundChange = { enabled ->
                                        scope.launch { container.settingsRepository.setSoundEnabled(enabled) }
                                    },
                                    onHapticsChange = { enabled ->
                                        scope.launch { container.settingsRepository.setHapticsEnabled(enabled) }
                                    },
                                    onCheckUpdates = { checkForUpdates(silentOnError = false) },
                                    modifier = contentModifier
                                )
                            }
                            MainTab.LEARN -> Unit
                        }
                    }
                }
            }
        }

        activeGrammar?.let { section ->
            GrammarDetailDialog(
                section = section,
                onDismiss = { activeGrammar = null }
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
}
