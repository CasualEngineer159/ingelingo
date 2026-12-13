package cz.ingelingo.app.ui.learn

import android.opengl.GLSurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terrain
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
import cz.ingelingo.app.ui.learn.mountain3d.Vec3
import cz.ingelingo.app.ui.theme.StreakColor
import cz.ingelingo.app.ui.theme.XpColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.hypot

/**
 * Interactive 3D Low-Poly Mountain Ascent screen rendered via OpenGL ES 3.0.
 * Camera follows the 3D winding ascent trail, zooming smoothly from trail detail to full 3D overview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MountainMapScreen(
    catalog: CourseCatalog,
    loadedLessons: Map<String, LessonContent>,
    progress: DashboardProgress,
    dailyXpGoal: Int,
    themeMode: ThemeMode,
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
                context.assets.open("models/low_poly_mountain_free.glb").use { stream ->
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
    themeMode: ThemeMode,
    onOpenDrawer: () -> Unit,
    onStartPass: (LessonContent, SubchapterContent, SubchapterPass) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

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

    val trailAnim = remember { Animatable(activeNode?.trailProgress ?: 0.01f) }
    val zoomAnim = remember { Animatable(0.78f) }
    val orbitAnim = remember { Animatable(0f) }

    var selectedNode by remember { mutableStateOf<Mountain3DNode?>(null) }

    val cameraState = Camera3DState(
        trailProgress = trailAnim.value,
        zoomFactor = zoomAnim.value,
        orbitOffsetRad = orbitAnim.value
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
        val latestZoom by rememberUpdatedState(zoomAnim.value)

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
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        scope.launch {
                            val nextZoom = (zoomAnim.value + (zoomChange - 1f) * 0.75f).coerceIn(0f, 1f)
                            zoomAnim.snapTo(nextZoom)

                            val scrollSens = viewHeightPx * (0.9f + nextZoom * 2.1f)
                            val nextProgress = (trailAnim.value + pan.y / scrollSens).coerceIn(0f, 1f)
                            trailAnim.snapTo(nextProgress)

                            val orbitSens = viewWidthPx * 0.52f
                            val rawOrbit = orbitAnim.value - pan.x / orbitSens
                            val nextOrbit = if (nextZoom > 0.35f) {
                                rawOrbit.coerceIn(-0.95f, 0.95f)
                            } else {
                                wrapAngle(rawOrbit)
                            }
                            orbitAnim.snapTo(nextOrbit)
                        }
                    }
                }
                .pointerInput(scene.nodes) {
                    detectTapGestures { tapOffset ->
                        val matrices = latestMatrices
                        var bestNode: Mountain3DNode? = null
                        var bestDist = tapRadiusPx
                        for (node in scene.nodes) {
                            if (!Mountain3DCamera.isFacingCamera(node, matrices.eye)) {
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
                            selectedNode = bestNode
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
                world = scene.peakPosition.copy(y = scene.peakPosition.y + 1.65f),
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

            // Centered short glyph inside nearby front-facing Duolingo circles when zoomed in
            if (latestZoom >= 0.50f) {
                for (node in scene.nodes) {
                    val distAlongTrail = kotlin.math.abs(node.trailProgress - trailAnim.value)
                    if (distAlongTrail > 0.22f) continue
                    if (!Mountain3DCamera.isFacingCamera(node, matrices.eye)) continue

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
                    isAvailable && latestZoom >= 0.35f -> true
                    node.isPlateau && latestZoom < 0.35f ->
                        node.lessonNumber == 1 || node.lessonNumber % 4 == 0
                    node.isPlateau -> distAlongTrail <= 0.32f
                    else -> latestZoom >= 0.82f && distAlongTrail <= 0.18f
                }
                if (!showThisLabel) continue
                if (!Mountain3DCamera.isFacingCamera(node, matrices.eye)) continue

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
                val circleOffsetPx = if (latestZoom >= 0.45f) 56f else 26f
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

        // Bottom-left camera altitude pill (when zoomed in)
        val cameraAltMeters = ((trailAnim.value * progress.summitAltitudeMeters).toInt())
            .coerceIn(0, progress.summitAltitudeMeters)

        if (zoomAnim.value > 0.12f) {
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
                    text = "Pohled: $cameraAltMeters m",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom-right camera quick controls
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
                    scope.launch {
                        zoomAnim.animateTo((zoomAnim.value + 0.25f).coerceIn(0f, 1f), tween(220))
                    }
                }
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Přiblížit")
            }

            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        zoomAnim.animateTo((zoomAnim.value - 0.25f).coerceIn(0f, 1f), tween(220))
                    }
                }
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Oddálit")
            }

            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        launch { zoomAnim.animateTo(0f, tween(380)) }
                        launch { orbitAnim.animateTo(0f, tween(380)) }
                    }
                }
            ) {
                Icon(Icons.Filled.Landscape, contentDescription = "Celá hora")
            }

            SmallFloatingActionButton(
                onClick = {
                    val targetP = activeNode?.trailProgress ?: 0.01f
                    scope.launch {
                        launch { zoomAnim.animateTo(0.78f, tween(380)) }
                        launch { trailAnim.animateTo(targetP, tween(380)) }
                        launch { orbitAnim.animateTo(0f, tween(380)) }
                    }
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
