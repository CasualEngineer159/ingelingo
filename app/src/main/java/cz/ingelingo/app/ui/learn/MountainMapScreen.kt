package cz.ingelingo.app.ui.learn

import android.opengl.GLSurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import cz.ingelingo.app.ui.common.CountdownConfirmDialog
import androidx.compose.ui.text.style.TextDecoration
import cz.ingelingo.app.data.local.MountainNavigationMode
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.PassTier
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.domain.CooldownInfo
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.domain.SkyTheme
import cz.ingelingo.app.ui.learn.mountain3d.Camera3DState
import cz.ingelingo.app.ui.learn.mountain3d.GlbMountainLoader
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DCamera
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DNode
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DRenderer
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DSceneData
import cz.ingelingo.app.ui.learn.mountain3d.MountainRenderSnapshot
import cz.ingelingo.app.ui.learn.mountain3d.MountainViewMode
import cz.ingelingo.app.ui.learn.mountain3d.Vec3
import cz.ingelingo.app.ui.theme.StreakColor
import cz.ingelingo.app.ui.theme.XpColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max

data class MountainMapSavedState(
    val viewMode: MountainViewMode = MountainViewMode.TRAIL_CLOSEUP,
    val focusedLessonNumber: Int? = null,
    val trailProgress: Float? = null,
    val overviewOrbitRad: Float = 0f,
    val overviewPitchOffset: Float = 0f,
    val sheetExpanded: Boolean = false
)

/**
 * Interactive 3D Low-Poly Mountain Ascent screen rendered via OpenGL ES 3.0.
 * Supports lesson-by-lesson camera framing (default), free trail scrolling, and full-mountain overview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MountainMapScreen(
    catalog: CourseCatalog,
    loadedLessons: Map<String, LessonContent>,
    progress: DashboardProgress,
    dailyXpGoal: Int,
    bivakTokens: Int,
    skyTheme: SkyTheme,
    navigationMode: MountainNavigationMode,
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    preloadedScene: Mountain3DSceneData? = null,
    onSceneLoaded: (Mountain3DSceneData) -> Unit = {},
    savedState: MountainMapSavedState = MountainMapSavedState(),
    onSaveState: (MountainMapSavedState) -> Unit = {},
    onOpenDrawer: () -> Unit,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass, Boolean, Int) -> Unit,
    onStartMaintenance: (LessonContent) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    onTogglePlannedBivak: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sceneData by remember { mutableStateOf(preloadedScene) }

    LaunchedEffect(catalog) {
        if (sceneData == null) {
            val loaded = withContext(Dispatchers.Default) {
                context.assets.open("models/ingelingo_mountain.glb").use { stream ->
                    GlbMountainLoader.load(stream, catalog)
                }
            }
            sceneData = loaded
            onSceneLoaded(loaded)
        }
    }

    val loadedScene = sceneData
    if (loadedScene == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Načítám 3D horu…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    Mountain3DContent(
        scene = loadedScene,
        catalog = catalog,
        loadedLessons = loadedLessons,
        progress = progress,
        dailyXpGoal = dailyXpGoal,
        bivakTokens = bivakTokens,
        skyTheme = skyTheme,
        navigationMode = navigationMode,
        themeMode = themeMode,
        savedState = savedState,
        onSaveState = onSaveState,
        onOpenDrawer = onOpenDrawer,
        onStartPass = onStartPass,
        onStartMaintenance = onStartMaintenance,
        onStartTestOut = onStartTestOut,
        onTogglePlannedBivak = onTogglePlannedBivak,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Mountain3DContent(
    scene: Mountain3DSceneData,
    catalog: CourseCatalog,
    loadedLessons: Map<String, LessonContent>,
    progress: DashboardProgress,
    dailyXpGoal: Int,
    bivakTokens: Int,
    skyTheme: SkyTheme,
    navigationMode: MountainNavigationMode,
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    savedState: MountainMapSavedState,
    onSaveState: (MountainMapSavedState) -> Unit,
    onOpenDrawer: () -> Unit,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass, Boolean, Int) -> Unit,
    onStartMaintenance: (LessonContent) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    onTogglePlannedBivak: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val isDark = false
    val maxLessonNumber = catalog.lessons.size.coerceAtLeast(1)

    val activeNode = remember(scene.nodes, progress) {
        scene.nodes.firstOrNull { node ->
            progress.unlockedSubchapterIds.contains(node.subchapterId) &&
                !progress.completedSubchapterIds.contains(node.subchapterId)
        } ?: scene.nodes.firstOrNull()
    }

    val unlockedMaxProgress = remember(scene.nodes, progress) {
        scene.nodes.lastOrNull {
            progress.unlockedSubchapterIds.contains(it.subchapterId)
        }?.trailProgress ?: 0.01f
    }

    var viewMode by remember { mutableStateOf(savedState.viewMode) }
    var focusedLessonNumber by remember {
        mutableStateOf((savedState.focusedLessonNumber ?: activeNode?.lessonNumber ?: 1).coerceIn(1, maxLessonNumber))
    }

    val trailAnim = remember { Animatable(savedState.trailProgress ?: activeNode?.trailProgress ?: 0.01f) }
    val closeupBlendAnim = remember { Animatable(if (savedState.viewMode == MountainViewMode.OVERVIEW) 0f else 1f) }
    val sheetExpandAnim = remember {
        Animatable(if (savedState.viewMode == MountainViewMode.TRAIL_CLOSEUP && savedState.sheetExpanded) 1f else 0f)
    }
    val overviewOrbitAnim = remember { Animatable(savedState.overviewOrbitRad) }
    val overviewPitchAnim = remember { Animatable(savedState.overviewPitchOffset) }

    val initialLessonPose = remember(scene) {
        Mountain3DCamera.computeLessonPose(
            scene,
            (savedState.focusedLessonNumber ?: activeNode?.lessonNumber ?: 1).coerceIn(1, maxLessonNumber),
            1080f,
            2424f
        )
    }
    val lessonTargetXAnim = remember { Animatable(initialLessonPose.target.x) }
    val lessonTargetYAnim = remember { Animatable(initialLessonPose.target.y) }
    val lessonTargetZAnim = remember { Animatable(initialLessonPose.target.z) }
    val lessonAzAnim = remember { Animatable(initialLessonPose.azimuthRad) }
    val lessonElAnim = remember { Animatable(initialLessonPose.elevationRad) }
    val lessonDistAnim = remember { Animatable(initialLessonPose.distance) }
    var lessonPoseInitialized by remember { mutableStateOf(false) }

    var selectedNode by remember { mutableStateOf<Mountain3DNode?>(null) }
    var showStreakSheet by remember { mutableStateOf(false) }

    val latestOnSaveState by rememberUpdatedState(onSaveState)
    val sheetExpandedFlag = sheetExpandAnim.value > 0.5f
    val latestViewModeState by rememberUpdatedState(viewMode)
    val latestFocusedState by rememberUpdatedState(focusedLessonNumber)
    val latestTrailState by rememberUpdatedState(trailAnim.value)
    val latestOrbitState by rememberUpdatedState(overviewOrbitAnim.value)
    val latestPitchState by rememberUpdatedState(overviewPitchAnim.value)
    val latestSheetExpandedState by rememberUpdatedState(sheetExpandedFlag)

    LaunchedEffect(
        viewMode,
        focusedLessonNumber,
        trailAnim.value,
        overviewOrbitAnim.value,
        overviewPitchAnim.value,
        sheetExpandedFlag
    ) {
        latestOnSaveState(
            MountainMapSavedState(
                viewMode = viewMode,
                focusedLessonNumber = focusedLessonNumber,
                trailProgress = trailAnim.value,
                overviewOrbitRad = overviewOrbitAnim.value,
                overviewPitchOffset = overviewPitchAnim.value,
                sheetExpanded = sheetExpandedFlag
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            latestOnSaveState(
                MountainMapSavedState(
                    viewMode = latestViewModeState,
                    focusedLessonNumber = latestFocusedState,
                    trailProgress = latestTrailState,
                    overviewOrbitRad = latestOrbitState,
                    overviewPitchOffset = latestPitchState,
                    sheetExpanded = latestSheetExpandedState
                )
            )
        }
    }

    fun lessonMidProgress(lessonNum: Int): Float {
        val nodes = scene.nodes.filter { it.lessonNumber == lessonNum }
        if (nodes.isEmpty()) return 0.01f
        return (nodes.first().trailProgress + nodes.last().trailProgress) * 0.5f
    }

    val cameraState = Camera3DState(
        trailProgress = trailAnim.value,
        closeupBlend = closeupBlendAnim.value,
        closeupSheetFraction = sheetExpandAnim.value,
        overviewOrbitRad = overviewOrbitAnim.value,
        overviewPitchOffset = overviewPitchAnim.value,
        useLessonPose = navigationMode == MountainNavigationMode.LESSON_BY_LESSON,
        lessonTarget = Vec3(lessonTargetXAnim.value, lessonTargetYAnim.value, lessonTargetZAnim.value),
        lessonAzimuthRad = lessonAzAnim.value,
        lessonElevationRad = lessonElAnim.value,
        lessonDistance = lessonDistAnim.value
    )

    val renderSnapshot = MountainRenderSnapshot(
        cameraState = cameraState,
        isDark = isDark,
        unlockedSubchapterIds = progress.unlockedSubchapterIds,
        completedSubchapterIds = progress.completedSubchapterIds,
        subchapterTiers = progress.subchapterTiers,
        decayedTentIds = progress.decayedTents.map { it.subchapterId }.toSet(),
        skyTheme = skyTheme,
        activeSubchapterId = activeNode?.subchapterId,
        unlockedMaxProgress = unlockedMaxProgress
    )

    val renderer = remember(scene) {
        Mountain3DRenderer(scene = scene, initialSnapshot = renderSnapshot)
    }

    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewWidthPx = with(density) { maxWidth.toPx() }
        val viewHeightPx = with(density) { maxHeight.toPx() }
        val tapRadiusPx = with(density) { 42.dp.toPx() }
        val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val collapsedSheetDp = 74.dp
        val expandedSheetDp = (maxHeight * 0.48f).coerceIn(280.dp, 440.dp)
        val currentSheetHeightDp = if (viewMode == MountainViewMode.TRAIL_CLOSEUP) {
            collapsedSheetDp + (expandedSheetDp - collapsedSheetDp) * sheetExpandAnim.value
        } else {
            0.dp
        }
        val currentSheetHeightPx = with(density) { currentSheetHeightDp.toPx() }
        val dragRangePx = with(density) { (expandedSheetDp - collapsedSheetDp).toPx().coerceAtLeast(1f) }

        fun enterOverview() {
            viewMode = MountainViewMode.OVERVIEW
            scope.launch {
                launch { sheetExpandAnim.animateTo(0f, tween(320)) }
                if (closeupBlendAnim.value > 0.5f) {
                    val currentAz = if (navigationMode == MountainNavigationMode.LESSON_BY_LESSON) {
                        lessonAzAnim.value
                    } else {
                        scene.sampleTrailAt(trailAnim.value).outwardAzimuthRad
                    }
                    val startOrbit = wrapAngle(currentAz - Mountain3DCamera.OVERVIEW_AZIMUTH_RAD)
                    overviewOrbitAnim.snapTo(startOrbit)
                }
                launch { overviewPitchAnim.animateTo(0f, tween(440)) }
                launch { closeupBlendAnim.animateTo(0f, tween(440)) }
            }
        }

        fun focusLesson(lessonNum: Int, animatePose: Boolean = true) {
            val clamped = lessonNum.coerceIn(1, maxLessonNumber)
            focusedLessonNumber = clamped
            viewMode = MountainViewMode.TRAIL_CLOSEUP
            val pose = Mountain3DCamera.computeLessonPose(scene, clamped, viewWidthPx, viewHeightPx)
            val shortestDelta = wrapAngle(pose.azimuthRad - lessonAzAnim.value)
            val nextAz = lessonAzAnim.value + shortestDelta
            val midP = lessonMidProgress(clamped)
            scope.launch {
                launch { closeupBlendAnim.animateTo(1f, tween(460)) }
                if (animatePose) {
                    launch { lessonTargetXAnim.animateTo(pose.target.x, tween(480)) }
                    launch { lessonTargetYAnim.animateTo(pose.target.y, tween(480)) }
                    launch { lessonTargetZAnim.animateTo(pose.target.z, tween(480)) }
                    launch { lessonAzAnim.animateTo(nextAz, tween(480)) }
                    launch { lessonElAnim.animateTo(pose.elevationRad, tween(480)) }
                    launch { lessonDistAnim.animateTo(pose.distance, tween(480)) }
                    launch { trailAnim.animateTo(midP, tween(480)) }
                } else {
                    lessonTargetXAnim.snapTo(pose.target.x)
                    lessonTargetYAnim.snapTo(pose.target.y)
                    lessonTargetZAnim.snapTo(pose.target.z)
                    lessonAzAnim.snapTo(pose.azimuthRad)
                    lessonElAnim.snapTo(pose.elevationRad)
                    lessonDistAnim.snapTo(pose.distance)
                    trailAnim.snapTo(midP)
                }
            }
        }

        fun enterTrailCloseup(targetProgress: Float? = null, lessonNum: Int? = null) {
            if (navigationMode == MountainNavigationMode.LESSON_BY_LESSON) {
                val targetLesson = lessonNum ?: focusedLessonNumber
                focusLesson(targetLesson, animatePose = true)
            } else {
                viewMode = MountainViewMode.TRAIL_CLOSEUP
                if (lessonNum != null) focusedLessonNumber = lessonNum.coerceIn(1, maxLessonNumber)
                scope.launch {
                    launch { closeupBlendAnim.animateTo(1f, tween(440)) }
                    if (targetProgress != null) {
                        launch { trailAnim.animateTo(targetProgress.coerceIn(0f, 1f), tween(440)) }
                    }
                }
            }
        }

        LaunchedEffect(viewWidthPx, viewHeightPx, navigationMode) {
            if (viewWidthPx > 1f && viewHeightPx > 1f) {
                if (!lessonPoseInitialized) {
                    lessonPoseInitialized = true
                    val pose = Mountain3DCamera.computeLessonPose(
                        scene,
                        focusedLessonNumber,
                        viewWidthPx,
                        viewHeightPx
                    )
                    lessonTargetXAnim.snapTo(pose.target.x)
                    lessonTargetYAnim.snapTo(pose.target.y)
                    lessonTargetZAnim.snapTo(pose.target.z)
                    lessonAzAnim.snapTo(pose.azimuthRad)
                    lessonElAnim.snapTo(pose.elevationRad)
                    lessonDistAnim.snapTo(pose.distance)
                } else if (navigationMode == MountainNavigationMode.LESSON_BY_LESSON &&
                    viewMode == MountainViewMode.TRAIL_CLOSEUP
                ) {
                    val pose = Mountain3DCamera.computeLessonPose(
                        scene,
                        focusedLessonNumber,
                        viewWidthPx,
                        viewHeightPx
                    )
                    lessonTargetXAnim.snapTo(pose.target.x)
                    lessonTargetYAnim.snapTo(pose.target.y)
                    lessonTargetZAnim.snapTo(pose.target.z)
                    lessonAzAnim.snapTo(pose.azimuthRad)
                    lessonElAnim.snapTo(pose.elevationRad)
                    lessonDistAnim.snapTo(pose.distance)
                }
            }
        }

        val cameraMatrices = remember(cameraState, viewWidthPx, viewHeightPx) {
            Mountain3DCamera.compute(scene, cameraState, viewWidthPx, viewHeightPx)
        }
        val latestMatrices by rememberUpdatedState(cameraMatrices)
        val latestCloseupBlend by rememberUpdatedState(closeupBlendAnim.value)
        val latestViewMode by rememberUpdatedState(viewMode)
        val latestNavMode by rememberUpdatedState(navigationMode)
        val latestFocusedLesson by rememberUpdatedState(focusedLessonNumber)
        val clickableLabels = remember { ArrayList<Pair<Rect, Mountain3DNode>>() }

        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    glViewRef = this
                }
            },
            update = { glView ->
                renderer.snapshot = renderSnapshot
                glView.requestRender()
            },
            modifier = Modifier.fillMaxSize()
        )

        // Transparent gesture + projected 2D node labels overlay
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(viewWidthPx, viewHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pinchAccum = 1f
                        var modeSwitchedThisGesture = false
                        var touchSlopPassed = false
                        var accumPanX = 0f
                        var accumPanY = 0f
                        var hadMultiTouch = false
                        val touchSlop = viewConfiguration.touchSlop

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                hadMultiTouch = true
                                pinchAccum *= event.calculateZoom()
                                if (!modeSwitchedThisGesture) {
                                    when {
                                        latestViewMode == MountainViewMode.TRAIL_CLOSEUP && pinchAccum <= 0.84f -> {
                                            modeSwitchedThisGesture = true
                                            enterOverview()
                                        }
                                        latestViewMode == MountainViewMode.OVERVIEW && pinchAccum >= 1.18f -> {
                                            modeSwitchedThisGesture = true
                                            enterTrailCloseup()
                                        }
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } else if (pressedCount == 1 && !hadMultiTouch && !modeSwitchedThisGesture) {
                                val pan = event.calculatePan()
                                accumPanX += pan.x
                                accumPanY += pan.y
                                if (!touchSlopPassed && hypot(accumPanX, accumPanY) > touchSlop) {
                                    touchSlopPassed = true
                                }
                                if (touchSlopPassed) {
                                    event.changes.forEach { it.consume() }
                                    if (latestViewMode == MountainViewMode.TRAIL_CLOSEUP) {
                                        if (latestNavMode == MountainNavigationMode.FREE_TRAIL) {
                                            val (tx, ty) = Mountain3DCamera.computeScreenTrailTangent(
                                                scene = scene,
                                                progress = trailAnim.value,
                                                matrices = latestMatrices,
                                                viewWidthPx = viewWidthPx,
                                                viewHeightPx = viewHeightPx
                                            )
                                            val alongTrailPx = -(pan.x * tx + pan.y * ty)
                                            val scrollSpanPx = max(viewWidthPx, viewHeightPx) * 2.8f
                                            val nextProgress = (trailAnim.value + alongTrailPx / scrollSpanPx)
                                                .coerceIn(0f, 1f)
                                            scope.launch {
                                                trailAnim.snapTo(nextProgress)
                                            }
                                        }
                                    } else {
                                        val nextOrbit = wrapAngle(
                                            overviewOrbitAnim.value - pan.x / (viewWidthPx * 0.55f)
                                        )
                                        val nextPitch = (
                                            overviewPitchAnim.value + pan.y / (viewHeightPx * 0.85f)
                                            ).coerceIn(-0.20f, 0.58f)
                                        scope.launch {
                                            overviewOrbitAnim.snapTo(nextOrbit)
                                            overviewPitchAnim.snapTo(nextPitch)
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(scene.nodes) {
                    detectTapGestures { tapOffset ->
                        val labelHit = clickableLabels.firstOrNull { (rect, _) ->
                            Rect(rect.left - 8f, rect.top - 8f, rect.right + 8f, rect.bottom + 8f).contains(tapOffset)
                        }?.second

                        val matrices = latestMatrices
                        var bestNode: Mountain3DNode? = labelHit
                        if (bestNode == null) {
                            var bestDist = tapRadiusPx
                            for (node in scene.nodes) {
                                if (!Mountain3DCamera.isFacingCamera(node, matrices.eye, scene.heightfield)) {
                                    continue
                                }
                                val proj = Mountain3DCamera.projectToScreen(
                                    world = node.position,
                                    matrices = matrices,
                                    viewWidthPx = viewWidthPx,
                                    viewHeightPx = viewHeightPx
                                )
                                if (!proj.visible) continue
                                val d = hypot(proj.screenX - tapOffset.x, proj.screenY - tapOffset.y)
                                if (d <= bestDist) {
                                    bestDist = d
                                    bestNode = node
                                }
                            }
                        }
                        if (bestNode != null) {
                            if (latestViewMode == MountainViewMode.TRAIL_CLOSEUP) {
                                selectedNode = bestNode
                            } else {
                                enterTrailCloseup(
                                    targetProgress = bestNode.trailProgress,
                                    lessonNum = bestNode.lessonNumber
                                )
                            }
                        }
                    }
                }
        ) {
            val matrices = cameraMatrices
            val placedBoxes = ArrayList<Rect>()
            clickableLabels.clear()

            // Reserve HUD areas so floating labels never overlap buttons, top arrows, or bottom sheet
            placedBoxes.add(Rect(0f, 0f, size.width * 0.25f, statusTopPx + with(density) { 64.dp.toPx() }))
            placedBoxes.add(Rect(size.width * 0.60f, 0f, size.width, statusTopPx + with(density) { 72.dp.toPx() }))
            if (latestNavMode == MountainNavigationMode.LESSON_BY_LESSON && latestCloseupBlend >= 0.45f) {
                val topArrowReserveTop = statusTopPx + with(density) { 66.dp.toPx() }
                val topArrowReserveBottom = statusTopPx + with(density) { 122.dp.toPx() }
                val topArrowReserveWidth = with(density) { 142.dp.toPx() }
                placedBoxes.add(Rect(0f, topArrowReserveTop, topArrowReserveWidth, topArrowReserveBottom))
                placedBoxes.add(
                    Rect(
                        (size.width - topArrowReserveWidth).coerceAtLeast(0f),
                        topArrowReserveTop,
                        size.width,
                        topArrowReserveBottom
                    )
                )
            }
            val bottomReservePx = if (latestViewMode == MountainViewMode.TRAIL_CLOSEUP) {
                currentSheetHeightPx + navBottomPx + with(density) { 12.dp.toPx() }
            } else {
                navBottomPx + with(density) { 80.dp.toPx() }
            }
            placedBoxes.add(
                Rect(
                    size.width * 0.74f,
                    (size.height - bottomReservePx - with(density) { 116.dp.toPx() }).coerceAtLeast(0f),
                    size.width,
                    size.height
                )
            )
            if (latestViewMode == MountainViewMode.TRAIL_CLOSEUP) {
                placedBoxes.add(
                    Rect(
                        0f,
                        (size.height - bottomReservePx).coerceAtLeast(0f),
                        size.width,
                        size.height
                    )
                )
            }
            val maxLabelBottomY = (size.height - bottomReservePx - 12f).coerceAtLeast(24f)

            // Summit flag label
            val summitProj = Mountain3DCamera.projectToScreen(
                world = scene.peakPosition.copy(y = scene.peakPosition.y + 1.32f),
                matrices = matrices,
                viewWidthPx = size.width,
                viewHeightPx = size.height
            )
            if (summitProj.visible) {
                val summitLabel = textMeasurer.measure(
                    text = "Vrchol · 2 962 m",
                    style = TextStyle(
                        color = if (isDark) Color.White else Color(0xFF111827),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val sx = (summitProj.screenX - summitLabel.size.width / 2f)
                    .coerceIn(16f, (size.width - summitLabel.size.width - 16f).coerceAtLeast(16f))
                val sy = (summitProj.screenY - summitLabel.size.height)
                    .coerceIn(16f, (maxLabelBottomY - summitLabel.size.height).coerceAtLeast(16f))
                val box = Rect(sx - 6f, sy - 3f, sx + summitLabel.size.width + 6f, sy + summitLabel.size.height + 3f)
                if (placedBoxes.none { it.overlaps(box) }) {
                    placedBoxes.add(box)
                    drawRoundRect(
                        color = (if (isDark) Color(0xFF1F2937) else Color.White).copy(alpha = 0.88f),
                        topLeft = Offset(box.left, box.top),
                        size = Size(box.width, box.height),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawText(textLayoutResult = summitLabel, topLeft = Offset(sx, sy))
                }
            }

            // 1. Checkpoint Tent Labels ("L4 - 740 m") — visible in BOTH Overview and Close-up views
            val tentNodes = scene.nodes.filter { it.isPlateau }
            data class ProjectedTent(val node: Mountain3DNode, val sx: Float, val sy: Float, val depth: Float)
            val projectedTents = ArrayList<ProjectedTent>(tentNodes.size)
            for (node in tentNodes) {
                val visPoint = Vec3(node.labelAnchor.x, node.labelAnchor.y + 0.08f, node.labelAnchor.z)
                if (!Mountain3DCamera.isPointVisibleFromEye(visPoint, matrices.eye, scene.heightfield)) continue
                val proj = Mountain3DCamera.projectToScreen(
                    world = node.labelAnchor,
                    matrices = matrices,
                    viewWidthPx = size.width,
                    viewHeightPx = size.height
                )
                if (!proj.visible) continue
                projectedTents.add(ProjectedTent(node, proj.screenX, proj.screenY, proj.depthNdc))
            }

            val orderedTents = if (latestCloseupBlend >= 0.55f &&
                latestNavMode == MountainNavigationMode.LESSON_BY_LESSON
            ) {
                val curL = latestFocusedLesson
                projectedTents.sortedWith(
                    compareBy<ProjectedTent>(
                        {
                            when (it.node.lessonNumber) {
                                curL -> 0
                                curL - 1 -> 1
                                else -> 2
                            }
                        },
                        { it.depth }
                    )
                )
            } else {
                projectedTents.sortedBy { it.depth }
            }

            val isOverview = latestCloseupBlend < 0.55f
            val yNudgeCandidates = if (isOverview) {
                floatArrayOf(0f, -18f, 18f, -34f)
            } else {
                floatArrayOf(0f, -26f, -58f, -96f, 38f, 78f)
            }
            for (pt in orderedTents) {
                val node = pt.node
                if (!isOverview &&
                    latestNavMode == MountainNavigationMode.LESSON_BY_LESSON &&
                    node.lessonNumber !in (latestFocusedLesson - 1)..(latestFocusedLesson + 1)
                ) {
                    continue
                }
                val decayInfo = progress.decayedTents.firstOrNull { it.subchapterId == node.subchapterId }
                val tentTier = progress.subchapterTiers[node.subchapterId] ?: 0
                val labelText = buildString {
                    append("L${node.lessonNumber} - ${node.altitudeMeters} m")
                    if (decayInfo != null) append(" !")
                }
                val tentTextColor = when {
                    decayInfo != null -> Color(0xFF78350F)
                    tentTier >= 3 -> Color(0xFF78350F)
                    tentTier == 2 -> Color(0xFF1E293B)
                    tentTier == 1 -> Color(0xFF7C2D12)
                    else -> Color(0xFF475569)
                }
                val measured = textMeasurer.measure(
                    text = labelText,
                    style = TextStyle(
                        color = tentTextColor,
                        fontSize = if (isOverview) 9.5.sp else 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val padX = if (isOverview) 5f else 6f
                val padY = if (isOverview) 2f else 3f
                var placedRect: Rect? = null
                var placedX = 0f
                var placedY = 0f
                for (dy in yNudgeCandidates) {
                    val ty = (pt.sy - measured.size.height - 6f + dy)
                        .coerceIn(10f, (maxLabelBottomY - measured.size.height).coerceAtLeast(10f))
                    val tx = (pt.sx - measured.size.width / 2f)
                        .coerceIn(10f, (size.width - measured.size.width - 10f).coerceAtLeast(10f))
                    val cand = Rect(tx - padX, ty - padY, tx + measured.size.width + padX, ty + measured.size.height + padY)
                    if (placedBoxes.none { it.overlaps(cand) }) {
                        placedRect = cand
                        placedX = tx
                        placedY = ty
                        break
                    }
                }
                if (placedRect != null) {
                    placedBoxes.add(placedRect)
                    clickableLabels.add(placedRect to node)
                    if (decayInfo != null) {
                        // Decayed gold tent: gold gradually peels away revealing silver underneath
                        drawRoundRect(
                            color = Color(0xFFE2E8F0).copy(alpha = 0.96f),
                            topLeft = Offset(placedRect.left, placedRect.top),
                            size = Size(placedRect.width, placedRect.height),
                            cornerRadius = CornerRadius(7f, 7f)
                        )
                        val goldFraction = (1f - decayInfo.decayProgress).coerceIn(0.18f, 0.72f)
                        drawRoundRect(
                            color = Color(0xFFFACC15).copy(alpha = 0.92f),
                            topLeft = Offset(placedRect.left, placedRect.top),
                            size = Size(placedRect.width * goldFraction, placedRect.height),
                            cornerRadius = CornerRadius(7f, 7f)
                        )
                    } else {
                        val tentPillBg = when {
                            tentTier >= 3 -> Color(0xFFFEF08A)
                            tentTier == 2 -> Color(0xFFE2E8F0)
                            tentTier == 1 -> Color(0xFFFED7AA)
                            else -> Color(0xFFF1F5F9)
                        }
                        drawRoundRect(
                            color = tentPillBg.copy(alpha = 0.94f),
                            topLeft = Offset(placedRect.left, placedRect.top),
                            size = Size(placedRect.width, placedRect.height),
                            cornerRadius = CornerRadius(7f, 7f)
                        )
                    }
                    drawText(textLayoutResult = measured, topLeft = Offset(placedX, placedY))
                }
            }

            // 2. Subchapter Flag Labels ("4A") — visible ONLY in Close-up view
            if (latestCloseupBlend >= 0.55f) {
                val flagNodes = scene.nodes.filter { !it.isPlateau }
                val orderedFlags = flagNodes.sortedBy { node ->
                    when {
                        latestNavMode == MountainNavigationMode.LESSON_BY_LESSON &&
                            node.lessonNumber == latestFocusedLesson -> 0
                        node.subchapterId == activeNode?.subchapterId -> 1
                        else -> 2
                    }
                }
                val flagNudges = floatArrayOf(0f, -24f, 26f, -46f)
                for (node in orderedFlags) {
                    if (latestNavMode == MountainNavigationMode.LESSON_BY_LESSON) {
                        if (node.lessonNumber != latestFocusedLesson) continue
                    } else {
                        if (kotlin.math.abs(node.trailProgress - trailAnim.value) > 0.24f) continue
                    }
                    if (!Mountain3DCamera.isPointVisibleFromEye(node.labelAnchor, matrices.eye, scene.heightfield)) {
                        continue
                    }
                    val proj = Mountain3DCamera.projectToScreen(
                        world = node.labelAnchor,
                        matrices = matrices,
                        viewWidthPx = size.width,
                        viewHeightPx = size.height
                    )
                    if (!proj.visible) continue

                    val codeText = "${node.lessonNumber}${node.subchapterCode}"
                    val isUnlocked = progress.unlockedSubchapterIds.contains(node.subchapterId)
                    val flagTier = progress.subchapterTiers[node.subchapterId] ?: 0
                    val textColor = when {
                        flagTier >= 3 -> Color(0xFF78350F)
                        flagTier == 2 -> Color(0xFF1E293B)
                        flagTier == 1 -> Color(0xFF7C2D12)
                        isUnlocked -> Color(0xFF1E3A8A)
                        else -> Color(0xFF334155)
                    }
                    val pillColor = when {
                        flagTier >= 3 -> Color(0xFFFEF08A)
                        flagTier == 2 -> Color(0xFFE2E8F0)
                        flagTier == 1 -> Color(0xFFFED7AA)
                        isUnlocked -> Color(0xFFE0F2FE)
                        else -> Color.White
                    }
                    val measured = textMeasurer.measure(
                        text = codeText,
                        style = TextStyle(
                            color = textColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                    var box: Rect? = null
                    var placedTx = 0f
                    var placedTy = 0f
                    for (dy in flagNudges) {
                        val tx = (proj.screenX - measured.size.width / 2f)
                            .coerceIn(10f, (size.width - measured.size.width - 10f).coerceAtLeast(10f))
                        val ty = (proj.screenY - measured.size.height - 4f + dy)
                            .coerceIn(10f, (maxLabelBottomY - measured.size.height).coerceAtLeast(10f))
                        val cand = Rect(tx - 6f, ty - 2f, tx + measured.size.width + 6f, ty + measured.size.height + 2f)
                        if (placedBoxes.none { it.overlaps(cand) }) {
                            box = cand
                            placedTx = tx
                            placedTy = ty
                            break
                        }
                    }
                    val finalBox = box ?: continue
                    placedBoxes.add(finalBox)
                    clickableLabels.add(finalBox to node)

                    drawRoundRect(
                        color = pillColor.copy(alpha = 0.92f),
                        topLeft = Offset(finalBox.left, finalBox.top),
                        size = Size(finalBox.width, finalBox.height),
                        cornerRadius = CornerRadius(7f, 7f)
                    )
                    drawText(textLayoutResult = measured, topLeft = Offset(placedTx, placedTy))
                }
            }
        }

        // Top-left & top-right edge arrows for stepping between lessons (in Lesson-by-Lesson close-up mode)
        val showLessonArrows = navigationMode == MountainNavigationMode.LESSON_BY_LESSON &&
            viewMode == MountainViewMode.TRAIL_CLOSEUP
        if (showLessonArrows) {
            if (focusedLessonNumber > 1) {
                Surface(
                    onClick = { focusLesson(focusedLessonNumber - 1) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(top = 72.dp, start = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Předchozí lekce",
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Lekce ${focusedLessonNumber - 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (focusedLessonNumber < maxLessonNumber) {
                Surface(
                    onClick = { focusLesson(focusedLessonNumber + 1) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 72.dp, end = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Lekce ${focusedLessonNumber + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Další lekce",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Top floating HUD: Menu button on top-left, Altitude + Streak + XP on top-right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            FilledTonalIconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Otevřít menu"
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier.clickable { showStreakSheet = true }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Terrain,
                            contentDescription = "Nadmořská výška",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${progress.currentAltitudeMeters} / ${progress.summitAltitudeMeters} m",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Série",
                                tint = StreakColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${progress.currentStreak}d · ${bivakTokens}B",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "XP",
                                tint = XpColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${progress.todayXp}/$dailyXpGoal XP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Non-intrusive visible alert when one or more Gold tents have decayed
        val firstDecayed = progress.decayedTents.firstOrNull()
        if (firstDecayed != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFFFFBEB).copy(alpha = 0.96f),
                border = BorderStroke(1.dp, Color(0xFFD97706)),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (showLessonArrows) 118.dp else 68.dp)
                    .clickable {
                        focusLesson(firstDecayed.lessonNumber)
                        selectedNode = scene.nodes.firstOrNull { it.subchapterId == firstDecayed.subchapterId }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(16.dp)
                    )
                    val count = progress.decayedTents.size
                    Text(
                        text = if (count == 1) {
                            "Stan L${firstDecayed.lessonNumber} ztrácí zlato · Obnovit"
                        } else {
                            "$count zlaté stany k obnovení (L${firstDecayed.lessonNumber})"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF92400E)
                    )
                }
            }
        }

        // Bottom-left camera status pill in Overview, or expandable Lesson Overview Drawer in Close-up
        val displayedLessonNumber = if (navigationMode == MountainNavigationMode.LESSON_BY_LESSON) {
            focusedLessonNumber
        } else {
            scene.nodes.minByOrNull { kotlin.math.abs(it.trailProgress - trailAnim.value) }?.lessonNumber
                ?: focusedLessonNumber
        }

        if (viewMode == MountainViewMode.OVERVIEW) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Celá hora · klepni na lekci",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else {
            val displayedLessonMeta = catalog.lessons.getOrNull(displayedLessonNumber - 1)
            val displayedLessonContent = displayedLessonMeta?.let { loadedLessons[it.id] }
            val displayedLessonNodes = remember(scene.nodes, displayedLessonNumber) {
                scene.nodes.filter { it.lessonNumber == displayedLessonNumber }
            }
            LessonOverviewDrawer(
                lessonNumber = displayedLessonNumber,
                totalLessons = maxLessonNumber,
                lessonMeta = displayedLessonMeta,
                lessonContent = displayedLessonContent,
                lessonNodes = displayedLessonNodes,
                progress = progress,
                expandFraction = sheetExpandAnim.value,
                collapsedHeight = collapsedSheetDp,
                expandedHeight = expandedSheetDp,
                onToggleExpand = {
                    val target = if (sheetExpandAnim.value > 0.5f) 0f else 1f
                    scope.launch { sheetExpandAnim.animateTo(target, tween(340)) }
                },
                onDragDeltaPx = { deltaPx ->
                    val next = (sheetExpandAnim.value - deltaPx / dragRangePx).coerceIn(0f, 1f)
                    scope.launch { sheetExpandAnim.snapTo(next) }
                },
                onDragEnd = { velocityPxPerSec ->
                    val target = when {
                        velocityPxPerSec < -400f -> 1f
                        velocityPxPerSec > 400f -> 0f
                        sheetExpandAnim.value >= 0.45f -> 1f
                        else -> 0f
                    }
                    scope.launch { sheetExpandAnim.animateTo(target, tween(280)) }
                },
                onSelectNode = { node ->
                    selectedNode = node
                    if (navigationMode == MountainNavigationMode.FREE_TRAIL) {
                        scope.launch { trailAnim.animateTo(node.trailProgress, tween(360)) }
                    }
                },
                onStartTestOut = onStartTestOut,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Bottom-right camera quick controls (kept above the drawer in close-up mode)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = if (viewMode == MountainViewMode.TRAIL_CLOSEUP) currentSheetHeightDp + 12.dp else 16.dp
                ),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    if (viewMode == MountainViewMode.TRAIL_CLOSEUP) {
                        enterOverview()
                    } else {
                        enterTrailCloseup()
                    }
                }
            ) {
                Icon(
                    imageVector = if (viewMode == MountainViewMode.TRAIL_CLOSEUP) {
                        Icons.Filled.Landscape
                    } else {
                        Icons.Filled.ZoomIn
                    },
                    contentDescription = if (viewMode == MountainViewMode.TRAIL_CLOSEUP) {
                        "Celá hora"
                    } else {
                        "Zpět na cestu"
                    }
                )
            }

            SmallFloatingActionButton(
                onClick = {
                    enterTrailCloseup(
                        targetProgress = activeNode?.trailProgress ?: 0.01f,
                        lessonNum = activeNode?.lessonNumber ?: 1
                    )
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Moje pozice")
            }
        }
    }

    val nodeForSheet = selectedNode
    if (nodeForSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedNode = null },
            sheetState = sheetState
        ) {
            NodeDetailSheet(
                node = nodeForSheet,
                catalog = catalog,
                lessonContent = loadedLessons[nodeForSheet.lessonId],
                progress = progress,
                onStartPass = { lesson, sub, pass, isCooldown, effectiveXp ->
                    selectedNode = null
                    onStartPass(lesson, sub, pass, isCooldown, effectiveXp)
                },
                onStartMaintenance = { lesson ->
                    selectedNode = null
                    onStartMaintenance(lesson)
                },
                onStartTestOut = { lesson ->
                    selectedNode = null
                    onStartTestOut(lesson)
                }
            )
        }
    }

    if (showStreakSheet) {
        StreakBivakSheet(
            progress = progress,
            bivakTokens = bivakTokens,
            dailyXpGoal = dailyXpGoal,
            onTogglePlannedBivak = onTogglePlannedBivak,
            onDismiss = { showStreakSheet = false }
        )
    }
}

private fun wrapAngle(rad: Float): Float {
    val twoPi = (2.0 * PI).toFloat()
    var r = (rad + PI.toFloat()) % twoPi
    if (r < 0f) r += twoPi
    return r - PI.toFloat()
}

@Composable
private fun NodeDetailSheet(
    node: Mountain3DNode,
    catalog: CourseCatalog,
    lessonContent: LessonContent?,
    progress: DashboardProgress,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass, Boolean, Int) -> Unit,
    onStartMaintenance: (LessonContent) -> Unit,
    onStartTestOut: (LessonContent) -> Unit
) {
    val meta = catalog.lessons.firstOrNull { it.number == node.lessonNumber }
    val subchapter = lessonContent?.subchapters?.firstOrNull { it.id == node.subchapterId }
    val isLessonUnlocked = progress.unlockedLessonIds.contains(node.lessonId)
    val isSubUnlocked = progress.unlockedSubchapterIds.contains(node.subchapterId)
    val subEntity = progress.subchapterProgress[node.subchapterId]
    val passesDone = subEntity?.highestPassCompleted ?: 0
    val decayInfo = progress.decayedTents.firstOrNull { it.subchapterId == node.subchapterId }

    var pendingCooldownPrompt by remember { mutableStateOf<Pair<SubchapterPass, CooldownInfo>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = if (node.isPlateau) {
                        if (decayInfo != null) {
                            "Odrolený stan · Lekce ${node.lessonNumber} · ${node.altitudeMeters} m"
                        } else {
                            "Stan (závěrečný test) · Lekce ${node.lessonNumber} · ${node.altitudeMeters} m"
                        }
                    } else {
                        "Vlajka ${node.lessonNumber}${node.subchapterCode} · ${node.altitudeMeters} m"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (meta != null) {
                Text(
                    text = "Úroveň ${meta.level}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "${node.subchapterCode}: ${node.titleDe}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        if (lessonContent != null && subchapter != null) {
            Text(
                text = "${subchapter.titleCs} — ${subchapter.focusCs}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val canTestOut = ProgressionRules.canTestOutLesson(
                lessonId = lessonContent.id,
                subchapterIds = lessonContent.subchapters.map { it.id },
                unlockedLessonIds = progress.unlockedLessonIds,
                subchapterTiers = progress.subchapterTiers
            )

            if (!isLessonUnlocked) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Pro odemčení Lekce ${lessonContent.number} dokonči Bronzový stan Lekce ${(lessonContent.number - 1).coerceAtLeast(1)}.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else if (!isSubUnlocked) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (node.isPlateau) {
                                "Pro vstup do stanu splň všechny 4 vlajky (A–D) alespoň na Bronz."
                            } else {
                                "Dokonči Bronz předchozí vlajky, aby ses dostal výš."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (canTestOut) {
                    OutlinedButton(
                        onClick = { onStartTestOut(lessonContent) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Přeskočit Lekci ${lessonContent.number} testem (odemkne Bronz)")
                    }
                }
            } else {
                if (decayInfo != null) {
                    Button(
                        onClick = { onStartMaintenance(lessonContent) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Obnovit zlato (údržbový test · +${ProgressionRules.MAINTENANCE_XP} XP)")
                    }
                }

                Text(
                    text = "Úrovně zvládnutí ($passesDone / ${subchapter.passes.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                subchapter.passes.forEach { pass ->
                    val tier = pass.resolvedTier()
                    val passCompleted = passesDone >= pass.passNumber
                    val allFlagsHaveTier = if (node.isPlateau) {
                        lessonContent.subchapters.dropLast(1).all { flag ->
                            (progress.subchapterTiers[flag.id] ?: 0) >= tier.passNumber
                        }
                    } else {
                        true
                    }
                    val passUnlocked = (pass.passNumber == 1 || passesDone >= pass.passNumber - 1) && allFlagsHaveTier
                    val cooldown = if (passUnlocked && !passCompleted) {
                        ProgressionRules.computeCooldown(
                            progress = subEntity,
                            targetTier = tier,
                            isTent = node.isPlateau,
                            currentStreak = progress.currentStreak,
                            nowMillis = progress.effectiveNowMillis
                        )
                    } else {
                        CooldownInfo(
                            isActive = false,
                            fullXp = ProgressionRules.canonicalFullXp(tier, node.isPlateau),
                            effectiveXp = ProgressionRules.canonicalFullXp(tier, node.isPlateau),
                            remainingMillis = 0L
                        )
                    }

                    OutlinedCard(
                        onClick = {
                            if (passUnlocked) {
                                if (cooldown.isActive) {
                                    pendingCooldownPrompt = pass to cooldown
                                } else {
                                    onStartPass(lessonContent, subchapter, pass, false, cooldown.effectiveXp)
                                }
                            }
                        },
                        enabled = passUnlocked,
                        border = BorderStroke(
                            width = if (passUnlocked && !passCompleted) 1.5.dp else 1.dp,
                            color = when {
                                passCompleted -> MaterialTheme.colorScheme.primary
                                passUnlocked -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        color = when {
                                            passCompleted -> when (tier) {
                                                PassTier.BRONZE -> Color(0xFFD97706)
                                                PassTier.SILVER -> Color(0xFF64748B)
                                                PassTier.GOLD -> Color(0xFFEAB308)
                                            }
                                            passUnlocked -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        shape = CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = when {
                                        passCompleted -> Icons.Filled.CheckCircle
                                        passUnlocked -> Icons.Filled.PlayArrow
                                        else -> Icons.Filled.Lock
                                    },
                                    contentDescription = null,
                                    tint = if (passCompleted) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${tier.labelCs}: ${pass.titleCs}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append("${pass.difficultyLabelCs} · ${pass.resolvedSteps().size} kroků")
                                        if (node.isPlateau && !allFlagsHaveTier) {
                                            append(" · vyžaduje všechny vlajky na ${tier.labelCs}")
                                        } else if (cooldown.isActive) {
                                            append(" · odstup ${ProgressionRules.formatDurationShort(cooldown.remainingMillis)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cooldown.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (cooldown.isActive) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "+${cooldown.fullXp} XP",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDecoration = TextDecoration.LineThrough
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "+${cooldown.effectiveXp} XP",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Text(
                                    text = "+${cooldown.effectiveXp} XP",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (canTestOut) {
                    OutlinedButton(
                        onClick = { onStartTestOut(lessonContent) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Už látku znáš? Přeskočit Lekci ${lessonContent.number} testem")
                    }
                }
            }

            pendingCooldownPrompt?.let { (targetPass, cd) ->
                CountdownConfirmDialog(
                    title = "Doporučený odstup pro paměť",
                    message = "Vyšší úroveň (${targetPass.resolvedTier().labelCs}) se nejlépe ukládá s časovým odstupem přes noc.\n\n" +
                        "Zbývá: ${ProgressionRules.formatDurationShort(cd.remainingMillis)}\n" +
                        "Odměna nyní: +${cd.effectiveXp} XP (místo plných +${cd.fullXp} XP).",
                    confirmLabel = "Spustit i tak",
                    dismissLabel = "Počkám na bonus",
                    countdownSeconds = 5,
                    isDestructive = false,
                    onConfirm = {
                        pendingCooldownPrompt = null
                        onStartPass(lessonContent, subchapter, targetPass, true, cd.effectiveXp)
                    },
                    onDismiss = { pendingCooldownPrompt = null }
                )
            }
        } else if (meta != null) {
            Text(
                text = "${meta.titleDe} — ${meta.titleCs}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Gramatika lekce: ${meta.grammarSummaryCs}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (node.isPlateau) Icons.Filled.Flag else Icons.Filled.Lock,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Tato lekce je zatím zamčená (připravujeme v další fázi po odladění Lekce 1).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }
}
