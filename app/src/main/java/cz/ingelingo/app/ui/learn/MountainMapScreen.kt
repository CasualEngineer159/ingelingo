package cz.ingelingo.app.ui.learn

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.ingelingo.app.data.local.ThemeMode
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.model.SubchapterPass
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.ui.theme.StreakColor
import cz.ingelingo.app.ui.theme.XpColor
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

private data class CameraTransform(
    val zoom: Float,
    val centerX: Float,
    val centerY: Float,
    val viewWidthPx: Float,
    val viewHeightPx: Float
) {
    fun worldToScreen(wx: Float, wy: Float): Offset = Offset(
        x = (wx - centerX) * zoom + viewWidthPx / 2f,
        y = (wy - centerY) * zoom + viewHeightPx / 2f
    )

    fun screenToWorld(sx: Float, sy: Float): WorldPoint = WorldPoint(
        x = (sx - viewWidthPx / 2f) / zoom + centerX,
        y = (sy - viewHeightPx / 2f) / zoom + centerY
    )
}

/**
 * Interactive Mountain Ascent map displaying all 16 lessons (80 subchapters + plateau camps)
 * up to the Summit Flag, with a camera locked to the winding trail trajectory.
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
    val nodes = remember(catalog) { MountainGeometry.buildNodes(catalog) }
    val activeNode = remember(nodes, progress) {
        nodes.firstOrNull { node ->
            progress.unlockedSubchapterIds.contains(node.subchapterId) &&
                !progress.completedSubchapterIds.contains(node.subchapterId)
        } ?: nodes.firstOrNull()
    }

    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val textMeasurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()

    var selectedNode by remember { mutableStateOf<MountainNode?>(null) }
    var initializedCamera by remember { mutableStateOf(false) }

    val trailAnim = remember { Animatable(activeNode?.trailProgress ?: 0.03f) }
    val zoomAnim = remember { Animatable(1f) }
    var currentMinZoom by remember { mutableFloatStateOf(0.2f) }
    var currentMaxZoom by remember { mutableFloatStateOf(2.4f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewWidthPx = with(density) { maxWidth.toPx() }
        val viewHeightPx = with(density) { maxHeight.toPx() }

        val minZoom = remember(viewWidthPx, viewHeightPx) {
            min(
                viewWidthPx / MountainGeometry.WORLD_WIDTH,
                viewHeightPx / MountainGeometry.WORLD_HEIGHT
            ) * 0.96f
        }
        val maxZoom = remember(viewWidthPx, minZoom) {
            max(viewWidthPx / 460f, minZoom * 5.0f)
        }
        val defaultZoom = remember(viewWidthPx, minZoom, maxZoom) {
            (viewWidthPx / 880f).coerceIn(minZoom, maxZoom)
        }

        LaunchedEffect(minZoom, maxZoom) {
            currentMinZoom = minZoom
            currentMaxZoom = maxZoom
            if (!initializedCamera) {
                zoomAnim.snapTo(defaultZoom)
                trailAnim.snapTo(activeNode?.trailProgress ?: 0.03f)
                initializedCamera = true
            } else {
                zoomAnim.snapTo(zoomAnim.value.coerceIn(minZoom, maxZoom))
            }
        }

        val camera = remember(
            zoomAnim.value,
            trailAnim.value,
            viewWidthPx,
            viewHeightPx,
            minZoom,
            maxZoom
        ) {
            computeCameraTransform(
                trailProgress = trailAnim.value,
                zoom = zoomAnim.value.coerceIn(minZoom, maxZoom),
                minZoom = minZoom,
                maxZoom = maxZoom,
                viewWidthPx = viewWidthPx,
                viewHeightPx = viewHeightPx
            )
        }

        val latestCamera by rememberUpdatedState(camera)

        val trailSamples = remember {
            (0..240).map { i -> MountainGeometry.pointAtProgress(i / 240f) }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(minZoom, maxZoom) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        scope.launch {
                            val nextZoom = (zoomAnim.value * zoomChange).coerceIn(minZoom, maxZoom)
                            zoomAnim.snapTo(nextZoom)
                            val spanY = MountainGeometry.BASE_Y - MountainGeometry.SUMMIT_RIDGE_Y
                            val deltaProgress = pan.y / (nextZoom * spanY)
                            val nextProgress = (trailAnim.value + deltaProgress).coerceIn(0f, 1f)
                            trailAnim.snapTo(nextProgress)
                        }
                    }
                }
                .pointerInput(nodes) {
                    detectTapGestures { tapOffset ->
                        val cam = latestCamera
                        val worldTap = cam.screenToWorld(tapOffset.x, tapOffset.y)
                        val hitRadius = max(54f, 44f / cam.zoom)
                        val hit = MountainGeometry.findNearestNode(
                            nodes = nodes,
                            worldX = worldTap.x,
                            worldY = worldTap.y,
                            maxDistanceWorld = hitRadius
                        )
                        if (hit != null) {
                            selectedNode = hit
                        }
                    }
                }
        ) {
            drawMountainScene(
                camera = camera,
                isDark = isDark,
                nodes = nodes,
                trailSamples = trailSamples,
                progress = progress,
                activeNode = activeNode,
                catalog = catalog,
                textMeasurer = textMeasurer
            )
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

        // Bottom-left camera altitude pill (hidden when zoomed out to whole mountain)
        val cameraAltMeters = ((trailAnim.value * progress.summitAltitudeMeters).toInt())
            .coerceIn(0, progress.summitAltitudeMeters)

        if (zoomAnim.value > currentMinZoom * 1.15f) {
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

        // Bottom-right camera quick controls: Zoom in/out, Whole mountain, Jump to my position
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
                        zoomAnim.animateTo(
                            (zoomAnim.value * 1.45f).coerceIn(currentMinZoom, currentMaxZoom),
                            tween(220)
                        )
                    }
                }
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Přiblížit")
            }

            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        zoomAnim.animateTo(
                            (zoomAnim.value / 1.45f).coerceIn(currentMinZoom, currentMaxZoom),
                            tween(220)
                        )
                    }
                }
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Oddálit")
            }

            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        launch { zoomAnim.animateTo(currentMinZoom, tween(350)) }
                        launch { trailAnim.animateTo(0.5f, tween(350)) }
                    }
                }
            ) {
                Icon(Icons.Filled.Landscape, contentDescription = "Celá hora")
            }

            SmallFloatingActionButton(
                onClick = {
                    val targetP = activeNode?.trailProgress ?: 0.03f
                    scope.launch {
                        launch { zoomAnim.animateTo(defaultZoom, tween(350)) }
                        launch { trailAnim.animateTo(targetP, tween(350)) }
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

private fun computeCameraTransform(
    trailProgress: Float,
    zoom: Float,
    minZoom: Float,
    maxZoom: Float,
    viewWidthPx: Float,
    viewHeightPx: Float
): CameraTransform {
    val viewWorldW = viewWidthPx / zoom
    val viewWorldH = viewHeightPx / zoom
    val trailPt = MountainGeometry.pointAtProgress(trailProgress)
    val zoomFraction = ((zoom - minZoom) / (maxZoom - minZoom).coerceAtLeast(0.001f))
        .coerceIn(0f, 1f)

    val desiredX = MountainGeometry.CENTER_X +
        (trailPt.x - MountainGeometry.CENTER_X) * zoomFraction.coerceIn(0f, 1f)

    val centerX = if (viewWorldW >= MountainGeometry.WORLD_WIDTH) {
        MountainGeometry.WORLD_WIDTH / 2f
    } else {
        val minX = viewWorldW / 2f
        val maxX = MountainGeometry.WORLD_WIDTH - viewWorldW / 2f
        desiredX.coerceIn(minX, maxX)
    }

    val centerY = if (viewWorldH >= MountainGeometry.WORLD_HEIGHT) {
        MountainGeometry.WORLD_HEIGHT / 2f
    } else {
        val minY = viewWorldH / 2f
        val maxY = MountainGeometry.WORLD_HEIGHT - viewWorldH / 2f
        trailPt.y.coerceIn(minY, maxY)
    }

    return CameraTransform(
        zoom = zoom,
        centerX = centerX,
        centerY = centerY,
        viewWidthPx = viewWidthPx,
        viewHeightPx = viewHeightPx
    )
}

private fun DrawScope.drawMountainScene(
    camera: CameraTransform,
    isDark: Boolean,
    nodes: List<MountainNode>,
    trailSamples: List<WorldPoint>,
    progress: DashboardProgress,
    activeNode: MountainNode?,
    catalog: CourseCatalog,
    textMeasurer: TextMeasurer
) {
    // 1. Sky gradient across viewport
    val skyTop = if (isDark) Color(0xFF0A1424) else Color(0xFF8EC5FC)
    val skyBottom = if (isDark) Color(0xFF1A2A3A) else Color(0xFFE0F2FE)
    drawRect(
        brush = Brush.verticalGradient(listOf(skyTop, skyBottom)),
        size = size
    )

    // 2. Distant background ridges
    val ridgeColor = if (isDark) Color(0xFF16222E) else Color(0xFFB8D4E8)
    val backRidge = Path().apply {
        val p1 = camera.worldToScreen(-600f, 4000f)
        val p2 = camera.worldToScreen(240f, 1300f)
        val p3 = camera.worldToScreen(1050f, 1980f)
        val p4 = camera.worldToScreen(1950f, 1180f)
        val p5 = camera.worldToScreen(2800f, 4000f)
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        lineTo(p5.x, p5.y)
        close()
    }
    drawPath(backRidge, color = ridgeColor)

    // 3. Main mountain silhouette (divided into subtle elevation bands)
    val meadowColor = if (isDark) Color(0xFF214229) else Color(0xFF6BAE6A)
    val rockColor = if (isDark) Color(0xFF39424B) else Color(0xFF8B96A1)
    val snowColor = if (isDark) Color(0xFFD5E1EB) else Color(0xFFF6FAFD)

    val mountainPath = Path().apply {
        val steps = 80
        val startL = camera.worldToScreen(
            MountainGeometry.CENTER_X - MountainGeometry.halfWidthAtY(MountainGeometry.BASE_Y),
            MountainGeometry.WORLD_HEIGHT
        )
        moveTo(startL.x, startL.y)
        for (i in steps downTo 0) {
            val wy = MountainGeometry.SUMMIT_PEAK_Y +
                (MountainGeometry.BASE_Y - MountainGeometry.SUMMIT_PEAK_Y) * (i / steps.toFloat())
            val hw = MountainGeometry.halfWidthAtY(wy)
            val pt = camera.worldToScreen(MountainGeometry.CENTER_X - hw, wy)
            lineTo(pt.x, pt.y)
        }
        for (i in 0..steps) {
            val wy = MountainGeometry.SUMMIT_PEAK_Y +
                (MountainGeometry.BASE_Y - MountainGeometry.SUMMIT_PEAK_Y) * (i / steps.toFloat())
            val hw = MountainGeometry.halfWidthAtY(wy)
            val pt = camera.worldToScreen(MountainGeometry.CENTER_X + hw, wy)
            lineTo(pt.x, pt.y)
        }
        val endR = camera.worldToScreen(
            MountainGeometry.CENTER_X + MountainGeometry.halfWidthAtY(MountainGeometry.BASE_Y),
            MountainGeometry.WORLD_HEIGHT
        )
        lineTo(endR.x, endR.y)
        close()
    }

    val summitScreenY = camera.worldToScreen(MountainGeometry.CENTER_X, MountainGeometry.SUMMIT_PEAK_Y).y
    val baseScreenY = camera.worldToScreen(MountainGeometry.CENTER_X, MountainGeometry.WORLD_HEIGHT).y
    drawPath(
        path = mountainPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to snowColor,
                0.18f to snowColor,
                0.28f to rockColor,
                0.62f to rockColor,
                0.76f to meadowColor,
                1.00f to meadowColor
            ),
            startY = summitScreenY,
            endY = baseScreenY
        )
    )

    // Subtle right-face shadow for 3D mountain depth
    val shadowPath = Path().apply {
        val peak = camera.worldToScreen(MountainGeometry.CENTER_X, MountainGeometry.SUMMIT_PEAK_Y)
        moveTo(peak.x, peak.y)
        val steps = 50
        for (i in 0..steps) {
            val wy = MountainGeometry.SUMMIT_PEAK_Y +
                (MountainGeometry.BASE_Y - MountainGeometry.SUMMIT_PEAK_Y) * (i / steps.toFloat())
            val hw = MountainGeometry.halfWidthAtY(wy)
            val pt = camera.worldToScreen(MountainGeometry.CENTER_X + hw, wy)
            lineTo(pt.x, pt.y)
        }
        val bottomMid = camera.worldToScreen(MountainGeometry.CENTER_X + 40f, MountainGeometry.WORLD_HEIGHT)
        lineTo(bottomMid.x, bottomMid.y)
        for (i in steps downTo 1) {
            val wy = MountainGeometry.SUMMIT_PEAK_Y +
                (MountainGeometry.BASE_Y - MountainGeometry.SUMMIT_PEAK_Y) * (i / steps.toFloat())
            val ridgeWiggle = cos(i * 0.6).toFloat() * 22f
            val pt = camera.worldToScreen(MountainGeometry.CENTER_X + ridgeWiggle, wy)
            lineTo(pt.x, pt.y)
        }
        close()
    }
    drawPath(shadowPath, color = Color.Black.copy(alpha = if (isDark) 0.25f else 0.12f))

    // 4. Summit flag at the top of the mountain
    val peakScreen = camera.worldToScreen(MountainGeometry.CENTER_X, MountainGeometry.SUMMIT_PEAK_Y)
    val poleHeight = (62f * camera.zoom).coerceAtLeast(18f)
    val poleTop = Offset(peakScreen.x, peakScreen.y - poleHeight)
    drawLine(
        color = if (isDark) Color(0xFFE5E7EB) else Color(0xFF374151),
        start = peakScreen,
        end = poleTop,
        strokeWidth = (5f * camera.zoom).coerceAtLeast(2f),
        cap = StrokeCap.Round
    )
    val flagWidth = (44f * camera.zoom).coerceAtLeast(14f)
    val flagHeight = (26f * camera.zoom).coerceAtLeast(9f)
    val flagPath = Path().apply {
        moveTo(poleTop.x, poleTop.y)
        lineTo(poleTop.x + flagWidth, poleTop.y + flagHeight * 0.45f)
        lineTo(poleTop.x, poleTop.y + flagHeight)
        close()
    }
    drawPath(flagPath, color = Color(0xFFDC2626))

    // Summit label when readable
    val summitLabel = textMeasurer.measure(
        text = "Vrchol · 2 962 m",
        style = TextStyle(
            color = if (isDark) Color.White else Color(0xFF1F2937),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    )
    drawText(
        textLayoutResult = summitLabel,
        topLeft = Offset(
            x = peakScreen.x - summitLabel.size.width / 2f,
            y = poleTop.y - summitLabel.size.height - 6f
        )
    )

    // 5. Winding trail path up the mountain
    val unlockedMaxProgress = nodes.lastOrNull {
        progress.unlockedSubchapterIds.contains(it.subchapterId)
    }?.trailProgress ?: 0f

    val fullTrailPath = Path()
    val unlockedTrailPath = Path()
    var hasUnlockedPoint = false
    trailSamples.forEachIndexed { idx, wp ->
        val p = idx / 240f
        val sp = camera.worldToScreen(wp.x, wp.y)
        if (idx == 0) {
            fullTrailPath.moveTo(sp.x, sp.y)
        } else {
            fullTrailPath.lineTo(sp.x, sp.y)
        }
        if (p <= unlockedMaxProgress) {
            if (!hasUnlockedPoint) {
                unlockedTrailPath.moveTo(sp.x, sp.y)
                hasUnlockedPoint = true
            } else {
                unlockedTrailPath.lineTo(sp.x, sp.y)
            }
        }
    }

    val trailStroke = (10f * camera.zoom).coerceIn(2.5f, 16f)
    drawPath(
        path = fullTrailPath,
        color = Color(0xFF9CA3AF).copy(alpha = 0.7f),
        style = Stroke(
            width = trailStroke,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(trailStroke * 1.4f, trailStroke * 1.1f))
        )
    )
    if (hasUnlockedPoint) {
        drawPath(
            path = unlockedTrailPath,
            color = Color(0xFF22C55E),
            style = Stroke(width = trailStroke, cap = StrokeCap.Round)
        )
    }

    // 6. Draw all 80 nodes & 16 plateau ledges
    val showSubLabels = camera.zoom >= 1.05f
    val showPlateauLabels = camera.zoom >= 0.35f

    nodes.forEach { node ->
        val sp = camera.worldToScreen(node.worldPoint.x, node.worldPoint.y)
        if (sp.y < -80f || sp.y > size.height + 80f) return@forEach

        val meta = catalog.lessons.getOrNull(node.lessonNumber - 1)
        val isAvailable = meta?.available == true
        val isCompleted = progress.completedSubchapterIds.contains(node.subchapterId)
        val isUnlocked = isAvailable && progress.unlockedSubchapterIds.contains(node.subchapterId)
        val passesDone = progress.subchapterProgress[node.subchapterId]?.highestPassCompleted ?: 0

        val baseRadius = if (node.isPlateau) 32f else 24f
        val radius = (baseRadius * camera.zoom).coerceIn(5.5f, 32f)

        // Plateau shelf under every lesson's E node
        if (node.isPlateau) {
            val shelfHalfW = (76f * camera.zoom).coerceIn(14f, 80f)
            val shelfY = sp.y + (22f * camera.zoom).coerceAtLeast(5f)
            drawLine(
                color = if (isCompleted) Color(0xFF16A34A) else Color(0xFF6B7280),
                start = Offset(sp.x - shelfHalfW, shelfY),
                end = Offset(sp.x + shelfHalfW, shelfY),
                strokeWidth = (8f * camera.zoom).coerceIn(2f, 10f),
                cap = StrokeCap.Round
            )
            if (showPlateauLabels) {
                val plateauText = "Plato L${node.lessonNumber} · ${node.altitudeMeters} m"
                val measured = textMeasurer.measure(
                    text = plateauText,
                    style = TextStyle(
                        color = if (isDark) Color(0xFFE5E7EB) else Color(0xFF111827),
                        fontSize = if (camera.zoom >= 0.72f) 11.sp else 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val preferredLeft = if (sp.x > size.width * 0.5f) {
                    sp.x - shelfHalfW - measured.size.width - 10f
                } else {
                    sp.x + shelfHalfW + 10f
                }
                val labelLeft = preferredLeft.coerceIn(
                    16f,
                    (size.width - measured.size.width - 16f).coerceAtLeast(16f)
                )
                val labelTop = (sp.y - measured.size.height / 2f)
                    .coerceIn(16f, (size.height - measured.size.height - 16f).coerceAtLeast(16f))
                drawRoundRect(
                    color = (if (isDark) Color(0xFF1F2937) else Color.White).copy(alpha = 0.88f),
                    topLeft = Offset(labelLeft - 5f, labelTop - 2f),
                    size = androidx.compose.ui.geometry.Size(
                        measured.size.width + 10f,
                        measured.size.height + 4f
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelLeft, labelTop)
                )
            }
        }

        val fillColor = when {
            isCompleted -> Color(0xFF16A34A)
            isUnlocked -> Color(0xFF2563EB)
            isAvailable -> Color(0xFF94A3B8)
            else -> Color(0xFF6B7280).copy(alpha = 0.75f)
        }

        // Active pulse ring
        if (activeNode?.subchapterId == node.subchapterId) {
            drawCircle(
                color = Color(0xFFF59E0B).copy(alpha = 0.35f),
                radius = radius * 1.48f,
                center = sp
            )
            drawCircle(
                color = Color(0xFFF59E0B),
                radius = radius * 1.24f,
                center = sp,
                style = Stroke(width = (3f * camera.zoom).coerceAtLeast(1.5f))
            )
        }

        drawCircle(color = fillColor, radius = radius, center = sp)
        drawCircle(
            color = Color.White,
            radius = radius,
            center = sp,
            style = Stroke(width = (2.5f * camera.zoom).coerceAtLeast(1f))
        )

        // Show 3-segment pass ring when zoomed in on available nodes
        if (isAvailable && camera.zoom >= 0.55f) {
            val arcRadius = radius + (5f * camera.zoom).coerceAtLeast(2f)
            for (seg in 0 until 3) {
                val startAngle = -90f + seg * 120f + 8f
                val sweepAngle = 104f
                drawArc(
                    color = if (seg < passesDone) Color(0xFF22C55E) else Color.White.copy(alpha = 0.45f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(sp.x - arcRadius, sp.y - arcRadius),
                    size = androidx.compose.ui.geometry.Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = (3.5f * camera.zoom).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                )
            }
        }

        // Code inside node + subchapter label when zoomed in
        if (camera.zoom >= 0.6f) {
            val codeLayout = textMeasurer.measure(
                text = "${node.lessonNumber}${node.subchapterCode}",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            drawText(
                textLayoutResult = codeLayout,
                topLeft = Offset(
                    sp.x - codeLayout.size.width / 2f,
                    sp.y - codeLayout.size.height / 2f
                )
            )
        }

        if (showSubLabels && isAvailable && !node.isPlateau) {
            val labelText = "${node.subchapterCode}: ${node.titleDe} ($passesDone/3)"
            val measured = textMeasurer.measure(
                text = labelText,
                style = TextStyle(
                    color = if (isDark) Color.White else Color(0xFF111827),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            val placeLeft = sp.x > size.width * 0.52f
            val preferredTx = if (placeLeft) {
                sp.x - radius - measured.size.width - 10f
            } else {
                sp.x + radius + 10f
            }
            val tx = preferredTx.coerceIn(
                16f,
                (size.width - measured.size.width - 16f).coerceAtLeast(16f)
            )
            drawRoundRect(
                color = (if (isDark) Color(0xFF1F2937) else Color.White).copy(alpha = 0.88f),
                topLeft = Offset(tx - 5f, sp.y - measured.size.height / 2f - 2f),
                size = androidx.compose.ui.geometry.Size(
                    measured.size.width + 10f,
                    measured.size.height + 4f
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(tx, sp.y - measured.size.height / 2f)
            )
        }
    }
}

@Composable
private fun NodeDetailSheet(
    node: MountainNode,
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
