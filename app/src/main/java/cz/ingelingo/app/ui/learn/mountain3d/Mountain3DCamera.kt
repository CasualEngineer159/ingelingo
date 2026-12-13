package cz.ingelingo.app.ui.learn.mountain3d

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Camera3DState(
    val trailProgress: Float = 0.01f,
    val zoomFactor: Float = 0.72f, // 0f = whole mountain, 1f = closest trail detail
    val orbitOffsetRad: Float = 0f
)

data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val depthNdc: Float,
    val visible: Boolean
)

/**
 * Pure-Kotlin 3D camera & projection math locked to the mountain ascent trail,
 * interpolating smoothly between whole-mountain overview and trail close-up.
 */
object Mountain3DCamera {

    private const val FOV_Y_DEG = 50f
    private const val NEAR_PLANE = 0.35f
    private const val FAR_PLANE = 240f
    private val OVERVIEW_AZIMUTH_RAD = Math.toRadians(125.0).toFloat()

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

        val trailSample = scene.sampleTrailAt(state.trailProgress)
        val closeupAz = trailSample.outwardAzimuthRad + state.orbitOffsetRad
        val closeupDist = (3.8f / min(aspect, 1f)).coerceIn(4.6f, 9.2f)
        val closeupEye = Vec3(
            x = trailSample.position.x + cos(closeupAz) * closeupDist,
            y = (trailSample.position.y + 2.5f).coerceAtLeast(1.5f),
            z = trailSample.position.z + sin(closeupAz) * closeupDist
        )
        val closeupTarget = Vec3(
            x = trailSample.position.x * 0.85f + scene.peakPosition.x * 0.15f,
            y = trailSample.position.y + 0.25f,
            z = trailSample.position.z * 0.85f + scene.peakPosition.z * 0.15f
        )

        val overviewAz = OVERVIEW_AZIMUTH_RAD + state.orbitOffsetRad
        val overviewDist = (8.8f / (tanHalfFovY * min(aspect, 1f))).coerceIn(22.0f, 40.0f)
        val overviewTarget = Vec3(0f, scene.peakPosition.y * 0.44f, 0f)
        val overviewEye = Vec3(
            x = overviewTarget.x + cos(overviewAz) * overviewDist,
            y = scene.peakPosition.y * 1.42f,
            z = overviewTarget.z + sin(overviewAz) * overviewDist
        )

        val zf = state.zoomFactor.coerceIn(0f, 1f)
        val blend = zf.pow(1.15f)

        val eye = lerpVec3(overviewEye, closeupEye, blend)
        val target = lerpVec3(overviewTarget, closeupTarget, blend)

        val view = lookAt(eye, target)
        val proj = perspective(FOV_Y_DEG, aspect, NEAR_PLANE, FAR_PLANE)
        val vp = multiplyMat4(proj, view)
        return CameraMatrices(eye, target, view, proj, vp)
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
     * Checks whether a node on the mountain wall faces toward the camera using its 3D surface normal
     * (so labels & hit targets on the hidden back side of the mountain stay cleanly hidden).
     */
    fun isFacingCamera(node: Mountain3DNode, eye: Vec3): Boolean {
        val vx = eye.x - node.position.x
        val vy = eye.y - node.position.y
        val vz = eye.z - node.position.z
        val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
        val dot = node.normal.x * (vx / vLen) +
            node.normal.y * (vy / vLen) +
            node.normal.z * (vz / vLen)
        return dot > -0.10f
    }

    private fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
        x = a.x + (b.x - a.x) * t,
        y = a.y + (b.y - a.y) * t,
        z = a.z + (b.z - a.z) * t
    )

    private fun perspective(fovYDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / tan(Math.toRadians(fovYDeg * 0.5)).toFloat()
        val nf = 1f / (near - far)
        return floatArrayOf(
            f / aspect, 0f, 0f, 0f,
            0f, f, 0f, 0f,
            0f, 0f, (far + near) * nf, -1f,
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
