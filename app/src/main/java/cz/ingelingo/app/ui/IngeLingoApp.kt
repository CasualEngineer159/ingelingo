package cz.ingelingo.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cz.ingelingo.app.AppContainer
import cz.ingelingo.app.BuildConfig
import cz.ingelingo.app.data.local.UserSettings
import cz.ingelingo.app.data.model.GrammarSection
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.domain.PronunciationSpeaker
import cz.ingelingo.app.ui.learn.LearnPathScreen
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
    LEARN("Učení", Icons.Filled.Route),
    PRACTICE("Procvičování", Icons.Filled.FitnessCenter),
    REFERENCE("Přehledy", Icons.AutoMirrored.Filled.MenuBook),
    SETTINGS("Nastavení", Icons.Filled.Settings)
}

/** Root Compose application shell managing navigation, active exercise sessions, and auto-updates. */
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
            dueMistakesCount = 0,
            totalMistakesCount = 0
        )
    }
    val progress by remember(availableLessonsList) {
        container.progressRepository.observeDashboardProgress(availableLessonsList)
    }.collectAsState(initial = emptyProgress)

    val speaker = remember { PronunciationSpeaker(context) }
    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }

    var currentTab by remember { mutableStateOf(MainTab.LEARN) }
    var activeSession by remember { mutableStateOf<SessionMode?>(null) }
    var activeGrammar by remember { mutableStateOf<GrammarSection?>(null) }

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun checkForUpdates(silentOnError: Boolean) {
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
        checkForUpdates(silentOnError = true)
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

    IngeLingoTheme(themeMode = settings.themeMode) {
        val session = activeSession
        if (session != null) {
            SessionScreen(
                mode = session,
                themeMode = settings.themeMode,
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
                                container.progressRepository.recordSubchapterCompletion(
                                    lessonId = m.lesson.id,
                                    subchapterId = m.subchapter.id,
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
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val contentModifier = Modifier.padding(innerPadding)
                when (currentTab) {
                    MainTab.LEARN -> {
                        LearnPathScreen(
                            catalog = catalog,
                            loadedLessons = loadedLessonsMap,
                            progress = progress,
                            dailyXpGoal = settings.dailyXpGoal,
                            onStartSubchapter = { lesson, sub ->
                                activeSession = SessionMode.Subchapter(lesson, sub)
                            },
                            onStartTestOut = { lesson ->
                                val items = container.contentRepository.buildTestOutExercises(lesson.id)
                                if (items.isNotEmpty()) {
                                    activeSession = SessionMode.TestOut(lesson, items)
                                }
                            },
                            modifier = contentModifier
                        )
                    }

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
                            onThemeModeChange = { mode ->
                                scope.launch { container.settingsRepository.setThemeMode(mode) }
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
