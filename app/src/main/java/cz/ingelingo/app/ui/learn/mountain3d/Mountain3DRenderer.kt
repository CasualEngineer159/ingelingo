package cz.ingelingo.app.ui.learn.mountain3d

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MountainRenderSnapshot(
    val cameraState: Camera3DState,
    val isDark: Boolean,
    val unlockedSubchapterIds: Set<String>,
    val completedSubchapterIds: Set<String>,
    val activeSubchapterId: String?,
    val unlockedMaxProgress: Float
)

/**
 * OpenGL ES 3.0 renderer drawing the 2x-scaled low-poly GLB mountain, ground base,
 * organic surface-embedded 3D dotted trail, 80 wall-glued Duolingo-style circular badges,
 * and the Summit Flag.
 */
class Mountain3DRenderer(
    private val scene: Mountain3DSceneData,
    initialSnapshot: MountainRenderSnapshot
) : GLSurfaceView.Renderer {

    @Volatile
    var snapshot: MountainRenderSnapshot = initialSnapshot

    private var viewWidth = 1
    private var viewHeight = 1

    private var skyProgram = 0
    private var litProgram = 0

    // Sky uniforms
    private var skyTopLoc = -1
    private var skyBottomLoc = -1
    private var skyVbo = 0

    // Lit uniforms
    private var litMvpLoc = -1
    private var litModelLoc = -1
    private var litColorLoc = -1
    private var litLightDirLoc = -1
    private var litSkyAmbientLoc = -1
    private var litGroundAmbientLoc = -1
    private var litFogColorLoc = -1
    private var litEyePosLoc = -1
    private var litLinearLoc = -1
    private var litUnlitBoostLoc = -1

    private class GpuMesh(
        val vbo: Int,
        val ibo: Int,
        val indexCount: Int,
        val colorRgba: FloatArray
    )

    private val mountainGpuMeshes = ArrayList<GpuMesh>()
    private var meadowMesh: GpuMesh? = null
    private var trailDotsMesh: GpuMesh? = null
    private var dotProgresses: FloatArray = FloatArray(0)
    private var indicesPerDot: Int = 0
    private var plateauHaloMesh: GpuMesh? = null
    private var nodeRimMesh: GpuMesh? = null
    private var nodeInnerMesh: GpuMesh? = null
    private var poleMesh: GpuMesh? = null
    private var flagMesh: GpuMesh? = null

    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        skyProgram = buildProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)
        skyTopLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyTop")
        skyBottomLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyBottom")

        litProgram = buildProgram(LIT_VERTEX_SHADER, LIT_FRAGMENT_SHADER)
        litMvpLoc = GLES30.glGetUniformLocation(litProgram, "uMvp")
        litModelLoc = GLES30.glGetUniformLocation(litProgram, "uModel")
        litColorLoc = GLES30.glGetUniformLocation(litProgram, "uBaseColor")
        litLightDirLoc = GLES30.glGetUniformLocation(litProgram, "uLightDir")
        litSkyAmbientLoc = GLES30.glGetUniformLocation(litProgram, "uSkyAmbient")
        litGroundAmbientLoc = GLES30.glGetUniformLocation(litProgram, "uGroundAmbient")
        litFogColorLoc = GLES30.glGetUniformLocation(litProgram, "uFogColor")
        litEyePosLoc = GLES30.glGetUniformLocation(litProgram, "uEyePos")
        litLinearLoc = GLES30.glGetUniformLocation(litProgram, "uUseLinearSrgb")
        litUnlitBoostLoc = GLES30.glGetUniformLocation(litProgram, "uUnlitBoost")

        skyVbo = uploadFloatVbo(
            floatArrayOf(
                -1f, -1f,
                1f, -1f,
                -1f, 1f,
                -1f, 1f,
                1f, -1f,
                1f, 1f
            )
        )

        mountainGpuMeshes.clear()
        for (m in scene.meshes) {
            mountainGpuMeshes.add(
                uploadInterleavedMesh(
                    positions = m.positions,
                    normals = m.normals,
                    indices = m.indices,
                    colorRgba = m.baseColorRgba
                )
            )
        }

        meadowMesh = buildEmbeddedDiscMesh(radius = scene.baseRadius * 4.5f, topHeight = 0.0f, skirtDepth = 0.25f, segments = 36)
        nodeRimMesh = buildEmbeddedDiscMesh(radius = 0.20f, topHeight = 0.022f, skirtDepth = 0.14f, segments = 24)
        nodeInnerMesh = buildEmbeddedDiscMesh(radius = 0.155f, topHeight = 0.036f, skirtDepth = 0.03f, segments = 24)
        plateauHaloMesh = buildEmbeddedDiscMesh(radius = 0.25f, topHeight = 0.014f, skirtDepth = 0.14f, segments = 24)
        poleMesh = buildCylinderPrismMesh(radius = 0.035f, height = 1.15f, segments = 8)
        flagMesh = buildFlagPennantMesh()
        buildTrailDotsMesh()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val snap = snapshot
        val isDark = snap.isDark

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Sky background
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProgram)
        if (isDark) {
            GLES30.glUniform3f(skyTopLoc, 0.04f, 0.08f, 0.15f)
            GLES30.glUniform3f(skyBottomLoc, 0.12f, 0.19f, 0.27f)
        } else {
            GLES30.glUniform3f(skyTopLoc, 0.42f, 0.69f, 0.96f)
            GLES30.glUniform3f(skyBottomLoc, 0.85f, 0.93f, 0.99f)
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)

        // 2. 3D Scene
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        val cam = Mountain3DCamera.compute(
            scene = scene,
            state = snap.cameraState,
            viewWidthPx = viewWidth.toFloat(),
            viewHeightPx = viewHeight.toFloat()
        )

        GLES30.glUseProgram(litProgram)
        // Warm afternoon sun coming from front-left-above
        GLES30.glUniform3f(litLightDirLoc, -0.52f, 0.74f, -0.42f)
        if (isDark) {
            GLES30.glUniform3f(litSkyAmbientLoc, 0.22f, 0.28f, 0.38f)
            GLES30.glUniform3f(litGroundAmbientLoc, 0.08f, 0.11f, 0.10f)
            GLES30.glUniform3f(litFogColorLoc, 0.11f, 0.17f, 0.24f)
        } else {
            GLES30.glUniform3f(litSkyAmbientLoc, 0.38f, 0.46f, 0.56f)
            GLES30.glUniform3f(litGroundAmbientLoc, 0.20f, 0.24f, 0.18f)
            GLES30.glUniform3f(litFogColorLoc, 0.82f, 0.91f, 0.98f)
        }
        GLES30.glUniform3f(litEyePosLoc, cam.eye.x, cam.eye.y, cam.eye.z)

        // Ground meadow base (shifted down 0.02 so it never z-fights with terrain base at y=0)
        meadowMesh?.let { mesh ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, -0.02f, 0f)
            Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)
            val meadowColor = if (isDark) {
                floatArrayOf(0.05f, 0.16f, 0.05f, 1f)
            } else {
                scene.meadowBaseColorRgba
            }
            drawMesh(mesh, mvpMatrix, modelMatrix, meadowColor, useLinearSrgb = !isDark, unlitBoost = 0f)
        }

        // Identity transform for world-space mountain, decor, bridge, and trail dots
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)

        // GLB mountain terrain, wooden bridge, and outer pine/rock decor meshes
        for (mesh in mountainGpuMeshes) {
            drawMesh(mesh, mvpMatrix, modelMatrix, mesh.colorRgba, useLinearSrgb = true, unlitBoost = 0f)
        }

        // Batched 3D Trail Dots split into progressed (green) & locked (slate-gray)
        trailDotsMesh?.let { mesh ->
            val dotCount = dotProgresses.size
            if (dotCount > 0 && indicesPerDot > 0) {
                var unlockedDots = 0
                val maxP = snap.unlockedMaxProgress.coerceIn(0f, 1f)
                while (unlockedDots < dotCount && dotProgresses[unlockedDots] <= maxP) {
                    unlockedDots++
                }
                if (unlockedDots > 0) {
                    drawMeshRange(
                        mesh = mesh,
                        mvp = mvpMatrix,
                        model = modelMatrix,
                        color = floatArrayOf(0.13f, 0.78f, 0.37f, 1f),
                        useLinearSrgb = false,
                        unlitBoost = 0.48f,
                        indexOffset = 0,
                        count = unlockedDots * indicesPerDot
                    )
                }
                val remainingDots = dotCount - unlockedDots
                if (remainingDots > 0) {
                    drawMeshRange(
                        mesh = mesh,
                        mvp = mvpMatrix,
                        model = modelMatrix,
                        color = if (isDark) {
                            floatArrayOf(0.52f, 0.58f, 0.66f, 1f)
                        } else {
                            floatArrayOf(0.47f, 0.53f, 0.61f, 1f)
                        },
                        useLinearSrgb = false,
                        unlitBoost = 0.48f,
                        indexOffset = unlockedDots * indicesPerDot,
                        count = remainingDots * indicesPerDot
                    )
                }
            }
        }

        // 80 Wall-Glued Duolingo Circular Nodes
        val rim = nodeRimMesh
        val inner = nodeInnerMesh
        val halo = plateauHaloMesh
        for (node in scene.nodes) {
            val isCompleted = snap.completedSubchapterIds.contains(node.subchapterId)
            val isUnlocked = snap.unlockedSubchapterIds.contains(node.subchapterId)
            val isActive = snap.activeSubchapterId == node.subchapterId

            val scaleFactor = when {
                node.isPlateau -> 1.22f
                isActive -> 1.16f
                else -> 1.0f
            }
            buildSurfaceAlignedMatrix(modelMatrix, node.position, node.normal, scaleFactor)
            Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)

            if (node.isPlateau && halo != null) {
                val haloColor = when {
                    isUnlocked || isCompleted -> floatArrayOf(0.95f, 0.68f, 0.10f, 1f)
                    else -> floatArrayOf(0.58f, 0.61f, 0.66f, 1f)
                }
                drawMesh(halo, mvpMatrix, modelMatrix, haloColor, useLinearSrgb = false, unlitBoost = 0.48f)
            }

            if (rim != null) {
                val rimColor = when {
                    isActive -> floatArrayOf(0.98f, 0.74f, 0.12f, 1f)
                    isUnlocked || isCompleted -> floatArrayOf(0.97f, 0.98f, 1.0f, 1f)
                    isDark -> floatArrayOf(0.58f, 0.63f, 0.70f, 1f)
                    else -> floatArrayOf(0.84f, 0.87f, 0.91f, 1f)
                }
                drawMesh(rim, mvpMatrix, modelMatrix, rimColor, useLinearSrgb = false, unlitBoost = 0.48f)
            }

            if (inner != null) {
                val innerColor = when {
                    isCompleted -> floatArrayOf(0.12f, 0.75f, 0.34f, 1f)
                    isActive -> floatArrayOf(0.12f, 0.62f, 0.96f, 1f)
                    isUnlocked -> floatArrayOf(0.18f, 0.48f, 0.92f, 1f)
                    isDark -> floatArrayOf(0.36f, 0.41f, 0.48f, 1f)
                    else -> floatArrayOf(0.46f, 0.51f, 0.58f, 1f)
                }
                drawMesh(inner, mvpMatrix, modelMatrix, innerColor, useLinearSrgb = false, unlitBoost = 0.48f)
            }
        }

        // Summit Flag at the mountain peak
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(
            modelMatrix,
            0,
            scene.peakPosition.x,
            scene.peakPosition.y - 0.04f,
            scene.peakPosition.z
        )
        Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)
        poleMesh?.let { drawMesh(it, mvpMatrix, modelMatrix, floatArrayOf(0.84f, 0.87f, 0.91f, 1f), false, 0.15f) }
        flagMesh?.let { drawMesh(it, mvpMatrix, modelMatrix, floatArrayOf(0.88f, 0.15f, 0.15f, 1f), false, 0.25f) }
    }

    private fun buildSurfaceAlignedMatrix(
        out: FloatArray,
        pos: Vec3,
        normal: Vec3,
        scale: Float
    ) {
        val len = sqrt(normal.x * normal.x + normal.y * normal.y + normal.z * normal.z)
        val n = if (len > 1e-5f) {
            Vec3(normal.x / len, normal.y / len, normal.z / len)
        } else {
            Vec3(0f, 1f, 0f)
        }
        val (right, forward) = buildTangentBasis(n)
        out[0] = right.x * scale; out[1] = right.y * scale; out[2] = right.z * scale; out[3] = 0f
        out[4] = n.x * scale;     out[5] = n.y * scale;     out[6] = n.z * scale;     out[7] = 0f
        out[8] = forward.x * scale; out[9] = forward.y * scale; out[10] = forward.z * scale; out[11] = 0f
        out[12] = pos.x;          out[13] = pos.y;          out[14] = pos.z;          out[15] = 1f
    }

    private fun drawMesh(
        mesh: GpuMesh,
        mvp: FloatArray,
        model: FloatArray,
        color: FloatArray,
        useLinearSrgb: Boolean,
        unlitBoost: Float
    ) {
        drawMeshRange(mesh, mvp, model, color, useLinearSrgb, unlitBoost, 0, mesh.indexCount)
    }

    private fun drawMeshRange(
        mesh: GpuMesh,
        mvp: FloatArray,
        model: FloatArray,
        color: FloatArray,
        useLinearSrgb: Boolean,
        unlitBoost: Float,
        indexOffset: Int,
        count: Int
    ) {
        if (count <= 0) return
        GLES30.glUniformMatrix4fv(litMvpLoc, 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(litModelLoc, 1, false, model, 0)
        GLES30.glUniform4fv(litColorLoc, 1, color, 0)
        GLES30.glUniform1f(litLinearLoc, if (useLinearSrgb) 1f else 0f)
        GLES30.glUniform1f(litUnlitBoostLoc, unlitBoost)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, mesh.vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.ibo)
        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES,
            count,
            GLES30.GL_UNSIGNED_INT,
            indexOffset * 4
        )
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun buildTrailDotsMesh() {
        val samples = scene.trailSamples
        if (samples.size < 2) return

        // Subdivide with midpoints between consecutive trail samples so 3-5 crisp dots
        // connect every pair of Duolingo circles smoothly without overlapping node rims.
        val subdivided = ArrayList<TrailSample3D>(samples.size * 2)
        for (i in samples.indices) {
            val s0 = samples[i]
            subdivided.add(s0)
            if (i + 1 < samples.size) {
                val s1 = samples[i + 1]
                val nx = s0.normal.x + s1.normal.x
                val ny = s0.normal.y + s1.normal.y
                val nz = s0.normal.z + s1.normal.z
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                subdivided.add(
                    TrailSample3D(
                        progress = (s0.progress + s1.progress) * 0.5f,
                        position = Vec3(
                            x = (s0.position.x + s1.position.x) * 0.5f,
                            y = (s0.position.y + s1.position.y) * 0.5f,
                            z = (s0.position.z + s1.position.z) * 0.5f
                        ),
                        normal = Vec3(nx / nLen, ny / nLen, nz / nLen),
                        outwardAzimuthRad = s0.outwardAzimuthRad
                    )
                )
            }
        }

        // Filter out trail dots that fall inside any lesson circle so dots stop cleanly at circle rims
        val filtered = subdivided.filter { sample ->
            scene.nodes.none { node ->
                val clearance = if (node.isPlateau) 0.29f else 0.24f
                val dx = sample.position.x - node.position.x
                val dy = sample.position.y - node.position.y
                val dz = sample.position.z - node.position.z
                (dx * dx + dy * dy + dz * dz) < (clearance * clearance)
            }
        }
        if (filtered.isEmpty()) return

        val segments = 12
        val radius = 0.042f
        val yTop = 0.018f
        val yBot = -0.045f
        indicesPerDot = segments * 9

        val pos = ArrayList<Float>(filtered.size * segments * 9 * 3)
        val norm = ArrayList<Float>(filtered.size * segments * 9 * 3)
        val idx = ArrayList<Int>(filtered.size * indicesPerDot)
        dotProgresses = FloatArray(filtered.size)

        filtered.forEachIndexed { dotIdx, sample ->
            dotProgresses[dotIdx] = sample.progress
            val n = sample.normal
            val (right, forward) = buildTangentBasis(n)
            val cx = sample.position.x
            val cy = sample.position.y
            val cz = sample.position.z

            fun worldPt(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
                x = cx + right.x * lx + n.x * ly + forward.x * lz,
                y = cy + right.y * lx + n.y * ly + forward.y * lz,
                z = cz + right.z * lx + n.z * ly + forward.z * lz
            )

            fun worldNorm(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
                x = right.x * lx + n.x * ly + forward.x * lz,
                y = right.y * lx + n.y * ly + forward.y * lz,
                z = right.z * lx + n.z * ly + forward.z * lz
            )

            fun addWorldTri(a: Vec3, b: Vec3, c: Vec3, wn: Vec3) {
                val base = pos.size / 3
                pos.addAll(listOf(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z))
                norm.addAll(listOf(wn.x, wn.y, wn.z, wn.x, wn.y, wn.z, wn.x, wn.y, wn.z))
                idx.addAll(listOf(base, base + 1, base + 2))
            }

            val topCenter = worldPt(0f, yTop, 0f)
            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
                val x1 = cos(a1) * radius; val z1 = sin(a1) * radius

                val top0 = worldPt(x0, yTop, z0)
                val top1 = worldPt(x1, yTop, z1)
                addWorldTri(topCenter, top0, top1, n)

                val bot0 = worldPt(x0, yBot, z0)
                val bot1 = worldPt(x1, yBot, z1)
                val midA = (a0 + a1) * 0.5f
                val sideN = worldNorm(cos(midA), 0.1f, sin(midA))
                addWorldTri(bot0, top0, top1, sideN)
                addWorldTri(bot0, top1, bot1, sideN)
            }
        }

        trailDotsMesh = uploadInterleavedMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(1f, 1f, 1f, 1f)
        )
    }

    private fun buildEmbeddedDiscMesh(
        radius: Float,
        topHeight: Float,
        skirtDepth: Float,
        segments: Int
    ): GpuMesh {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val idx = ArrayList<Int>()

        fun addTri(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, nx: Float, ny: Float, nz: Float) {
            val base = pos.size / 3
            pos.addAll(listOf(ax, ay, az, bx, by, bz, cx, cy, cz))
            norm.addAll(listOf(nx, ny, nz, nx, ny, nz, nx, ny, nz))
            idx.addAll(listOf(base, base + 1, base + 2))
        }

        val yTop = topHeight
        val yBot = -skirtDepth
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius

            // Top face
            addTri(0f, yTop, 0f, x0, yTop, z0, x1, yTop, z1, 0f, 1f, 0f)
            // Side wall / embedded skirt
            val midA = (a0 + a1) * 0.5f
            val snx = cos(midA); val snz = sin(midA)
            addTri(x0, yBot, z0, x0, yTop, z0, x1, yTop, z1, snx, 0.08f, snz)
            addTri(x0, yBot, z0, x1, yTop, z1, x1, yBot, z1, snx, 0.08f, snz)
        }

        return uploadInterleavedMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(1f, 1f, 1f, 1f)
        )
    }

    private fun buildCylinderPrismMesh(radius: Float, height: Float, segments: Int): GpuMesh {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            val nx = cos((a0 + a1) * 0.5f); val nz = sin((a0 + a1) * 0.5f)
            val base = pos.size / 3
            pos.addAll(
                listOf(
                    x0, 0f, z0,
                    x0, height, z0,
                    x1, height, z1,
                    x1, 0f, z1
                )
            )
            repeat(4) { norm.addAll(listOf(nx, 0f, nz)) }
            idx.addAll(listOf(base, base + 1, base + 2, base, base + 2, base + 3))
        }
        return uploadInterleavedMesh(pos.toFloatArray(), norm.toFloatArray(), idx.toIntArray(), floatArrayOf(1f, 1f, 1f, 1f))
    }

    private fun buildFlagPennantMesh(): GpuMesh {
        val pos = floatArrayOf(
            0f, 1.15f, 0f,
            0.55f, 0.96f, -0.34f,
            0f, 0.72f, 0f,
            0f, 1.15f, 0f,
            0f, 0.72f, 0f,
            0.55f, 0.96f, -0.34f
        )
        val norm = floatArrayOf(
            0.5f, 0f, 0.86f, 0.5f, 0f, 0.86f, 0.5f, 0f, 0.86f,
            -0.5f, 0f, -0.86f, -0.5f, 0f, -0.86f, -0.5f, 0f, -0.86f
        )
        val idx = intArrayOf(0, 1, 2, 3, 4, 5)
        return uploadInterleavedMesh(pos, norm, idx, floatArrayOf(1f, 1f, 1f, 1f))
    }

    private fun uploadInterleavedMesh(
        positions: FloatArray,
        normals: FloatArray,
        indices: IntArray,
        colorRgba: FloatArray
    ): GpuMesh {
        val vertCount = positions.size / 3
        val interleaved = FloatArray(vertCount * 6)
        for (i in 0 until vertCount) {
            val s = i * 3
            val d = i * 6
            interleaved[d] = positions[s]
            interleaved[d + 1] = positions[s + 1]
            interleaved[d + 2] = positions[s + 2]
            interleaved[d + 3] = normals[s]
            interleaved[d + 4] = normals[s + 1]
            interleaved[d + 5] = normals[s + 2]
        }
        val vbo = uploadFloatVbo(interleaved)
        val ibo = uploadIntIbo(indices)
        return GpuMesh(vbo, ibo, indices.size, colorRgba)
    }

    private fun uploadFloatVbo(data: FloatArray): Int {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val buffer: FloatBuffer = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        buffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buffer, GLES30.GL_STATIC_DRAW)
        return ids[0]
    }

    private fun uploadIntIbo(data: IntArray): Int {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val buffer: IntBuffer = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer()
            .put(data)
        buffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ids[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.size * 4, buffer, GLES30.GL_STATIC_DRAW)
        return ids[0]
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            error("GL program link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("GL shader compile failed: $log")
        }
        return shader
    }

    private companion object {
        const val SKY_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.999, 1.0);
}
"""

        const val SKY_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform vec3 uSkyTop;
uniform vec3 uSkyBottom;
out vec4 fragColor;
void main() {
    vec3 col = mix(uSkyBottom, uSkyTop, clamp(vUv.y, 0.0, 1.0));
    fragColor = vec4(col, 1.0);
}
"""

        const val LIT_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNorm;
uniform mat4 uMvp;
uniform mat4 uModel;
out vec3 vNormal;
out vec3 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = mat3(uModel) * aNorm;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

        const val LIT_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec3 vNormal;
in vec3 vWorldPos;
uniform vec4 uBaseColor;
uniform vec3 uLightDir;
uniform vec3 uSkyAmbient;
uniform vec3 uGroundAmbient;
uniform vec3 uFogColor;
uniform vec3 uEyePos;
uniform float uUseLinearSrgb;
uniform float uUnlitBoost;
out vec4 fragColor;
void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 0.0001 ? (vNormal / nLen) : vec3(0.0, 1.0, 0.0);
    vec3 l = normalize(uLightDir);
    float diff = max(dot(n, l), 0.0);
    float backDiff = max(dot(n, -l), 0.0) * 0.18;
    float hemi = n.y * 0.5 + 0.5;
    vec3 ambient = mix(uGroundAmbient, uSkyAmbient, hemi);
    vec3 baseLin = uUseLinearSrgb > 0.5 ? uBaseColor.rgb : pow(uBaseColor.rgb, vec3(2.2));
    vec3 lighting = ambient + vec3(0.88) * diff + vec3(0.35) * backDiff;
    vec3 boosted = mix(lighting, vec3(1.0), clamp(uUnlitBoost, 0.0, 1.0));
    vec3 lit = baseLin * boosted;
    vec3 srgb = pow(clamp(lit, 0.0, 1.0), vec3(1.0 / 2.2));
    float dist = length(uEyePos - vWorldPos);
    float fog = clamp((dist - 50.0) / 100.0, 0.0, 0.28);
    vec3 finalCol = mix(srgb, uFogColor, fog);
    fragColor = vec4(finalCol, uBaseColor.a);
}
"""
    }
}
