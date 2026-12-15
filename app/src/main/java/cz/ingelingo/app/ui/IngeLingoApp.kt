package cz.ingelingo.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import cz.ingelingo.app.data.remote.QueuedFormSubmission
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.data.repository.SUMMIT_ALTITUDE_METERS
import cz.ingelingo.app.domain.AppErrorLogger
import cz.ingelingo.app.domain.PronunciationSpeaker
import cz.ingelingo.app.domain.SessionGenerator
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import cz.ingelingo.app.ui.common.FeedbackDialog
import cz.ingelingo.app.ui.learn.MountainMapSavedState
import cz.ingelingo.app.ui.learn.MountainMapScreen
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DSceneData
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
    val progress by remember(catalog, loadedLessonsMap, settings.dailyXpGoal, settings.debugDayOffset) {
        container.progressRepository.observeDashboardProgress(
            catalog = catalog,
            loadedLessons = loadedLessonsMap,
            dailyXpGoal = settings.dailyXpGoal,
            debugDayOffset = settings.debugDayOffset
        )
    }.collectAsState(initial = emptyProgress)

    val speaker = remember { PronunciationSpeaker(context) }
    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }

    var currentTab by remember { mutableStateOf(MainTab.LEARN) }
    var activeSession by remember { mutableStateOf<SessionMode?>(null) }
    var sessionInstanceNonce by remember { mutableLongStateOf(0L) }
    var retrySessionFactory by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activeGrammar by remember { mutableStateOf<GrammarSection?>(null) }
    var showGeneralFeedbackDialog by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var mountainSceneData by remember { mutableStateOf<Mountain3DSceneData?>(null) }
    var savedMapState by remember { mutableStateOf(MountainMapSavedState()) }

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun checkForUpdates(silentOnError: Boolean) {
        if (updateState is UpdateUiState.Checking || updateState is UpdateUiState.Downloading) {
            return
        }
        scope.launch {
            updateState = UpdateUiState.Checking
            try {
                val release = if (BuildConfig.DEBUG) {
                    container.updateClient.fetchLatestDebugPreRelease()
                } else {
                    container.updateClient.fetchLatestRelease()
                }
                updateState = if (release != null &&
                    (if (BuildConfig.DEBUG) {
                        VersionComparator.isNewerDev(release.versionName, BuildConfig.VERSION_NAME)
                    } else {
                        VersionComparator.isNewer(release.versionName, BuildConfig.VERSION_NAME)
                    })
                ) {
                    UpdateUiState.UpdateAvailable(release)
                } else {
                    UpdateUiState.UpToDate
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                AppErrorLogger.record("UpdateCheck", "Failed to check latest release", e)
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
                AppErrorLogger.record("UpdateDownload", "Failed to download APK update", e)
                updateState = UpdateUiState.Error(
                    e.localizedMessage ?: "Stahování aktualizace selhalo."
                )
            }
        }
    }

    val feedbackJsonCodec = remember { Json { ignoreUnknownKeys = true } }

    fun sendFeedbackToFormOrQueue(
        reportType: String,
        popis: String,
        payloadJson: String,
        errorLog: String,
        successToastText: String
    ) {
        scope.launch {
            val sent = container.feedbackClient.submitToGoogleForm(
                popis = popis,
                payloadJson = payloadJson,
                errorLog = errorLog
            )
            if (sent) {
                AppErrorLogger.clearLastCrash(context)
                Toast.makeText(context, successToastText, Toast.LENGTH_SHORT).show()
            } else {
                val wrapped = feedbackJsonCodec.encodeToString(
                    QueuedFormSubmission(popis = popis, payloadJson = payloadJson, errorLog = errorLog)
                )
                container.progressRepository.enqueueFeedback(reportType, wrapped)
                Toast.makeText(context, "Offline — hlášení se odešle automaticky později.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    suspend fun flushQueuedFeedback(): Int {
        val pending = container.progressRepository.getUnsyncedFeedback()
        var flushed = 0
        for (item in pending) {
            val formSubmission = runCatching {
                feedbackJsonCodec.decodeFromString<QueuedFormSubmission>(item.payloadJson)
            }.getOrElse {
                QueuedFormSubmission(
                    popis = "Čekající hlášení z aplikace (${item.reportType})",
                    payloadJson = item.payloadJson,
                    errorLog = AppErrorLogger.collectRecentLog(context).orEmpty()
                )
            }
            val ok = container.feedbackClient.submitToGoogleForm(
                popis = formSubmission.popis,
                payloadJson = formSubmission.payloadJson,
                errorLog = formSubmission.errorLog
            )
            if (ok) {
                container.progressRepository.markFeedbackSynced(item.id)
                flushed++
            }
        }
        if (flushed > 0) {
            AppErrorLogger.clearLastCrash(context)
        }
        return flushed
    }

    LaunchedEffect(Unit) {
        ApkInstaller.cleanupOldUpdates(context)
        checkForUpdates(silentOnError = true)
        container.feedbackClient.fetchRemoteOverrides()?.let { raw ->
            container.contentRepository.updateCachedOverrides(raw)
        }
        flushQueuedFeedback()
    }

    LaunchedEffect(progress.currentStreak) {
        container.settingsRepository.syncBivakStreakMilestone(progress.currentStreak)
    }

    LaunchedEffect(progress.todayIso, progress.activeGoalDates, progress.bivakDates, settings.bivakTokens) {
        val usedEmergency = container.progressRepository.tryAutoEmergencyBivak(
            todayIso = progress.todayIso,
            activeGoalDates = progress.activeGoalDates,
            bivakDates = progress.bivakDates,
            availableTokens = settings.bivakTokens
        )
        if (usedEmergency) {
            container.settingsRepository.adjustBivakTokens(-1)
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

    suspend fun loadExposureHistory(poolKey: String): Map<String, SessionGenerator.ExposureState> =
        container.progressRepository.getHistoryForPool(poolKey).associate {
            it.exerciseId to SessionGenerator.ExposureState(
                seenCount = it.seenCount,
                lastAttemptId = it.lastAttemptId
            )
        }

    fun startSubchapterSession(
        lesson: cz.ingelingo.app.data.model.LessonContent,
        sub: cz.ingelingo.app.data.model.SubchapterContent,
        pass: cz.ingelingo.app.data.model.SubchapterPass,
        isCooldown: Boolean,
        effectiveXp: Int
    ) {
        scope.launch {
            val poolKey = SessionGenerator.poolKeyForSubchapter(sub.id, pass.passNumber)
            val history = loadExposureHistory(poolKey)
            val generated = SessionGenerator.generateSubchapterPass(lesson, sub, pass, history)
            if (generated.isNotEmpty()) {
                container.progressRepository.recordPoolExposure(poolKey, generated.map { it.exercise.id })
                sessionInstanceNonce++
                retrySessionFactory = { startSubchapterSession(lesson, sub, pass, isCooldown, effectiveXp) }
                activeSession = SessionMode.Subchapter(
                    lesson = lesson,
                    subchapter = sub,
                    pass = pass,
                    isTent = sub.code == "E",
                    isCooldownActive = isCooldown,
                    effectiveXpReward = effectiveXp,
                    itemsOverride = generated
                )
            }
        }
    }

    fun startMaintenanceSession(lesson: cz.ingelingo.app.data.model.LessonContent) {
        scope.launch {
            val pool = container.contentRepository.getMaintenancePool(lesson.id)
            if (pool.isNotEmpty()) {
                val poolKey = SessionGenerator.poolKeyForMaintenance(lesson.id)
                val history = loadExposureHistory(poolKey)
                val generated = SessionGenerator.generateMaintenance(lesson, pool, history)
                container.progressRepository.recordPoolExposure(poolKey, generated.map { it.exercise.id })
                sessionInstanceNonce++
                retrySessionFactory = { startMaintenanceSession(lesson) }
                activeSession = SessionMode.Maintenance(lesson, generated)
            }
        }
    }

    fun startTestOutSession(lesson: cz.ingelingo.app.data.model.LessonContent) {
        scope.launch {
            val pool = container.contentRepository.getTestOutPool(lesson.id)
            if (pool.isNotEmpty()) {
                val poolKey = SessionGenerator.poolKeyForTestOut(lesson.id)
                val history = loadExposureHistory(poolKey)
                val generated = SessionGenerator.generateTestOut(lesson, pool, history)
                container.progressRepository.recordPoolExposure(poolKey, generated.map { it.exercise.id })
                sessionInstanceNonce++
                retrySessionFactory = { startTestOutSession(lesson) }
                activeSession = SessionMode.TestOut(lesson, generated)
            }
        }
    }

    IngeLingoTheme(themeMode = ThemeMode.LIGHT) {
        val session = activeSession
        if (session != null) {
            key(sessionInstanceNonce) {
            SessionScreen(
                mode = session,
                themeMode = ThemeMode.LIGHT,
                soundEnabled = settings.soundEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                highestReachedLesson = progress.highestReachedLesson,
                hasWorkerConfigured = settings.workerBaseUrl.isNotBlank(),
                lookupWord = { token -> container.contentRepository.lookupLexiconWord(token) },
                getExtraAnswers = { exId -> container.contentRepository.getExtraAnswers(exId) },
                onSpeak = { text, rate -> speaker.speak(text, rate) },
                onJudgeAnswer = { req ->
                    container.feedbackClient.judgeAnswer(settings.workerBaseUrl, req)
                },
                onSubmitFeedback = { type, popis, payload, errLog ->
                    val msg = if (type == "answer-report" && popis.startsWith("Automatický report")) {
                        "Odpověď uznána a nahlášena"
                    } else {
                        "Díky, hlášení bylo odesláno!"
                    }
                    sendFeedbackToFormOrQueue(type, popis, payload, errLog, msg)
                },
                onExerciseMistake = { item ->
                    scope.launch {
                        container.progressRepository.recordMistake(
                            exerciseId = item.exercise.id,
                            lessonId = item.lessonId,
                            subchapterId = item.subchapterId,
                            todayIso = progress.todayIso
                        )
                    }
                },
                onMistakeReviewResult = { exerciseId, wasCorrect ->
                    scope.launch {
                        container.progressRepository.recordMistakeReviewed(
                            exerciseId = exerciseId,
                            wasCorrect = wasCorrect,
                            todayIso = progress.todayIso
                        )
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
                                    accuracyPercent = outcome.accuracyPercent,
                                    effectiveNowMillis = progress.effectiveNowMillis,
                                    todayIso = progress.todayIso
                                )
                            }
                            is SessionMode.Maintenance -> {
                                val tentId = m.lesson.subchapters.lastOrNull()?.id ?: "${m.lesson.id}_e"
                                container.progressRepository.recordMaintenanceCompleted(
                                    lessonId = m.lesson.id,
                                    subchapterId = tentId,
                                    xpEarned = outcome.xpEarned,
                                    accuracyPercent = outcome.accuracyPercent,
                                    effectiveNowMillis = progress.effectiveNowMillis,
                                    todayIso = progress.todayIso
                                )
                            }
                            is SessionMode.TestOut -> {
                                if (outcome.passedTestOut) {
                                    container.progressRepository.recordTestOutPassed(
                                        lesson = m.lesson,
                                        xpEarned = outcome.xpEarned,
                                        accuracyPercent = outcome.accuracyPercent,
                                        effectiveNowMillis = progress.effectiveNowMillis,
                                        todayIso = progress.todayIso
                                    )
                                } else {
                                    container.progressRepository.addDailyXp(outcome.xpEarned, progress.todayIso)
                                }
                            }
                            is SessionMode.MistakeReview -> {
                                container.progressRepository.addDailyXp(outcome.xpEarned, progress.todayIso)
                            }
                        }
                    }
                    activeSession = null
                    retrySessionFactory = null
                },
                onAbort = {
                    activeSession = null
                    retrySessionFactory = null
                },
                onRegenerateRetry = retrySessionFactory
            )
            }
        } else {
            BackHandler(enabled = activeGrammar == null && drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
            BackHandler(enabled = activeGrammar == null && !drawerState.isOpen && currentTab != MainTab.LEARN) {
                currentTab = MainTab.LEARN
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = currentTab != MainTab.LEARN || drawerState.isOpen,
                drawerContent = {
                    ModalDrawerSheet {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (BuildConfig.DEBUG) "IngeLingo Debug" else "IngeLingo",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Výška ${progress.currentAltitudeMeters} / ${progress.summitAltitudeMeters} m · ${progress.climberRank.titleCs}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Filled.Close, contentDescription = "Zavřít nabídku")
                            }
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
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        NavigationDrawerItem(
                            label = { Text("Nahlásit chybu / zpětná vazba") },
                            icon = { Icon(Icons.Filled.BugReport, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showGeneralFeedbackDialog = true
                            },
                            badge = if (progress.pendingFeedbackCount > 0) {
                                { Text("${progress.pendingFeedbackCount}") }
                            } else null,
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                }
            ) {
                if (currentTab == MainTab.LEARN) {
                    MountainMapScreen(
                        catalog = catalog,
                        loadedLessons = loadedLessonsMap,
                        progress = progress,
                        dailyXpGoal = settings.dailyXpGoal,
                        bivakTokens = settings.bivakTokens,
                        skyTheme = settings.skyTheme,
                        navigationMode = settings.mountainNavigationMode,
                        themeMode = ThemeMode.LIGHT,
                        preloadedScene = mountainSceneData,
                        onSceneLoaded = { mountainSceneData = it },
                        savedState = savedMapState,
                        onSaveState = { savedMapState = it },
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onStartPass = { lesson, sub, pass, isCooldown, effectiveXp ->
                            startSubchapterSession(lesson, sub, pass, isCooldown, effectiveXp)
                        },
                        onStartMaintenance = { lesson ->
                            startMaintenanceSession(lesson)
                        },
                        onStartTestOut = { lesson ->
                            startTestOutSession(lesson)
                        },
                        onTogglePlannedBivak = { dateIso ->
                            scope.launch {
                                val delta = container.progressRepository.togglePlannedBivak(
                                    dateIso = dateIso,
                                    availableTokens = settings.bivakTokens
                                )
                                if (delta != 0) {
                                    container.settingsRepository.adjustBivakTokens(delta)
                                }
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
                                },
                                actions = {
                                    TextButton(onClick = { currentTab = MainTab.LEARN }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Zpět na horu")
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
                                            val due = container.progressRepository.getDueMistakes(
                                                todayIso = progress.todayIso
                                            )
                                            val items = due.mapNotNull {
                                                container.contentRepository.findExercise(it.exerciseId)
                                            }.let { raw ->
                                                val tracker = SessionGenerator.SlotTracker()
                                                raw.map { ctx ->
                                                    ctx.copy(exercise = SessionGenerator.materializeExercise(ctx.exercise, tracker))
                                                }
                                            }
                                            if (items.isNotEmpty()) {
                                                sessionInstanceNonce++
                                                retrySessionFactory = null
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
                                    currentStreak = progress.currentStreak,
                                    todayIso = progress.todayIso,
                                    pendingFeedbackCount = progress.pendingFeedbackCount,
                                    updateState = updateState,
                                    onDailyGoalChange = { goal ->
                                        scope.launch { container.settingsRepository.setDailyXpGoal(goal) }
                                    },
                                    onMountainNavModeChange = { mode ->
                                        scope.launch { container.settingsRepository.setMountainNavigationMode(mode) }
                                    },
                                    onSkyThemeChange = { sky ->
                                        scope.launch { container.settingsRepository.setSkyTheme(sky) }
                                    },
                                    onSoundChange = { enabled ->
                                        scope.launch { container.settingsRepository.setSoundEnabled(enabled) }
                                    },
                                    onHapticsChange = { enabled ->
                                        scope.launch { container.settingsRepository.setHapticsEnabled(enabled) }
                                    },
                                    onWorkerUrlSave = { url ->
                                        scope.launch { container.settingsRepository.setWorkerBaseUrl(url) }
                                    },
                                    onFlushPendingFeedback = {
                                        scope.launch {
                                            val count = flushQueuedFeedback()
                                            Toast.makeText(
                                                context,
                                                if (count > 0) "Odesláno $count čekajících hlášení" else "Nepodařilo se odeslat (zkontroluj připojení)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onSyncOverrides = {
                                        scope.launch {
                                            val raw = container.feedbackClient.fetchRemoteOverrides()
                                            val ok = raw != null && container.contentRepository.updateCachedOverrides(raw)
                                            Toast.makeText(
                                                context,
                                                if (ok) "Uznávané odpovědi aktualizovány" else "Nepodařilo se stáhnout odpovědi",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onOpenFeedbackDialog = { showGeneralFeedbackDialog = true },
                                    onCheckUpdates = { checkForUpdates(silentOnError = false) },
                                    onDebugAddDays = { delta ->
                                        scope.launch { container.settingsRepository.addDebugDayOffset(delta) }
                                    },
                                    onDebugSeedStreak = { days ->
                                        scope.launch {
                                            container.progressRepository.debugSeedStreakDays(
                                                days = days,
                                                dailyXpGoal = settings.dailyXpGoal,
                                                todayIso = progress.todayIso
                                            )
                                        }
                                    },
                                    onDebugForceL1Decayed = {
                                        scope.launch {
                                            loadedLessonsMap["lesson_01"]?.let { l1 ->
                                                container.progressRepository.debugForceLessonGoldDecayed(
                                                    lesson = l1,
                                                    effectiveNowMillis = progress.effectiveNowMillis
                                                )
                                                Toast.makeText(context, "L1 nastavena na odrolené Zlato!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onDebugResetAll = {
                                        scope.launch {
                                            container.progressRepository.debugResetAllProgress()
                                            container.settingsRepository.resetDebugSimulators()
                                            Toast.makeText(context, "Lokální progres resetován", Toast.LENGTH_SHORT).show()
                                        }
                                    },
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

        if (showGeneralFeedbackDialog) {
            FeedbackDialog(
                initialReportType = "bug",
                onSubmit = { type, popis, payload, errLog ->
                    showGeneralFeedbackDialog = false
                    sendFeedbackToFormOrQueue(type, popis, payload, errLog, "Díky, hlášení bylo odesláno!")
                },
                onDismiss = { showGeneralFeedbackDialog = false }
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
