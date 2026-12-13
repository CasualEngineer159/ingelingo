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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.repository.DashboardProgress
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

/**
 * Interactive 3D Low-Poly Mountain Ascent screen rendered via OpenGL ES 3.0.
 * Features two dedicated camera modes: fixed-distance trail close-up and free-orbit overview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MountainMapScreen(
    catalog: CourseCatalog,
    loadedLessons: Map<String, LessonContent>,
    progress: DashboardProgress,
    dailyXpGoal: Int,
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    onOpenDrawer: () -> Unit,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sceneData by remember { mutableStateOf<Mountain3DSceneData?>(null) }

    LaunchedEffect(catalog) {
        if (sceneData == null) {
            sceneData = withContext(Dispatchers.Default) {
                context.assets.open("models/ingelingo_mountain.glb").use { stream ->
                    GlbMountainLoader.load(stream, catalog)
                }
            }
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
        themeMode = themeMode,
        onOpenDrawer = onOpenDrawer,
        onStartPass = onStartPass,
        onStartTestOut = onStartTestOut,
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
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    onOpenDrawer: () -> Unit,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val isDark = false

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

    var viewMode by remember { mutableStateOf(MountainViewMode.TRAIL_CLOSEUP) }
    val trailAnim = remember { Animatable(activeNode?.trailProgress ?: 0.01f) }
    val closeupBlendAnim = remember { Animatable(1f) }
    val overviewOrbitAnim = remember { Animatable(0f) }
    val overviewPitchAnim = remember { Animatable(0f) }

    var selectedNode by remember { mutableStateOf<Mountain3DNode?>(null) }

    fun enterOverview() {
        viewMode = MountainViewMode.OVERVIEW
        scope.launch {
            if (closeupBlendAnim.value > 0.5f) {
                val sample = scene.sampleTrailAt(trailAnim.value)
                val startOrbit = wrapAngle(
                    sample.outwardAzimuthRad - Mountain3DCamera.OVERVIEW_AZIMUTH_RAD
                )
                overviewOrbitAnim.snapTo(startOrbit)
            }
            launch { overviewPitchAnim.animateTo(0f, tween(440)) }
            launch { closeupBlendAnim.animateTo(0f, tween(440)) }
        }
    }

    fun enterTrailCloseup(targetProgress: Float? = null) {
        viewMode = MountainViewMode.TRAIL_CLOSEUP
        scope.launch {
            launch { closeupBlendAnim.animateTo(1f, tween(440)) }
            if (targetProgress != null) {
                launch { trailAnim.animateTo(targetProgress.coerceIn(0f, 1f), tween(440)) }
            }
        }
    }

    val cameraState = Camera3DState(
        trailProgress = trailAnim.value,
        closeupBlend = closeupBlendAnim.value,
        overviewOrbitRad = overviewOrbitAnim.value,
        overviewPitchOffset = overviewPitchAnim.value
    )

    val renderSnapshot = MountainRenderSnapshot(
        cameraState = cameraState,
        isDark = isDark,
        unlockedSubchapterIds = progress.unlockedSubchapterIds,
        completedSubchapterIds = progress.completedSubchapterIds,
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

        val cameraMatrices = remember(cameraState, viewWidthPx, viewHeightPx) {
            Mountain3DCamera.compute(scene, cameraState, viewWidthPx, viewHeightPx)
        }
        val latestMatrices by rememberUpdatedState(cameraMatrices)
        val latestCloseupBlend by rememberUpdatedState(closeupBlendAnim.value)
        val latestViewMode by rememberUpdatedState(viewMode)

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
                        val matrices = latestMatrices
                        var bestNode: Mountain3DNode? = null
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
                        if (bestNode != null) {
                            if (latestViewMode == MountainViewMode.TRAIL_CLOSEUP) {
                                selectedNode = bestNode
                            } else {
                                enterTrailCloseup(bestNode.trailProgress)
                            }
                        }
                    }
                }
        ) {
            val matrices = cameraMatrices
            val placedBoxes = ArrayList<Rect>()

            // Reserve HUD areas so floating labels never overlap buttons or cards
            placedBoxes.add(Rect(0f, 0f, size.width * 0.25f, size.height * 0.14f))
            placedBoxes.add(Rect(size.width * 0.62f, 0f, size.width, size.height * 0.16f))
            placedBoxes.add(Rect(size.width * 0.78f, size.height * 0.68f, size.width, size.height))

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
                    .coerceIn(16f, (size.height - summitLabel.size.height - 16f).coerceAtLeast(16f))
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

            // Centered short glyph inside nearby front-facing Duolingo circles in trail close-up
            if (latestCloseupBlend >= 0.55f) {
                for (node in scene.nodes) {
                    val distAlongTrail = kotlin.math.abs(node.trailProgress - trailAnim.value)
                    if (distAlongTrail > 0.22f) continue
                    if (!Mountain3DCamera.isFacingCamera(node, matrices.eye, scene.heightfield)) continue

                    val centerProj = Mountain3DCamera.projectToScreen(
                        world = Vec3(
                            x = node.position.x + node.normal.x * 0.06f,
                            y = node.position.y + node.normal.y * 0.06f,
                            z = node.position.z + node.normal.z * 0.06f
                        ),
                        matrices = matrices,
                        viewWidthPx = size.width,
                        viewHeightPx = size.height
                    )
                    if (!centerProj.visible) continue

                    val glyph = if (node.isPlateau) {
                        "★"
                    } else {
                        "${node.lessonNumber}${node.subchapterCode}"
                    }
                    val glyphLayout = textMeasurer.measure(
                        text = glyph,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = if (node.isPlateau) 12.sp else 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                    val gx = centerProj.screenX - glyphLayout.size.width / 2f
                    val gy = centerProj.screenY - glyphLayout.size.height / 2f
                    if (gx in 8f..(size.width - glyphLayout.size.width - 8f) &&
                        gy in 8f..(size.height - glyphLayout.size.height - 8f)
                    ) {
                        drawText(textLayoutResult = glyphLayout, topLeft = Offset(gx, gy))
                    }
                }
            }

            // Order nodes: active + available first, then plateaus, then remaining
            val prioritized = scene.nodes.sortedBy { node ->
                val meta = catalog.lessons.getOrNull(node.lessonNumber - 1)
                when {
                    node.subchapterId == activeNode?.subchapterId -> 0
                    meta?.available == true -> 1
                    node.isPlateau -> 2
                    else -> 3
                }
            }

            for (node in prioritized) {
                val meta = catalog.lessons.getOrNull(node.lessonNumber - 1)
                val isAvailable = meta?.available == true
                val distAlongTrail = kotlin.math.abs(node.trailProgress - trailAnim.value)
                val showThisLabel = when {
                    isAvailable && latestCloseupBlend >= 0.55f -> distAlongTrail <= 0.25f || node.lessonNumber == 1
                    node.isPlateau && latestCloseupBlend < 0.55f ->
                        node.lessonNumber == 1 || node.lessonNumber % 4 == 0
                    node.isPlateau && latestCloseupBlend >= 0.55f -> distAlongTrail <= 0.28f
                    else -> false
                }
                if (!showThisLabel) continue
                if (!Mountain3DCamera.isFacingCamera(node, matrices.eye, scene.heightfield)) continue

                val proj = Mountain3DCamera.projectToScreen(
                    world = Vec3(
                        x = node.position.x + node.normal.x * 0.14f,
                        y = node.position.y + node.normal.y * 0.14f,
                        z = node.position.z + node.normal.z * 0.14f
                    ),
                    matrices = matrices,
                    viewWidthPx = size.width,
                    viewHeightPx = size.height
                )
                if (!proj.visible) continue

                val passesDone = progress.subchapterProgress[node.subchapterId]?.highestPassCompleted ?: 0
                val labelText = when {
                    isAvailable && !node.isPlateau -> "${node.lessonNumber}${node.subchapterCode}: ${node.titleDe} ($passesDone/3)"
                    isAvailable && node.isPlateau -> "Plato L${node.lessonNumber} (${passesDone}/3) · ${node.altitudeMeters} m"
                    node.isPlateau -> "Plato L${node.lessonNumber} · ${node.altitudeMeters} m"
                    else -> "${node.lessonNumber}${node.subchapterCode}"
                }

                val measured = textMeasurer.measure(
                    text = labelText,
                    style = TextStyle(
                        color = if (isDark) Color.White else Color(0xFF111827),
                        fontSize = if (isAvailable || node.isPlateau) 11.sp else 10.sp,
                        fontWeight = if (isAvailable || node.isPlateau) FontWeight.Bold else FontWeight.Medium
                    )
                )
                val circleOffsetPx = if (latestCloseupBlend >= 0.55f) 46f else 22f
                val tx = (proj.screenX - measured.size.width / 2f)
                    .coerceIn(12f, (size.width - measured.size.width - 12f).coerceAtLeast(12f))
                val ty = (proj.screenY + circleOffsetPx)
                    .coerceIn(12f, (size.height - measured.size.height - 12f).coerceAtLeast(12f))

                val box = Rect(
                    left = tx - 6f,
                    top = ty - 3f,
                    right = tx + measured.size.width + 6f,
                    bottom = ty + measured.size.height + 3f
                )
                if (placedBoxes.any { it.overlaps(box) }) continue
                placedBoxes.add(box)

                drawRoundRect(
                    color = (if (isDark) Color(0xFF1F2937) else Color.White).copy(alpha = 0.88f),
                    topLeft = Offset(box.left, box.top),
                    size = Size(box.width, box.height),
                    cornerRadius = CornerRadius(7f, 7f)
                )
                drawText(textLayoutResult = measured, topLeft = Offset(tx, ty))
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
                shadowElevation = 4.dp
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
                                text = "${progress.currentStreak}d",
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

        // Bottom-left camera status pill
        val cameraAltMeters = ((trailAnim.value * progress.summitAltitudeMeters).toInt())
            .coerceIn(0, progress.summitAltitudeMeters)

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
                text = if (viewMode == MountainViewMode.TRAIL_CLOSEUP) {
                    "Pohled: $cameraAltMeters m"
                } else {
                    "Celá hora · otáčej prstem"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Bottom-right camera quick controls (2 dedicated view controls)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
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
                    enterTrailCloseup(activeNode?.trailProgress ?: 0.01f)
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
                onStartPass = { lesson, sub, pass ->
                    selectedNode = null
                    onStartPass(lesson, sub, pass)
                },
                onStartTestOut = { lesson ->
                    selectedNode = null
                    onStartTestOut(lesson)
                }
            )
        }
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
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass) -> Unit,
    onStartTestOut: (LessonContent) -> Unit
) {
    val meta = catalog.lessons.firstOrNull { it.number == node.lessonNumber }
    val subchapter = lessonContent?.subchapters?.firstOrNull { it.id == node.subchapterId }
    val isLessonUnlocked = progress.unlockedLessonIds.contains(node.lessonId)
    val isSubUnlocked = progress.unlockedSubchapterIds.contains(node.subchapterId)
    val passesDone = progress.subchapterProgress[node.subchapterId]?.highestPassCompleted ?: 0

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
                        "Plato Lekce ${node.lessonNumber} · ${node.altitudeMeters} m"
                    } else {
                        "Lekce ${node.lessonNumber}${node.subchapterCode} · ${node.altitudeMeters} m"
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

            if (!isLessonUnlocked) {
                OutlinedButton(
                    onClick = { onStartTestOut(lessonContent) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Přeskočit Lekci ${lessonContent.number} rozřazovacím testem")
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
                            text = "Dokonči všechny 3 průchody předchozí podkapitoly, aby ses dostal výš.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                Text(
                    text = "Postup podkapitolou ($passesDone / ${subchapter.passes.size} průchody)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                subchapter.passes.forEach { pass ->
                    val passCompleted = passesDone >= pass.passNumber
                    val passUnlocked = pass.passNumber == 1 || passesDone >= pass.passNumber - 1
                    OutlinedCard(
                        onClick = {
                            if (passUnlocked) onStartPass(lessonContent, subchapter, pass)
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
                                            passCompleted -> MaterialTheme.colorScheme.primary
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
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Průchod ${pass.passNumber}: ${pass.titleCs}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${pass.difficultyLabelCs} · ${pass.exercises.size} úloh",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "+${pass.xpReward} XP",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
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
