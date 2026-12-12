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

data class MountainRenderSnapshot(
    val cameraState: Camera3DState,
    val isDark: Boolean,
    val unlockedSubchapterIds: Set<String>,
    val completedSubchapterIds: Set<String>,
    val activeSubchapterId: String?,
    val unlockedMaxProgress: Float
)

/**
 * OpenGL ES 3.0 renderer drawing the low-poly GLB mountain, ground base,
 * 3D contour-hugging ascent trail, 16 plateau ledges, 80 node gems, and the Summit Flag.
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

    private class GpuMesh(
        val vbo: Int,
        val ibo: Int,
        val indexCount: Int,
        val colorRgba: FloatArray
    )

    private val mountainGpuMeshes = ArrayList<GpuMesh>()
    private var meadowMesh: GpuMesh? = null
    private var trailMesh: GpuMesh? = null
    private var trailSegmentCounts: Int = 0
    private var plateauMesh: GpuMesh? = null
    private var gemMesh: GpuMesh? = null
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

        meadowMesh = buildDiscMesh(radius = scene.baseRadius * 2.4f, height = 0.12f, segments = 28, yOffset = -0.10f)
        plateauMesh = buildDiscMesh(radius = 0.20f, height = 0.055f, segments = 10, yOffset = -0.04f)
        gemMesh = buildOctahedronMesh(radius = 0.115f, height = 0.19f)
        poleMesh = buildCylinderPrismMesh(radius = 0.024f, height = 0.72f, segments = 6)
        flagMesh = buildFlagPennantMesh()
        buildTrailRibbonMesh()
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

        // Identity transform for world-space mountain, meadow, and trail
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)

        // Ground meadow base
        meadowMesh?.let { mesh ->
            val meadowColor = if (isDark) {
                floatArrayOf(0.14f, 0.28f, 0.16f, 1f)
            } else {
                floatArrayOf(0.32f, 0.56f, 0.31f, 1f)
            }
            drawMesh(mesh, mvpMatrix, modelMatrix, meadowColor, useLinearSrgb = false)
        }

        // GLB mountain rock + snow meshes
        for (mesh in mountainGpuMeshes) {
            drawMesh(mesh, mvpMatrix, modelMatrix, mesh.colorRgba, useLinearSrgb = true)
        }

        // 3D Trail ribbon split into unlocked (green) & locked (gray)
        trailMesh?.let { mesh ->
            val segs = trailSegmentCounts
            if (segs > 0) {
                val unlockedSegs = (snap.unlockedMaxProgress.coerceIn(0f, 1f) * segs)
                    .toInt()
                    .coerceIn(0, segs)
                if (unlockedSegs > 0) {
                    drawMeshRange(
                        mesh = mesh,
                        mvp = mvpMatrix,
                        model = modelMatrix,
                        color = floatArrayOf(0.13f, 0.77f, 0.37f, 1f),
                        useLinearSrgb = false,
                        indexOffset = 0,
                        count = unlockedSegs * 6
                    )
                }
                val remainingSegs = segs - unlockedSegs
                if (remainingSegs > 0) {
                    drawMeshRange(
                        mesh = mesh,
                        mvp = mvpMatrix,
                        model = modelMatrix,
                        color = if (isDark) {
                            floatArrayOf(0.45f, 0.50f, 0.57f, 1f)
                        } else {
                            floatArrayOf(0.68f, 0.73f, 0.79f, 1f)
                        },
                        useLinearSrgb = false,
                        indexOffset = unlockedSegs * 6,
                        count = remainingSegs * 6
                    )
                }
            }
        }

        // 16 Plateau ledges & 80 3D nodes
        val plateau = plateauMesh
        val gem = gemMesh
        for (node in scene.nodes) {
            val isCompleted = snap.completedSubchapterIds.contains(node.subchapterId)
            val isUnlocked = snap.unlockedSubchapterIds.contains(node.subchapterId)
            val isActive = snap.activeSubchapterId == node.subchapterId

            if (node.isPlateau && plateau != null) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, node.position.x, node.position.y, node.position.z)
                Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)
                val plateauColor = when {
                    isCompleted -> floatArrayOf(0.11f, 0.64f, 0.30f, 1f)
                    isUnlocked -> floatArrayOf(0.22f, 0.45f, 0.85f, 1f)
                    isDark -> floatArrayOf(0.32f, 0.36f, 0.41f, 1f)
                    else -> floatArrayOf(0.55f, 0.59f, 0.65f, 1f)
                }
                drawMesh(plateau, mvpMatrix, modelMatrix, plateauColor, useLinearSrgb = false)
            }

            if (gem != null) {
                val scaleFactor = when {
                    isActive -> 1.32f
                    node.isPlateau -> 1.15f
                    else -> 0.92f
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, node.position.x, node.position.y + 0.14f, node.position.z)
                Matrix.scaleM(modelMatrix, 0, scaleFactor, scaleFactor, scaleFactor)
                Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)
                val gemColor = when {
                    isActive -> floatArrayOf(0.96f, 0.62f, 0.04f, 1f)
                    isCompleted -> floatArrayOf(0.09f, 0.68f, 0.32f, 1f)
                    isUnlocked -> floatArrayOf(0.15f, 0.40f, 0.92f, 1f)
                    isDark -> floatArrayOf(0.36f, 0.40f, 0.46f, 1f)
                    else -> floatArrayOf(0.45f, 0.49f, 0.55f, 1f)
                }
                drawMesh(gem, mvpMatrix, modelMatrix, gemColor, useLinearSrgb = false)
            }
        }

        // Summit Flag at the mountain peak
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(
            modelMatrix,
            0,
            scene.peakPosition.x,
            scene.peakPosition.y - 0.02f,
            scene.peakPosition.z
        )
        Matrix.multiplyMM(mvpMatrix, 0, cam.viewProjMatrix, 0, modelMatrix, 0)
        poleMesh?.let { drawMesh(it, mvpMatrix, modelMatrix, floatArrayOf(0.84f, 0.87f, 0.91f, 1f), false) }
        flagMesh?.let { drawMesh(it, mvpMatrix, modelMatrix, floatArrayOf(0.88f, 0.15f, 0.15f, 1f), false) }
    }

    private fun drawMesh(
        mesh: GpuMesh,
        mvp: FloatArray,
        model: FloatArray,
        color: FloatArray,
        useLinearSrgb: Boolean
    ) {
        drawMeshRange(mesh, mvp, model, color, useLinearSrgb, 0, mesh.indexCount)
    }

    private fun drawMeshRange(
        mesh: GpuMesh,
        mvp: FloatArray,
        model: FloatArray,
        color: FloatArray,
        useLinearSrgb: Boolean,
        indexOffset: Int,
        count: Int
    ) {
        if (count <= 0) return
        GLES30.glUniformMatrix4fv(litMvpLoc, 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(litModelLoc, 1, false, model, 0)
        GLES30.glUniform4fv(litColorLoc, 1, color, 0)
        GLES30.glUniform1f(litLinearLoc, if (useLinearSrgb) 1f else 0f)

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

    private fun buildTrailRibbonMesh() {
        val samples = scene.trailSamples
        if (samples.size < 2) return
        val halfW = 0.085f
        val vertCount = samples.size * 2
        val pos = FloatArray(vertCount * 3)
        val norm = FloatArray(vertCount * 3)

        for (i in samples.indices) {
            val s = samples[i]
            val dx = cos(s.azimuthRad) * halfW
            val dz = sin(s.azimuthRad) * halfW
            val lx = s.position.x - dx
            val lz = s.position.z - dz
            val rx = s.position.x + dx
            val rz = s.position.z + dz

            val b = i * 6
            pos[b] = lx; pos[b + 1] = s.position.y; pos[b + 2] = lz
            pos[b + 3] = rx; pos[b + 4] = s.position.y; pos[b + 5] = rz

            norm[b] = 0f; norm[b + 1] = 1f; norm[b + 2] = 0f
            norm[b + 3] = 0f; norm[b + 4] = 1f; norm[b + 5] = 0f
        }

        val segs = samples.size - 1
        trailSegmentCounts = segs
        val idx = IntArray(segs * 6)
        for (i in 0 until segs) {
            val v0 = i * 2
            val v1 = v0 + 1
            val v2 = v0 + 2
            val v3 = v0 + 3
            val k = i * 6
            idx[k] = v0; idx[k + 1] = v2; idx[k + 2] = v1
            idx[k + 3] = v1; idx[k + 4] = v2; idx[k + 5] = v3
        }
        trailMesh = uploadInterleavedMesh(pos, norm, idx, floatArrayOf(1f, 1f, 1f, 1f))
    }

    private fun buildDiscMesh(radius: Float, height: Float, segments: Int, yOffset: Float): GpuMesh {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val idx = ArrayList<Int>()

        fun addTri(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, nx: Float, ny: Float, nz: Float) {
            val base = pos.size / 3
            pos.addAll(listOf(ax, ay, az, bx, by, bz, cx, cy, cz))
            norm.addAll(listOf(nx, ny, nz, nx, ny, nz, nx, ny, nz))
            idx.addAll(listOf(base, base + 1, base + 2))
        }

        val yTop = yOffset + height
        val yBot = yOffset
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius

            // Top face
            addTri(0f, yTop, 0f, x0, yTop, z0, x1, yTop, z1, 0f, 1f, 0f)
            // Side wall
            val midA = (a0 + a1) * 0.5f
            val snx = cos(midA); val snz = sin(midA)
            addTri(x0, yBot, z0, x0, yTop, z0, x1, yTop, z1, snx, 0.1f, snz)
            addTri(x0, yBot, z0, x1, yTop, z1, x1, yBot, z1, snx, 0.1f, snz)
        }

        return uploadInterleavedMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(1f, 1f, 1f, 1f)
        )
    }

    private fun buildOctahedronMesh(radius: Float, height: Float): GpuMesh {
        val top = floatArrayOf(0f, height * 0.65f, 0f)
        val bot = floatArrayOf(0f, -height * 0.35f, 0f)
        val ring = arrayOf(
            floatArrayOf(radius, 0f, 0f),
            floatArrayOf(0f, 0f, radius),
            floatArrayOf(-radius, 0f, 0f),
            floatArrayOf(0f, 0f, -radius)
        )
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val idx = ArrayList<Int>()

        fun addFacet(a: FloatArray, b: FloatArray, c: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            val base = pos.size / 3
            pos.addAll(listOf(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]))
            norm.addAll(listOf(nx, ny, nz, nx, ny, nz, nx, ny, nz))
            idx.addAll(listOf(base, base + 1, base + 2))
        }

        for (i in 0 until 4) {
            val p0 = ring[i]
            val p1 = ring[(i + 1) % 4]
            addFacet(top, p1, p0)
            addFacet(bot, p0, p1)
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
        // Point pennant perpendicular to the 225-deg front-left overview azimuth (+X, -Z) so it reads clearly
        val pos = floatArrayOf(
            0f, 0.72f, 0f,
            0.34f, 0.61f, -0.24f,
            0f, 0.44f, 0f,
            0f, 0.72f, 0f,
            0f, 0.44f, 0f,
            0.34f, 0.61f, -0.24f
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
    vec3 lit = baseLin * (ambient + vec3(0.88) * diff + vec3(0.35) * backDiff);
    vec3 srgb = pow(clamp(lit, 0.0, 1.0), vec3(1.0 / 2.2));
    float dist = length(uEyePos - vWorldPos);
    float fog = clamp((dist - 12.0) / 28.0, 0.0, 0.45);
    vec3 finalCol = mix(srgb, uFogColor, fog);
    fragColor = vec4(finalCol, uBaseColor.a);
}
"""
    }
}
