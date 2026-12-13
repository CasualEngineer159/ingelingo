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
import kotlin.math.abs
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
    val outwardAzimuthRad: Float,
    val inTunnel: Boolean = false,
    val onBridge: Boolean = false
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

    fun sampleNormal(x: Float, z: Float, eps: Float = 0.52f): Vec3 {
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
     * of given [radius] so it sits flush against the mountain wall without z-fighting, clipping,
     * or accidentally snapping across an overhang / canyon gap.
     */
    fun computeSurfaceEmbeddedPosition(
        x: Float,
        z: Float,
        radius: Float,
        minLift: Float,
        fallbackY: Float,
        maxSnapDelta: Float = 0.95f
    ): Pair<Vec3, Vec3> {
        val rawH = sampleHeight(x, z)
        if (rawH == null || abs(rawH - fallbackY) > maxSnapDelta) {
            return Vec3(x, fallbackY + minLift, z) to Vec3(0f, 1f, 0f)
        }
        val normal = sampleNormal(x, z, eps = 0.52f)
        val (right, forward) = buildTangentBasis(normal)
        var maxProtrusion = 0f
        for (i in 0 until 8) {
            val angle = (2.0 * PI * i / 8.0).toFloat()
            val c = cos(angle) * radius
            val s = sin(angle) * radius
            val px = x + right.x * c + forward.x * s
            val py = rawH + right.y * c + forward.y * s
            val pz = z + right.z * c + forward.z * s
            val hp = sampleHeight(px, pz)
            if (hp != null && abs(hp - rawH) <= maxSnapDelta) {
                val dx = px - x
                val dy = hp - rawH
                val dz = pz - z
                val protrusion = dx * normal.x + dy * normal.y + dz * normal.z
                if (protrusion > maxProtrusion) {
                    maxProtrusion = protrusion
                }
            }
        }
        val lift = max(minLift, min(maxProtrusion + 0.032f, 0.32f))
        val pos = Vec3(
            x = x + normal.x * lift,
            y = rawH + normal.y * lift,
            z = z + normal.z * lift
        )
        return pos to normal
    }
}

data class Mountain3DSceneData(
    val meshes: List<MountainMeshData>,
    val peakPosition: Vec3,
    val baseRadius: Float,
    val meadowBaseColorRgba: FloatArray,
    val heightfield: MountainHeightfield,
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
            outwardAzimuthRad = lerpAngle(s0.outwardAzimuthRad, s1.outwardAzimuthRad, frac),
            inTunnel = s0.inTunnel && s1.inTunnel,
            onBridge = s0.onBridge && s1.onBridge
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
        val name: String = "",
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

        val meshes = ArrayList<MountainMeshData>()
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var peakX = 2.0f
        var peakY = Float.NEGATIVE_INFINITY
        var peakZ = -1.5f

        val meadowBaseColorRgba = root.materials
            .firstOrNull { it.name == "Mat_Meadow_Base" }
            ?.pbrMetallicRoughness?.baseColorFactor?.toFloatArray()
            ?: floatArrayOf(0.0723f, 0.2623f, 0.0685f, 1f)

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
                    if (z < minZ) minZ = z
                    if (z > maxZ) maxZ = z
                    if (!mesh.name.contains("Decor") && !mesh.name.contains("Bridge") && y > peakY) {
                        peakY = y
                        peakX = x
                        peakZ = z
                    }
                    i += 3
                }
                meshes.add(
                    MountainMeshData(
                        name = mesh.name,
                        positions = pos,
                        normals = norm,
                        indices = idx,
                        baseColorRgba = color
                    )
                )
            }
        }

        val terrainMeshes = meshes.filter { mesh ->
            !mesh.name.contains("Decor") && !mesh.name.contains("Bridge")
        }.ifEmpty { meshes }

        val heightfield = buildHeightfield(
            meshes = terrainMeshes,
            minX = minX - 0.1f,
            maxX = maxX + 0.1f,
            minZ = minZ - 0.1f,
            maxZ = maxZ + 0.1f,
            gridSize = 160
        )

        val peak = Vec3(peakX, peakY, peakZ)
        val trailSamples = buildTrailSamples(peak, heightfield)
        val nodes = buildNodes(catalog, trailSamples, heightfield)
        val baseRadius = max(maxX - minX, maxZ - minZ) * 0.55f

        return Mountain3DSceneData(
            meshes = meshes,
            peakPosition = peak,
            baseRadius = baseRadius,
            meadowBaseColorRgba = meadowBaseColorRgba,
            heightfield = heightfield,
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
        gridSize: Int = 160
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

    private enum class WaypointKind { CLIMB, TUNNEL, BRIDGE }

    private data class Waypoint3D(
        val x: Float,
        val y: Float,
        val z: Float,
        val kind: WaypointKind
    )

    private val ORGANIC_WAYPOINTS: List<Waypoint3D> = listOf(
        Waypoint3D(-9.200f,  0.39f, +6.500f, WaypointKind.CLIMB),  // 00 start meadow
        Waypoint3D(-6.558f,  0.90f, +7.889f, WaypointKind.CLIMB),  // 01
        Waypoint3D(-3.758f,  1.26f, +8.368f, WaypointKind.CLIMB),  // 02
        Waypoint3D(-0.747f,  1.33f, +8.044f, WaypointKind.CLIMB),  // 03
        Waypoint3D(-1.891f,  2.67f, +6.837f, WaypointKind.CLIMB),  // 04 lower switchback
        Waypoint3D(-3.283f,  4.25f, +5.763f, WaypointKind.CLIMB),  // 05 lower switchback
        Waypoint3D(-0.253f,  4.31f, +5.637f, WaypointKind.CLIMB),  // 06 traverse to tunnel
        Waypoint3D(+2.292f,  4.43f, +4.367f, WaypointKind.CLIMB),  // 07 just outside tunnel entry
        Waypoint3D(+4.516f,  4.89f, +2.600f, WaypointKind.TUNNEL), // 08 inside rock tunnel
        Waypoint3D(+6.085f,  6.07f, +1.180f, WaypointKind.CLIMB),  // 09 outside tunnel exit
        Waypoint3D(+6.972f,  6.15f, -1.576f, WaypointKind.CLIMB),  // 10
        Waypoint3D(+6.016f,  6.21f, -4.277f, WaypointKind.CLIMB),  // 11
        Waypoint3D(+3.694f,  6.27f, -6.191f, WaypointKind.CLIMB),  // 12
        Waypoint3D(+0.782f,  6.34f, -6.854f, WaypointKind.CLIMB),  // 13
        Waypoint3D(-2.027f,  6.41f, -6.219f, WaypointKind.CLIMB),  // 14
        Waypoint3D(-2.687f,  6.52f, -4.661f, WaypointKind.CLIMB),  // 15 north switchback
        Waypoint3D(-1.873f,  6.74f, -3.657f, WaypointKind.CLIMB),  // 16 north switchback
        Waypoint3D(-4.716f,  6.80f, -2.695f, WaypointKind.CLIMB),  // 17
        Waypoint3D(-5.770f,  7.61f, -0.182f, WaypointKind.CLIMB),  // 18 lower peak climb
        Waypoint3D(-5.643f,  8.64f, +2.454f, WaypointKind.CLIMB),  // 19
        Waypoint3D(-4.012f,  9.85f, +2.503f, WaypointKind.CLIMB),  // 20 flat lower peak
        Waypoint3D(-2.850f, 10.04f, +1.150f, WaypointKind.BRIDGE), // 21 bridge entry
        Waypoint3D(-1.800f, 10.10f, +0.640f, WaypointKind.BRIDGE), // 22 bridge deck 1/3
        Waypoint3D(+0.730f, 10.58f, -0.550f, WaypointKind.BRIDGE), // 23 bridge exit
        Waypoint3D(-0.298f, 11.25f, -2.805f, WaypointKind.CLIMB),  // 24 main tower past bridge
        Waypoint3D(+2.289f, 11.34f, -4.209f, WaypointKind.CLIMB),  // 25
        Waypoint3D(+4.215f, 11.89f, -2.348f, WaypointKind.CLIMB),  // 26
        Waypoint3D(+3.776f, 12.07f, +0.527f, WaypointKind.CLIMB),  // 27
        Waypoint3D(+1.024f, 12.55f, +0.646f, WaypointKind.CLIMB),  // 28 upper switchback
        Waypoint3D(+3.119f, 14.10f, -0.404f, WaypointKind.CLIMB),  // 29 final ridge
        Waypoint3D(+2.000f, 16.50f, -1.500f, WaypointKind.CLIMB)   // 30 main summit (flag)
    )

    private fun catmullRomValue(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            2f * b +
                (-a + c) * t +
                (2f * a - 5f * b + 4f * c - d) * t2 +
                (-a + 3f * b - 3f * c + d) * t3
            )
    }

    private fun buildTrailSamples(
        peak: Vec3,
        heightfield: MountainHeightfield,
        count: Int = 360
    ): List<TrailSample3D> {
        data class DensePt(
            val x: Float,
            val y: Float,
            val z: Float,
            val isTunnel: Boolean,
            val isBridge: Boolean
        )

        val dense = ArrayList<DensePt>(ORGANIC_WAYPOINTS.size * 20)
        val wpCount = ORGANIC_WAYPOINTS.size
        for (i in 0 until wpCount - 1) {
            val p0 = ORGANIC_WAYPOINTS[(i - 1).coerceAtLeast(0)]
            val p1 = ORGANIC_WAYPOINTS[i]
            val p2 = ORGANIC_WAYPOINTS[i + 1]
            val p3 = ORGANIC_WAYPOINTS[(i + 2).coerceAtMost(wpCount - 1)]
            val linearBridge = p1.kind == WaypointKind.BRIDGE && p2.kind == WaypointKind.BRIDGE
            val substeps = 20
            for (s in 0 until substeps) {
                val f = s.toFloat() / substeps.toFloat()
                val wpFloat = i + f
                val x: Float
                val y: Float
                val z: Float
                if (linearBridge) {
                    x = p1.x + (p2.x - p1.x) * f
                    y = p1.y + (p2.y - p1.y) * f
                    z = p1.z + (p2.z - p1.z) * f
                } else {
                    x = catmullRomValue(p0.x, p1.x, p2.x, p3.x, f)
                    y = catmullRomValue(p0.y, p1.y, p2.y, p3.y, f)
                    z = catmullRomValue(p0.z, p1.z, p2.z, p3.z, f)
                }
                val isTunnel = (p1.kind == WaypointKind.TUNNEL || p2.kind == WaypointKind.TUNNEL) &&
                    wpFloat in 7.12f..8.58f
                dense.add(DensePt(x, y, z, isTunnel = isTunnel, isBridge = linearBridge))
            }
        }
        val lastWp = ORGANIC_WAYPOINTS.last()
        dense.add(DensePt(lastWp.x, lastWp.y.coerceAtLeast(peak.y), lastWp.z, isTunnel = false, isBridge = false))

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

        val rawAzimuths = FloatArray(count)
        val rawNormals = ArrayList<Vec3>(count)
        val rawPositions = ArrayList<Vec3>(count)
        val rawTunnel = BooleanArray(count)
        val rawBridge = BooleanArray(count)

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
            val interpY = p0.y + (p1.y - p0.y) * f
            val z = p0.z + (p1.z - p0.z) * f
            val inBridge = if (f < 0.5f) p0.isBridge else p1.isBridge
            val inTunnel = if (f < 0.5f) p0.isTunnel else p1.isTunnel
            rawBridge[i] = inBridge
            rawTunnel[i] = inTunnel

            val snapLimit = if (t in 0.22f..0.33f) 0.34f else 0.95f
            val (pos, norm) = when {
                inBridge -> Vec3(x, interpY + 0.032f, z) to Vec3(0f, 1f, 0f)
                inTunnel -> Vec3(x, interpY + 0.035f, z) to Vec3(0f, 1f, 0f)
                else -> heightfield.computeSurfaceEmbeddedPosition(
                    x = x,
                    z = z,
                    radius = 0.045f,
                    minLift = 0.022f,
                    fallbackY = interpY,
                    maxSnapDelta = snapLimit
                )
            }
            rawPositions.add(pos)
            rawNormals.add(norm)

            val radialAz = atan2(z - (-0.5f), x - 0.5f)
            val normHorizLen = hypot(norm.x, norm.z)
            rawAzimuths[i] = if (inBridge || inTunnel) {
                radialAz
            } else {
                val slopeAz = if (normHorizLen > 0.04f) {
                    atan2(norm.z / normHorizLen, norm.x / normHorizLen)
                } else {
                    radialAz
                }
                val radialWeight = (0.30f + t * 0.45f).coerceIn(0.28f, 0.75f)
                lerpAngle(slopeAz, radialAz, radialWeight)
            }
        }

        // 9-tap angular smoothing so camera panning & zoom transitions stay silky smooth
        val samples = ArrayList<TrailSample3D>(count)
        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1).toFloat()
            val baseAz = rawAzimuths[i]
            var sumSin = 0f
            var sumCos = 0f
            for (d in -4..4) {
                val j = (i + d).coerceIn(0, count - 1)
                val w = (5 - kotlin.math.abs(d)).toFloat()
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
                    outwardAzimuthRad = smoothAz,
                    inTunnel = rawTunnel[i],
                    onBridge = rawBridge[i]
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

        // Filter out tunnel interior (+/- 2 sample portal buffer) so no circle is placed inside rock
        val openIndices = trailSamples.indices.filter { idx ->
            ((idx - 2).coerceAtLeast(0)..(idx + 2).coerceAtMost(trailSamples.lastIndex))
                .none { k -> trailSamples[k].inTunnel }
        }.ifEmpty { trailSamples.indices.toList() }

        val cumOpenDist = FloatArray(openIndices.size)
        for (k in 1 until openIndices.size) {
            val prevIdx = openIndices[k - 1]
            val curIdx = openIndices[k]
            cumOpenDist[k] = if (curIdx == prevIdx + 1) {
                val a = trailSamples[prevIdx].position
                val b = trailSamples[curIdx].position
                val d = sqrt(
                    (b.x - a.x) * (b.x - a.x) +
                        (b.y - a.y) * (b.y - a.y) +
                        (b.z - a.z) * (b.z - a.z)
                )
                cumOpenDist[k - 1] + d
            } else {
                // Zero distance across the tunnel skip so interpolation never crosses inside the mountain
                cumOpenDist[k - 1]
            }
        }
        val totalOpenDist = cumOpenDist.last().coerceAtLeast(1e-4f)

        catalog.lessons.forEachIndexed { lessonIdx, meta ->
            for (subIdx in 0 until 5) {
                val code = codes[subIdx]
                val globalIndex = lessonIdx * 5 + subIdx
                val openFraction = (0.006f + (globalIndex.toFloat() / (totalNodes - 1).toFloat()) * 0.980f)
                    .coerceIn(0f, 0.992f)
                val targetDist = openFraction * totalOpenDist

                var k = 0
                while (k < cumOpenDist.size - 2 && cumOpenDist[k + 1] <= targetDist) {
                    k++
                }
                val idx0 = openIndices[k]
                val idx1 = openIndices[(k + 1).coerceAtMost(openIndices.lastIndex)]
                val segSpan = cumOpenDist[(k + 1).coerceAtMost(cumOpenDist.lastIndex)] - cumOpenDist[k]
                val frac = if (idx1 == idx0 + 1 && segSpan > 1e-5f) {
                    ((targetDist - cumOpenDist[k]) / segSpan).coerceIn(0f, 1f)
                } else {
                    0f
                }

                val s0 = trailSamples[idx0]
                val s1 = trailSamples[idx1]
                val wx = s0.position.x + (s1.position.x - s0.position.x) * frac
                val wz = s0.position.z + (s1.position.z - s0.position.z) * frac
                val interpY = s0.position.y + (s1.position.y - s0.position.y) * frac
                val az = lerpAngle(s0.outwardAzimuthRad, s1.outwardAzimuthRad, frac)
                val trueProgress = (s0.progress + (s1.progress - s0.progress) * frac).coerceIn(0f, 0.995f)
                val isPlateau = (subIdx == 4)
                val onBridge = s0.onBridge && s1.onBridge

                val nodeSnapLimit = if (trueProgress in 0.22f..0.33f) 0.34f else 0.95f
                val (embeddedPos, surfaceNormal) = if (onBridge) {
                    Vec3(wx, interpY + 0.004f, wz) to Vec3(0f, 1f, 0f)
                } else {
                    heightfield.computeSurfaceEmbeddedPosition(
                        x = wx,
                        z = wz,
                        radius = if (isPlateau) 0.25f else 0.20f,
                        minLift = 0.028f,
                        fallbackY = interpY,
                        maxSnapDelta = nodeSnapLimit
                    )
                }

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
                        trailProgress = trueProgress,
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
