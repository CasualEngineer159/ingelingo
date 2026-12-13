package cz.ingelingo.app.ui.learn.mountain3d

import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.repository.SUMMIT_ALTITUDE_METERS
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)

data class MountainMeshData(
    val name: String,
    val positions: FloatArray,
    val normals: FloatArray,
    val indices: IntArray,
    val baseColorRgba: FloatArray
)

data class TrailSample3D(
    val progress: Float,
    val position: Vec3,
    val normal: Vec3,
    val outwardAzimuthRad: Float
)

data class Mountain3DNode(
    val globalIndex: Int,
    val lessonNumber: Int,
    val lessonId: String,
    val subchapterCode: String,
    val subchapterId: String,
    val titleDe: String,
    val isPlateau: Boolean,
    val altitudeMeters: Int,
    val trailProgress: Float,
    val position: Vec3,
    val normal: Vec3,
    val outwardAzimuthRad: Float
)

class MountainHeightfield(
    private val minX: Float,
    private val maxX: Float,
    private val minZ: Float,
    private val maxZ: Float,
    private val gridSize: Int,
    private val heights: FloatArray
) {
    fun sampleHeight(x: Float, z: Float): Float? {
        val fx = ((x - minX) / (maxX - minX)) * (gridSize - 1)
        val fz = ((z - minZ) / (maxZ - minZ)) * (gridSize - 1)
        val ix = fx.toInt()
        val iz = fz.toInt()
        if (ix < 0 || iz < 0 || ix >= gridSize - 1 || iz >= gridSize - 1) return null

        val h00 = heights[ix * gridSize + iz]
        val h10 = heights[(ix + 1) * gridSize + iz]
        val h01 = heights[ix * gridSize + (iz + 1)]
        val h11 = heights[(ix + 1) * gridSize + (iz + 1)]
        if (h00.isNaN() || h10.isNaN() || h01.isNaN() || h11.isNaN()) return null

        val tx = fx - ix
        val tz = fz - iz
        val a = h00 * (1f - tx) + h10 * tx
        val b = h01 * (1f - tx) + h11 * tx
        return a * (1f - tz) + b * tz
    }

    fun sampleNormal(x: Float, z: Float, eps: Float = 0.58f): Vec3 {
        val offsets = arrayOf(
            0f to 0f,
            eps to 0f,
            -eps to 0f,
            0f to eps,
            0f to -eps
        )
        val weights = floatArrayOf(2f, 1f, 1f, 1f, 1f)
        var sx = 0f
        var sy = 0f
        var sz = 0f
        val d = eps * 0.65f
        for (i in offsets.indices) {
            val ox = x + offsets[i].first
            val oz = z + offsets[i].second
            val c = sampleHeight(ox, oz) ?: continue
            val hL = sampleHeight(ox - d, oz) ?: c
            val hR = sampleHeight(ox + d, oz) ?: c
            val hD = sampleHeight(ox, oz - d) ?: c
            val hU = sampleHeight(ox, oz + d) ?: c
            val w = weights[i]
            val local = normalizeVec3(Vec3(hL - hR, 2f * d, hD - hU))
            sx += local.x * w
            sy += local.y * w
            sz += local.z * w
        }
        if (sx == 0f && sy == 0f && sz == 0f) return Vec3(0f, 1f, 0f)
        // Bias upward gently so jagged low-poly ridge crests never flip circles sideways edge-on
        return normalizeVec3(Vec3(sx, sy + 1.35f, sz))
    }

    /**
     * Computes a world-space center point and unit surface normal for a flat disc (circle/dot)
     * of given [radius] so it sits flush against the mountain wall without z-fighting or clipping
     * into adjacent low-poly facets.
     */
    fun computeSurfaceEmbeddedPosition(
        x: Float,
        z: Float,
        radius: Float,
        minLift: Float,
        fallbackY: Float
    ): Pair<Vec3, Vec3> {
        val hC = sampleHeight(x, z) ?: fallbackY
        val normal = sampleNormal(x, z)
        val (right, forward) = buildTangentBasis(normal)
        var maxProtrusion = 0f
        for (i in 0 until 8) {
            val angle = (2.0 * PI * i / 8.0).toFloat()
            val c = cos(angle) * radius
            val s = sin(angle) * radius
            val px = x + right.x * c + forward.x * s
            val py = hC + right.y * c + forward.y * s
            val pz = z + right.z * c + forward.z * s
            val hp = sampleHeight(px, pz)
            if (hp != null) {
                val dx = px - x
                val dy = hp - hC
                val dz = pz - z
                val protrusion = dx * normal.x + dy * normal.y + dz * normal.z
                if (protrusion > maxProtrusion) {
                    maxProtrusion = protrusion
                }
            }
        }
        val lift = max(minLift, min(maxProtrusion + 0.028f, 0.24f))
        val pos = Vec3(
            x = x + normal.x * lift,
            y = hC + normal.y * lift,
            z = z + normal.z * lift
        )
        return pos to normal
    }
}

data class Mountain3DSceneData(
    val meshes: List<MountainMeshData>,
    val peakPosition: Vec3,
    val baseRadius: Float,
    val trailSamples: List<TrailSample3D>,
    val nodes: List<Mountain3DNode>
) {
    fun sampleTrailAt(progress: Float): TrailSample3D {
        if (trailSamples.isEmpty()) {
            return TrailSample3D(0f, peakPosition, Vec3(0f, 1f, 0f), 0f)
        }
        val p = progress.coerceIn(0f, 1f)
        val scaled = p * (trailSamples.size - 1)
        val i0 = scaled.toInt().coerceIn(0, trailSamples.size - 1)
        val i1 = (i0 + 1).coerceIn(0, trailSamples.size - 1)
        val frac = scaled - i0
        val s0 = trailSamples[i0]
        val s1 = trailSamples[i1]
        return TrailSample3D(
            progress = p,
            position = lerpVec3(s0.position, s1.position, frac),
            normal = normalizeVec3(lerpVec3(s0.normal, s1.normal, frac)),
            outwardAzimuthRad = lerpAngle(s0.outwardAzimuthRad, s1.outwardAzimuthRad, frac)
        )
    }
}

private fun normalizeVec3(v: Vec3): Vec3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
    if (len < 1e-5f) return Vec3(0f, 1f, 0f)
    return Vec3(v.x / len, v.y / len, v.z / len)
}

private fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
    x = a.x + (b.x - a.x) * t,
    y = a.y + (b.y - a.y) * t,
    z = a.z + (b.z - a.z) * t
)

internal fun buildTangentBasis(normal: Vec3): Pair<Vec3, Vec3> {
    val n = normalizeVec3(normal)
    val ref = if (kotlin.math.abs(n.y) < 0.92f) Vec3(0f, 1f, 0f) else Vec3(0f, 0f, 1f)
    // right = normalize(ref x n)
    val rx = ref.y * n.z - ref.z * n.y
    val ry = ref.z * n.x - ref.x * n.z
    val rz = ref.x * n.y - ref.y * n.x
    val right = normalizeVec3(Vec3(rx, ry, rz))
    // forward = n x right
    val fx = n.y * right.z - n.z * right.y
    val fy = n.z * right.x - n.x * right.z
    val fz = n.x * right.y - n.y * right.x
    val forward = normalizeVec3(Vec3(fx, fy, fz))
    return right to forward
}

private fun lerpAngle(a: Float, b: Float, t: Float): Float {
    var diff = (b - a) % (2f * PI.toFloat())
    if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
    if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
    return a + diff * t
}

/**
 * Pure-Kotlin GLB v2 loader that parses the low-poly mountain meshes, builds a surface heightfield,
 * and generates a smooth contour-hugging 3D ascent trail with 80 lesson/subchapter nodes.
 */
object GlbMountainLoader {

    private val json = Json { ignoreUnknownKeys = true }

    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942
    private const val COMPONENT_UNSIGNED_SHORT = 5123
    private const val COMPONENT_UNSIGNED_INT = 5125

    @Serializable
    private data class GltfRoot(
        val bufferViews: List<GltfBufferView> = emptyList(),
        val accessors: List<GltfAccessor> = emptyList(),
        val materials: List<GltfMaterial> = emptyList(),
        val meshes: List<GltfMesh> = emptyList()
    )

    @Serializable
    private data class GltfBufferView(
        val byteOffset: Int = 0,
        val byteLength: Int = 0,
        val byteStride: Int? = null
    )

    @Serializable
    private data class GltfAccessor(
        val bufferView: Int = 0,
        val byteOffset: Int = 0,
        val componentType: Int = 0,
        val count: Int = 0
    )

    @Serializable
    private data class GltfMaterial(
        val pbrMetallicRoughness: GltfPbr? = null
    )

    @Serializable
    private data class GltfPbr(
        val baseColorFactor: List<Float> = listOf(0.5f, 0.5f, 0.5f, 1f)
    )

    @Serializable
    private data class GltfMesh(
        val name: String = "",
        val primitives: List<GltfPrimitive> = emptyList()
    )

    @Serializable
    private data class GltfPrimitive(
        val attributes: GltfAttributes,
        val indices: Int? = null,
        val material: Int? = null
    )

    @Serializable
    private data class GltfAttributes(
        @SerialName("POSITION") val position: Int,
        @SerialName("NORMAL") val normal: Int? = null
    )

    fun load(glbStream: InputStream, catalog: CourseCatalog): Mountain3DSceneData {
        val bytes = glbStream.use { it.readBytes() }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val magic = buf.int
        val version = buf.int
        buf.int // total length
        require(magic == GLB_MAGIC && version == 2) { "Unsupported GLB header" }

        var gltfJson: String? = null
        var binBytes: ByteArray? = null

        while (buf.remaining() >= 8) {
            val chunkLen = buf.int
            val chunkType = buf.int
            val chunkData = ByteArray(chunkLen)
            buf.get(chunkData)
            when (chunkType) {
                CHUNK_JSON -> gltfJson = chunkData.toString(Charsets.UTF_8).trimEnd('\u0000', ' ')
                CHUNK_BIN -> binBytes = chunkData
            }
        }

        val root = json.decodeFromString<GltfRoot>(requireNotNull(gltfJson) { "Missing JSON chunk" })
        val bin = ByteBuffer.wrap(requireNotNull(binBytes) { "Missing BIN chunk" })
            .order(ByteOrder.LITTLE_ENDIAN)

        data class RawMesh(
            val name: String,
            val positions: FloatArray,
            val normals: FloatArray,
            val indices: IntArray,
            val color: FloatArray
        )

        val rawMeshes = ArrayList<RawMesh>()
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (mesh in root.meshes) {
            for (prim in mesh.primitives) {
                val pos = readVec3(root, bin, prim.attributes.position)
                val norm = prim.attributes.normal?.let { readVec3(root, bin, it) }
                    ?: FloatArray(pos.size)
                val idx = prim.indices?.let { readIndices(root, bin, it) }
                    ?: IntArray(pos.size / 3) { it }
                val color = prim.material?.let { matIdx ->
                    root.materials.getOrNull(matIdx)?.pbrMetallicRoughness?.baseColorFactor?.toFloatArray()
                } ?: floatArrayOf(0.5f, 0.5f, 0.5f, 1f)

                var i = 0
                while (i < pos.size) {
                    val x = pos[i]
                    val y = pos[i + 1]
                    val z = pos[i + 2]
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                    if (z < minZ) minZ = z
                    if (z > maxZ) maxZ = z
                    i += 3
                }
                rawMeshes.add(RawMesh(mesh.name, pos, norm, idx, color))
            }
        }

        val cx = (minX + maxX) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val spanXZ = max(maxX - minX, maxZ - minZ).coerceAtLeast(1e-4f)
        val scale = 20.0f / spanXZ

        val normalizedMeshes = ArrayList<MountainMeshData>(rawMeshes.size)
        var peakX = 0f
        var peakY = Float.NEGATIVE_INFINITY
        var peakZ = 0f
        var normMinX = Float.POSITIVE_INFINITY
        var normMaxX = Float.NEGATIVE_INFINITY
        var normMinZ = Float.POSITIVE_INFINITY
        var normMaxZ = Float.NEGATIVE_INFINITY

        for (rm in rawMeshes) {
            val scaledPos = FloatArray(rm.positions.size)
            var i = 0
            while (i < rm.positions.size) {
                val nx = (rm.positions[i] - cx) * scale
                val ny = (rm.positions[i + 1] - minY) * scale
                val nz = (rm.positions[i + 2] - cz) * scale
                scaledPos[i] = nx
                scaledPos[i + 1] = ny
                scaledPos[i + 2] = nz
                if (ny > peakY) {
                    peakY = ny
                    peakX = nx
                    peakZ = nz
                }
                if (nx < normMinX) normMinX = nx
                if (nx > normMaxX) normMaxX = nx
                if (nz < normMinZ) normMinZ = nz
                if (nz > normMaxZ) normMaxZ = nz
                i += 3
            }
            normalizedMeshes.add(
                MountainMeshData(
                    name = rm.name,
                    positions = scaledPos,
                    normals = rm.normals,
                    indices = rm.indices,
                    baseColorRgba = rm.color
                )
            )
        }

        val heightfield = buildHeightfield(
            meshes = normalizedMeshes,
            minX = normMinX - 0.1f,
            maxX = normMaxX + 0.1f,
            minZ = normMinZ - 0.1f,
            maxZ = normMaxZ + 0.1f
        )

        val peak = Vec3(peakX, peakY, peakZ)
        val trailSamples = buildTrailSamples(peak, heightfield)
        val nodes = buildNodes(catalog, trailSamples, heightfield)
        val baseRadius = max(normMaxX - normMinX, normMaxZ - normMinZ) * 0.55f

        return Mountain3DSceneData(
            meshes = normalizedMeshes,
            peakPosition = peak,
            baseRadius = baseRadius,
            trailSamples = trailSamples,
            nodes = nodes
        )
    }

    private fun buildHeightfield(
        meshes: List<MountainMeshData>,
        minX: Float,
        maxX: Float,
        minZ: Float,
        maxZ: Float,
        gridSize: Int = 128
    ): MountainHeightfield {
        val heights = FloatArray(gridSize * gridSize) { Float.NaN }
        val spanX = maxX - minX
        val spanZ = maxZ - minZ

        fun cellX(ix: Int) = minX + spanX * ix / (gridSize - 1)
        fun cellZ(iz: Int) = minZ + spanZ * iz / (gridSize - 1)

        for (mesh in meshes) {
            val p = mesh.positions
            val idx = mesh.indices
            var k = 0
            while (k + 2 < idx.size) {
                val i0 = idx[k] * 3
                val i1 = idx[k + 1] * 3
                val i2 = idx[k + 2] * 3

                val ax = p[i0]; val ay = p[i0 + 1]; val az = p[i0 + 2]
                val bx = p[i1]; val by = p[i1 + 1]; val bz = p[i1 + 2]
                val cx = p[i2]; val cy = p[i2 + 1]; val cz = p[i2 + 2]

                val triMinX = min(ax, min(bx, cx))
                val triMaxX = max(ax, max(bx, cx))
                val triMinZ = min(az, min(bz, cz))
                val triMaxZ = max(az, max(bz, cz))

                val ix0 = (((triMinX - minX) / spanX) * (gridSize - 1)).toInt().coerceIn(0, gridSize - 1)
                val ix1 = ((((triMaxX - minX) / spanX) * (gridSize - 1)).toInt() + 1).coerceIn(0, gridSize - 1)
                val iz0 = (((triMinZ - minZ) / spanZ) * (gridSize - 1)).toInt().coerceIn(0, gridSize - 1)
                val iz1 = ((((triMaxZ - minZ) / spanZ) * (gridSize - 1)).toInt() + 1).coerceIn(0, gridSize - 1)

                val v0x = cx - ax; val v0z = cz - az
                val v1x = bx - ax; val v1z = bz - az
                val den = v0x * v1z - v1x * v0z
                if (kotlin.math.abs(den) > 1e-10f) {
                    for (ix in ix0..ix1) {
                        val x = cellX(ix)
                        for (iz in iz0..iz1) {
                            val z = cellZ(iz)
                            val v2x = x - ax; val v2z = z - az
                            val u = (v2x * v1z - v1x * v2z) / den
                            val v = (v0x * v2z - v2x * v0z) / den
                            if (u >= -1e-4f && v >= -1e-4f && u + v <= 1.0001f) {
                                val y = ay + u * (cy - ay) + v * (by - ay)
                                val cellIdx = ix * gridSize + iz
                                if (heights[cellIdx].isNaN() || y > heights[cellIdx]) {
                                    heights[cellIdx] = y
                                }
                            }
                        }
                    }
                }
                k += 3
            }
        }

        return MountainHeightfield(minX, maxX, minZ, maxZ, gridSize, heights)
    }

    private val ORGANIC_WAYPOINTS_XZ: List<Pair<Float, Float>> = listOf(
        -5.92f to  4.32f,
        -3.60f to  7.40f,
         0.40f to  8.00f,
         3.80f to  5.76f,
         6.48f to  3.20f,
         6.72f to -0.04f,
         4.92f to -3.48f,
         2.72f to -6.70f,
        -0.58f to -6.52f,
        -1.64f to -4.42f,
        -4.52f to -2.84f,
        -6.58f to -1.48f,
        -5.42f to  1.56f,
        -2.16f to  3.20f,
         1.44f to  4.88f,
         3.52f to  3.66f,
         4.66f to  1.28f,
         3.64f to -1.32f,
         2.40f to -4.08f,
         0.56f to -4.64f,
        -0.64f to -2.72f,
         0.14f to -1.06f,
         1.60f to -0.30f,
         2.44f to -1.70f,
         1.84f to -3.26f,
         0.56f to -3.50f,
         0.16f to -2.18f,
         0.98f to -1.86f,
         1.20f to -2.46f
    )

    private fun catmullRomXZ(
        p0: Pair<Float, Float>,
        p1: Pair<Float, Float>,
        p2: Pair<Float, Float>,
        p3: Pair<Float, Float>,
        t: Float
    ): Pair<Float, Float> {
        val t2 = t * t
        val t3 = t2 * t
        val x = 0.5f * (
            2f * p1.first +
                (-p0.first + p2.first) * t +
                (2f * p0.first - 5f * p1.first + 4f * p2.first - p3.first) * t2 +
                (-p0.first + 3f * p1.first - 3f * p2.first + p3.first) * t3
            )
        val z = 0.5f * (
            2f * p1.second +
                (-p0.second + p2.second) * t +
                (2f * p0.second - 5f * p1.second + 4f * p2.second - p3.second) * t2 +
                (-p0.second + 3f * p1.second - 3f * p2.second + p3.second) * t3
            )
        return x to z
    }

    private fun buildTrailSamples(
        peak: Vec3,
        heightfield: MountainHeightfield,
        count: Int = 360
    ): List<TrailSample3D> {
        val dense = ArrayList<Vec3>(ORGANIC_WAYPOINTS_XZ.size * 20)
        val wpCount = ORGANIC_WAYPOINTS_XZ.size
        for (i in 0 until wpCount - 1) {
            val p0 = ORGANIC_WAYPOINTS_XZ[(i - 1).coerceAtLeast(0)]
            val p1 = ORGANIC_WAYPOINTS_XZ[i]
            val p2 = ORGANIC_WAYPOINTS_XZ[i + 1]
            val p3 = ORGANIC_WAYPOINTS_XZ[(i + 2).coerceAtMost(wpCount - 1)]
            val substeps = 20
            for (s in 0 until substeps) {
                val (x, z) = catmullRomXZ(p0, p1, p2, p3, s.toFloat() / substeps.toFloat())
                val y = heightfield.sampleHeight(x, z) ?: 0f
                dense.add(Vec3(x, y, z))
            }
        }
        val lastWp = ORGANIC_WAYPOINTS_XZ.last()
        dense.add(Vec3(lastWp.first, heightfield.sampleHeight(lastWp.first, lastWp.second) ?: peak.y, lastWp.second))

        val cumDist = FloatArray(dense.size)
        for (i in 1 until dense.size) {
            val a = dense[i - 1]
            val b = dense[i]
            val segLen = sqrt(
                (b.x - a.x) * (b.x - a.x) +
                    (b.y - a.y) * (b.y - a.y) +
                    (b.z - a.z) * (b.z - a.z)
            )
            cumDist[i] = cumDist[i - 1] + segLen
        }
        val totalLength = cumDist.last().coerceAtLeast(1e-4f)

        val resampledXZ = ArrayList<Vec3>(count)
        val rawAzimuths = FloatArray(count)
        val rawNormals = ArrayList<Vec3>(count)
        val rawPositions = ArrayList<Vec3>(count)

        var segIdx = 0
        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1).toFloat()
            val targetDist = totalLength * t
            while (segIdx < cumDist.size - 2 && cumDist[segIdx + 1] < targetDist) {
                segIdx++
            }
            val segSpan = (cumDist[segIdx + 1] - cumDist[segIdx]).coerceAtLeast(1e-6f)
            val f = ((targetDist - cumDist[segIdx]) / segSpan).coerceIn(0f, 1f)
            val p0 = dense[segIdx]
            val p1 = dense[segIdx + 1]
            val x = p0.x + (p1.x - p0.x) * f
            val z = p0.z + (p1.z - p0.z) * f
            val interpY = p0.y + (p1.y - p0.y) * f
            resampledXZ.add(Vec3(x, interpY, z))

            val (pos, norm) = heightfield.computeSurfaceEmbeddedPosition(
                x = x,
                z = z,
                radius = 0.065f,
                minLift = 0.032f,
                fallbackY = interpY
            )
            rawPositions.add(pos)
            rawNormals.add(norm)

            val normHorizLen = hypot(norm.x, norm.z)
            val slopeAz = if (normHorizLen > 0.04f) {
                atan2(norm.z / normHorizLen, norm.x / normHorizLen)
            } else {
                atan2(z - (-0.5f), x - 0.5f)
            }
            val radialAz = atan2(z - (-0.5f), x - 0.5f)
            // Weight radial outward slightly more near the steep upper summit cone
            val radialWeight = (0.28f + t * 0.45f).coerceIn(0.25f, 0.75f)
            rawAzimuths[i] = lerpAngle(slopeAz, radialAz, radialWeight)
        }

        // 7-tap angular smoothing so camera orbiting stays silky smooth across ridge corners
        val samples = ArrayList<TrailSample3D>(count)
        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1).toFloat()
            val baseAz = rawAzimuths[i]
            var sumSin = 0f
            var sumCos = 0f
            for (d in -3..3) {
                val j = (i + d).coerceIn(0, count - 1)
                val w = (4 - kotlin.math.abs(d)).toFloat()
                val ang = rawAzimuths[j]
                sumSin += sin(ang) * w
                sumCos += cos(ang) * w
            }
            val smoothAz = if (sumSin * sumSin + sumCos * sumCos > 1e-6f) {
                atan2(sumSin, sumCos)
            } else {
                baseAz
            }
            samples.add(
                TrailSample3D(
                    progress = t,
                    position = rawPositions[i],
                    normal = rawNormals[i],
                    outwardAzimuthRad = smoothAz
                )
            )
        }
        return samples
    }

    private fun buildNodes(
        catalog: CourseCatalog,
        trailSamples: List<TrailSample3D>,
        heightfield: MountainHeightfield
    ): List<Mountain3DNode> {
        val codes = listOf("A", "B", "C", "D", "E")
        val totalLessons = catalog.lessons.size.coerceAtLeast(1)
        val totalNodes = (totalLessons * 5).coerceAtLeast(2)
        val nodes = ArrayList<Mountain3DNode>(totalNodes)

        catalog.lessons.forEachIndexed { lessonIdx, meta ->
            for (subIdx in 0 until 5) {
                val code = codes[subIdx]
                val globalIndex = lessonIdx * 5 + subIdx
                val p = (0.008f + (globalIndex.toFloat() / (totalNodes - 1).toFloat()) * 0.974f)
                    .coerceIn(0f, 0.99f)
                val scaled = p * (trailSamples.size - 1)
                val i0 = scaled.toInt().coerceIn(0, trailSamples.size - 1)
                val i1 = (i0 + 1).coerceIn(0, trailSamples.size - 1)
                val frac = scaled - i0
                val s0 = trailSamples[i0]
                val s1 = trailSamples[i1]
                val wx = s0.position.x + (s1.position.x - s0.position.x) * frac
                val wz = s0.position.z + (s1.position.z - s0.position.z) * frac
                val interpY = s0.position.y + (s1.position.y - s0.position.y) * frac
                val az = lerpAngle(s0.outwardAzimuthRad, s1.outwardAzimuthRad, frac)
                val isPlateau = (subIdx == 4)

                val (embeddedPos, surfaceNormal) = heightfield.computeSurfaceEmbeddedPosition(
                    x = wx,
                    z = wz,
                    radius = if (isPlateau) 0.32f else 0.26f,
                    minLift = 0.036f,
                    fallbackY = interpY
                )

                val altitude = (((globalIndex + 1).toFloat() / totalNodes.toFloat()) * SUMMIT_ALTITUDE_METERS)
                    .toInt()
                    .coerceIn(0, SUMMIT_ALTITUDE_METERS)
                val subId = "l%02d_%s".format(meta.number, code.lowercase())
                val titleDe = meta.subchapterTitlesDe.getOrNull(subIdx) ?: "Kapitola $code"

                nodes.add(
                    Mountain3DNode(
                        globalIndex = globalIndex,
                        lessonNumber = meta.number,
                        lessonId = meta.id,
                        subchapterCode = code,
                        subchapterId = subId,
                        titleDe = titleDe,
                        isPlateau = isPlateau,
                        altitudeMeters = altitude,
                        trailProgress = p,
                        position = embeddedPos,
                        normal = surfaceNormal,
                        outwardAzimuthRad = az
                    )
                )
            }
        }
        return nodes
    }

    private fun readVec3(root: GltfRoot, bin: ByteBuffer, accessorIdx: Int): FloatArray {
        val acc = root.accessors[accessorIdx]
        val bv = root.bufferViews[acc.bufferView]
        val baseOffset = bv.byteOffset + acc.byteOffset
        val stride = bv.byteStride ?: 12
        val result = FloatArray(acc.count * 3)
        for (i in 0 until acc.count) {
            val off = baseOffset + i * stride
            result[i * 3] = bin.getFloat(off)
            result[i * 3 + 1] = bin.getFloat(off + 4)
            result[i * 3 + 2] = bin.getFloat(off + 8)
        }
        return result
    }

    private fun readIndices(root: GltfRoot, bin: ByteBuffer, accessorIdx: Int): IntArray {
        val acc = root.accessors[accessorIdx]
        val bv = root.bufferViews[acc.bufferView]
        val baseOffset = bv.byteOffset + acc.byteOffset
        val result = IntArray(acc.count)
        when (acc.componentType) {
            COMPONENT_UNSIGNED_INT -> {
                val stride = bv.byteStride ?: 4
                for (i in 0 until acc.count) {
                    result[i] = bin.getInt(baseOffset + i * stride)
                }
            }
            COMPONENT_UNSIGNED_SHORT -> {
                val stride = bv.byteStride ?: 2
                for (i in 0 until acc.count) {
                    result[i] = bin.getShort(baseOffset + i * stride).toInt() and 0xFFFF
                }
            }
            else -> error("Unsupported index componentType: ${acc.componentType}")
        }
        return result
    }
}
