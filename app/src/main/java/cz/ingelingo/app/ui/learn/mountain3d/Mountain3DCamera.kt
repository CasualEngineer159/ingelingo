package cz.ingelingo.app.ui.learn.mountain3d

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class MountainViewMode {
    TRAIL_CLOSEUP,
    OVERVIEW
}

data class LessonCameraPose(
    val target: Vec3,
    val azimuthRad: Float,
    val elevationRad: Float,
    val distance: Float
)

data class Camera3DState(
    val trailProgress: Float = 0.01f,
    val closeupBlend: Float = 1f, // 0f = OVERVIEW (whole mountain), 1f = TRAIL_CLOSEUP
    val closeupSheetFraction: Float = 0f,
    val overviewOrbitRad: Float = 0f,
    val overviewPitchOffset: Float = 0f,
    val useLessonPose: Boolean = false,
    val lessonTarget: Vec3 = Vec3(0f, 0f, 0f),
    val lessonAzimuthRad: Float = 0f,
    val lessonElevationRad: Float = 0.38f,
    val lessonDistance: Float = 7.0f
)

data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val depthNdc: Float,
    val visible: Boolean
)

/**
 * Pure-Kotlin 3D camera & projection math supporting two distinct views:
 * - [MountainViewMode.TRAIL_CLOSEUP]: fixed-distance camera following the ascent trail.
 * - [MountainViewMode.OVERVIEW]: full-mountain view with free 360° orbit and pitch tilt.
 */
object Mountain3DCamera {

    private const val FOV_Y_DEG = 50f
    private const val NEAR_PLANE = 0.35f
    private const val FAR_PLANE = 320f
    internal val OVERVIEW_AZIMUTH_RAD = Math.toRadians(115.0).toFloat()

    data class CameraMatrices(
        val eye: Vec3,
        val target: Vec3,
        val viewMatrix: FloatArray,
        val projMatrix: FloatArray,
        val viewProjMatrix: FloatArray
    )

    fun compute(
        scene: Mountain3DSceneData,
        state: Camera3DState,
        viewWidthPx: Float,
        viewHeightPx: Float
    ): CameraMatrices {
        val safeW = viewWidthPx.coerceAtLeast(1f)
        val safeH = viewHeightPx.coerceAtLeast(1f)
        val aspect = safeW / safeH
        val tanHalfFovY = tan(Math.toRadians(FOV_Y_DEG * 0.5)).toFloat()

        val b = state.closeupBlend.coerceIn(0f, 1f)
        val blend = b * b * (3f - 2f * b)
        val sheetShift = state.closeupSheetFraction.coerceIn(0f, 1f) * blend

        val closeupEye: Vec3
        val closeupTarget: Vec3
        if (state.useLessonPose) {
            val horiz = state.lessonDistance * (1f + 0.48f * sheetShift) * cos(state.lessonElevationRad)
            val effectiveDist = state.lessonDistance * (1f + 0.48f * sheetShift)
            closeupTarget = state.lessonTarget
            closeupEye = Vec3(
                x = closeupTarget.x + cos(state.lessonAzimuthRad) * horiz,
                y = (closeupTarget.y + effectiveDist * sin(state.lessonElevationRad)).coerceAtLeast(1.3f),
                z = closeupTarget.z + sin(state.lessonAzimuthRad) * horiz
            )
        } else {
            val trailSample = scene.sampleTrailAt(state.trailProgress)
            val closeupAz = trailSample.outwardAzimuthRad
            val closeupDist = (3.9f / min(aspect, 1f)).coerceIn(4.8f, 8.6f) * (1f + 0.35f * sheetShift)
            closeupEye = Vec3(
                x = trailSample.position.x + cos(closeupAz) * closeupDist,
                y = (trailSample.position.y + 2.35f).coerceAtLeast(1.4f),
                z = trailSample.position.z + sin(closeupAz) * closeupDist
            )
            closeupTarget = Vec3(
                x = trailSample.position.x * 0.90f + scene.peakPosition.x * 0.10f,
                y = trailSample.position.y + 0.25f,
                z = trailSample.position.z * 0.90f + scene.peakPosition.z * 0.10f
            )
        }

        val overviewAz = OVERVIEW_AZIMUTH_RAD + state.overviewOrbitRad
        val overviewDist = (11.2f / (tanHalfFovY * min(aspect, 1f))).coerceIn(30.0f, 54.0f)
        val baseElevRad = Math.toRadians(24.0).toFloat()
        val elevRad = (baseElevRad + state.overviewPitchOffset).coerceIn(
            Math.toRadians(14.0).toFloat(),
            Math.toRadians(62.0).toFloat()
        )
        val overviewTarget = Vec3(0.4f, scene.peakPosition.y * 0.41f, 0f)
        val horizDist = overviewDist * cos(elevRad)
        val overviewEye = Vec3(
            x = overviewTarget.x + cos(overviewAz) * horizDist,
            y = overviewTarget.y + overviewDist * sin(elevRad),
            z = overviewTarget.z + sin(overviewAz) * horizDist
        )

        val eye = lerpVec3(overviewEye, closeupEye, blend)
        val target = lerpVec3(overviewTarget, closeupTarget, blend)

        val view = lookAt(eye, target)
        val proj = perspective(FOV_Y_DEG, aspect, NEAR_PLANE, FAR_PLANE, ndcOffsetY = 0.38f * sheetShift)
        val vp = multiplyMat4(proj, view)
        return CameraMatrices(eye, target, view, proj, vp)
    }

    /**
     * Computes the unit-length 2D screen-space direction pointing forward (uphill) along the trail
     * at [progress], so 1-finger panning in close-up mode intuitively follows the visible path.
     */
    fun computeScreenTrailTangent(
        scene: Mountain3DSceneData,
        progress: Float,
        matrices: CameraMatrices,
        viewWidthPx: Float,
        viewHeightPx: Float
    ): Pair<Float, Float> {
        val p0 = scene.sampleTrailAt((progress - 0.008f).coerceAtLeast(0f)).position
        val p1 = scene.sampleTrailAt((progress + 0.008f).coerceAtMost(1f)).position
        val s0 = projectToScreen(p0, matrices, viewWidthPx, viewHeightPx)
        val s1 = projectToScreen(p1, matrices, viewWidthPx, viewHeightPx)
        val dx = s1.screenX - s0.screenX
        val dy = s1.screenY - s0.screenY
        val len = hypot(dx, dy)
        if (len < 1e-3f) return 0f to -1f
        return (dx / len) to (dy / len)
    }

    fun projectToScreen(
        world: Vec3,
        matrices: CameraMatrices,
        viewWidthPx: Float,
        viewHeightPx: Float
    ): ProjectedPoint {
        val m = matrices.viewProjMatrix
        val x = world.x
        val y = world.y
        val z = world.z

        val cx = m[0] * x + m[4] * y + m[8] * z + m[12]
        val cy = m[1] * x + m[5] * y + m[9] * z + m[13]
        val cz = m[2] * x + m[6] * y + m[10] * z + m[14]
        val cw = m[3] * x + m[7] * y + m[11] * z + m[15]

        if (cw <= 0.05f) {
            return ProjectedPoint(0f, 0f, 1f, visible = false)
        }
        val ndcX = cx / cw
        val ndcY = cy / cw
        val ndcZ = cz / cw

        val sx = (ndcX * 0.5f + 0.5f) * viewWidthPx
        val sy = (0.5f - ndcY * 0.5f) * viewHeightPx
        val onScreen = ndcZ in -1f..1f &&
            sx in -80f..(viewWidthPx + 80f) &&
            sy in -80f..(viewHeightPx + 80f)
        return ProjectedPoint(sx, sy, ndcZ, onScreen)
    }

    /**
     * Computes a camera pose framing the entire stretch of [lessonNumber] between the previous
     * checkpoint tent (or trail start for Lesson 1) and this lesson's checkpoint tent.
     */
    fun computeLessonPose(
        scene: Mountain3DSceneData,
        lessonNumber: Int,
        viewWidthPx: Float,
        viewHeightPx: Float
    ): LessonCameraPose {
        val safeW = viewWidthPx.coerceAtLeast(1f)
        val safeH = viewHeightPx.coerceAtLeast(1f)
        val aspect = safeW / safeH
        val tanHalfFovY = tan(Math.toRadians(FOV_Y_DEG * 0.5)).toFloat()
        val tanHalfFovX = tanHalfFovY * aspect

        val lessonNodes = scene.nodes.filter { it.lessonNumber == lessonNumber }.sortedBy { it.globalIndex }
        if (lessonNodes.isEmpty()) {
            return LessonCameraPose(scene.peakPosition, 0f, 0.38f, 7.5f)
        }
        val prevTent = if (lessonNumber > 1) {
            scene.nodes.firstOrNull { it.lessonNumber == lessonNumber - 1 && it.isPlateau }
        } else null
        val endTent = lessonNodes.last()

        val keyNodes = buildList {
            if (prevTent != null) add(prevTent)
            addAll(lessonNodes)
        }

        val framePoints = ArrayList<Vec3>()
        if (prevTent != null) {
            framePoints.add(prevTent.position)
            framePoints.add(prevTent.labelAnchor)
        } else {
            scene.trailSamples.firstOrNull()?.let { framePoints.add(it.position) }
        }
        for (n in lessonNodes) {
            framePoints.add(n.position)
            framePoints.add(n.labelAnchor)
        }

        val startP = prevTent?.trailProgress ?: 0f
        val endP = endTent.trailProgress
        for (i in scene.trailSamples.indices step 4) {
            val s = scene.trailSamples[i]
            if (!s.inTunnel && s.progress in startP..endP) {
                framePoints.add(s.position)
            }
        }
        if (lessonNumber == 16) {
            framePoints.add(scene.peakPosition.copy(y = scene.peakPosition.y + 0.45f))
        }

        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        for (p in framePoints) {
            if (p.x < minX) minX = p.x; if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y; if (p.y > maxY) maxY = p.y
            if (p.z < minZ) minZ = p.z; if (p.z > maxZ) maxZ = p.z
        }
        val target = Vec3(
            x = (minX + maxX) * 0.5f,
            y = (minY + maxY) * 0.5f + 0.14f,
            z = (minZ + maxZ) * 0.5f
        )

        var sumSin = 0f
        var sumCos = 0f
        for (n in keyNodes) {
            sumSin += sin(n.outwardAzimuthRad)
            sumCos += cos(n.outwardAzimuthRad)
        }
        val baseAz = if (sumSin * sumSin + sumCos * sumCos > 1e-5f) {
            atan2(sumSin, sumCos)
        } else {
            lessonNodes.first().outwardAzimuthRad
        }

        val elevRad = Math.toRadians(if (lessonNumber == 16) 17.0 else 22.0).toFloat()
        var bestAz = baseAz
        var bestScore = Float.NEGATIVE_INFINITY
        for (degOffset in -48..48 step 8) {
            val candAz = baseAz + Math.toRadians(degOffset.toDouble()).toFloat()
            val hTest = 8.0f * cos(elevRad)
            val testEye = Vec3(
                x = target.x + cos(candAz) * hTest,
                y = (target.y + 8.0f * sin(elevRad)).coerceAtLeast(1.3f),
                z = target.z + sin(candAz) * hTest
            )
            var visibleCount = 0f
            for (kn in keyNodes) {
                val pt = Vec3(kn.position.x, kn.position.y + 0.12f, kn.position.z)
                if (!isRayOccluded(pt, testEye, scene.heightfield)) {
                    visibleCount += 1f
                }
            }
            val score = visibleCount - abs(degOffset) * 0.004f
            if (score > bestScore) {
                bestScore = score
                bestAz = candAz
            }
        }

        // Camera basis vectors matching lookAt(eye, target)
        val toEyeX = cos(bestAz) * cos(elevRad)
        val toEyeY = sin(elevRad)
        val toEyeZ = sin(bestAz) * cos(elevRad)
        val fwdX = -toEyeX; val fwdY = -toEyeY; val fwdZ = -toEyeZ
        // side = normalize(forward x (0,1,0)) = (-fz, 0, fx)
        var rx = -fwdZ; var rz = fwdX
        val rLen = hypot(rx, rz).coerceAtLeast(1e-5f)
        rx /= rLen; rz /= rLen
        // camUp = side x forward
        val ux = -rz * fwdY
        val uy = rz * fwdX - rx * fwdZ
        val uz = rx * fwdY

        val maxNdcX = 0.75f
        val maxNdcY = 0.64f
        var reqDist = 5.0f
        for (p in framePoints) {
            val dx = p.x - target.x
            val dy = p.y - target.y
            val dz = p.z - target.z
            val projRight = abs(dx * rx + dz * rz)
            val projUp = abs(dx * ux + dy * uy + dz * uz)
            val projToEye = dx * toEyeX + dy * toEyeY + dz * toEyeZ
            val dX = projToEye + projRight / (maxNdcX * tanHalfFovX)
            val dY = projToEye + projUp / (maxNdcY * tanHalfFovY)
            reqDist = max(reqDist, max(dX, dY))
        }
        val finalDist = reqDist.coerceIn(5.0f, 26.0f)
        return LessonCameraPose(target, bestAz, elevRad, finalDist)
    }

    fun isPointVisibleFromEye(
        point: Vec3,
        eye: Vec3,
        heightfield: MountainHeightfield?
    ): Boolean = !isRayOccluded(point, eye, heightfield)

    private fun isRayOccluded(
        point: Vec3,
        eye: Vec3,
        heightfield: MountainHeightfield?
    ): Boolean {
        if (heightfield == null) return false
        val vx = eye.x - point.x
        val vy = eye.y - point.y
        val vz = eye.z - point.z
        val dist = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
        val steps = 10
        val maxCheckDist = min(dist - 0.5f, 12f)
        if (maxCheckDist <= 0.8f) return false
        for (step in 2..steps) {
            val d = 0.45f + (maxCheckDist - 0.45f) * (step.toFloat() / steps.toFloat())
            val f = d / dist
            val rx = point.x + vx * f
            val ry = point.y + vy * f
            val rz = point.z + vz * f
            val h = heightfield.sampleHeight(rx, rz)
            if (h != null && h > ry + 0.36f) {
                return true
            }
        }
        return false
    }

    /**
     * Checks whether a node on the mountain wall faces toward the camera and is not occluded
     * by an intervening rock ridge or spire in the terrain heightfield.
     */
    fun isFacingCamera(
        node: Mountain3DNode,
        eye: Vec3,
        heightfield: MountainHeightfield? = null
    ): Boolean {
        val vx = eye.x - node.position.x
        val vy = eye.y - node.position.y
        val vz = eye.z - node.position.z
        val dist = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
        if (!node.isPlateau) {
            val dot = node.normal.x * (vx / dist) +
                node.normal.y * (vy / dist) +
                node.normal.z * (vz / dist)
            if (dot <= -0.22f) return false
        }
        val raisedPoint = Vec3(node.position.x, node.position.y + 0.14f, node.position.z)
        return !isRayOccluded(raisedPoint, eye, heightfield)
    }

    private fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
        x = a.x + (b.x - a.x) * t,
        y = a.y + (b.y - a.y) * t,
        z = a.z + (b.z - a.z) * t
    )

    private fun perspective(
        fovYDeg: Float,
        aspect: Float,
        near: Float,
        far: Float,
        ndcOffsetY: Float = 0f
    ): FloatArray {
        val f = 1f / tan(Math.toRadians(fovYDeg * 0.5)).toFloat()
        val nf = 1f / (near - far)
        return floatArrayOf(
            f / aspect, 0f, 0f, 0f,
            0f, f, 0f, 0f,
            0f, -ndcOffsetY, (far + near) * nf, -1f,
            0f, 0f, (2f * far * near) * nf, 0f
        )
    }

    private fun lookAt(eye: Vec3, target: Vec3): FloatArray {
        var fx = target.x - eye.x
        var fy = target.y - eye.y
        var fz = target.z - eye.z
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
        fx /= fLen; fy /= fLen; fz /= fLen

        // Cross(forward, up(0,1,0)) = side
        var sx = -fz
        val sy = 0f
        var sz = fx
        val sLen = sqrt(sx * sx + sz * sz).coerceAtLeast(1e-5f)
        sx /= sLen; sz /= sLen

        // Cross(side, forward) = true up
        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        return floatArrayOf(
            sx, ux, -fx, 0f,
            sy, uy, -fy, 0f,
            sz, uz, -fz, 0f,
            -(sx * eye.x + sy * eye.y + sz * eye.z),
            -(ux * eye.x + uy * eye.y + uz * eye.z),
            (fx * eye.x + fy * eye.y + fz * eye.z),
            1f
        )
    }

    fun multiplyMat4(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                r[col * 4 + row] =
                    a[0 * 4 + row] * b[col * 4 + 0] +
                    a[1 * 4 + row] * b[col * 4 + 1] +
                    a[2 * 4 + row] * b[col * 4 + 2] +
                    a[3 * 4 + row] * b[col * 4 + 3]
            }
        }
        return r
    }
}
