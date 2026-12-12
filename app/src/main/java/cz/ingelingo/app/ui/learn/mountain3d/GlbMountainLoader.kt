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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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
    val azimuthRad: Float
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
    val azimuthRad: Float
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
            return TrailSample3D(0f, peakPosition, 0f)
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
            position = Vec3(
                x = s0.position.x + (s1.position.x - s0.position.x) * frac,
                y = s0.position.y + (s1.position.y - s0.position.y) * frac,
                z = s0.position.z + (s1.position.z - s0.position.z) * frac
            ),
            azimuthRad = lerpAngle(s0.azimuthRad, s1.azimuthRad, frac)
        )
    }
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
        val scale = 10.0f / spanXZ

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
        gridSize: Int = 96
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

    private fun buildTrailSamples(
        peak: Vec3,
        heightfield: MountainHeightfield,
        count: Int = 240
    ): List<TrailSample3D> {
        val startAngle = Math.toRadians(205.0).toFloat()
        val totalSweep = Math.toRadians(860.0).toFloat() // ~2.39 turns so upper spire lessons space cleanly
        val yStart = 0.24f
        val yEnd = (peak.y - 0.10f).coerceAtLeast(yStart + 0.5f)

        val rawRadii = FloatArray(count)
        val angles = FloatArray(count)

        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1).toFloat()
            val targetY = yStart + (yEnd - yStart) * t.pow(1.06f)
            val ang = startAngle + t * totalSweep
            angles[i] = ang
            val dx = cos(ang)
            val dz = sin(ang)

            var chosenR = 0f
            for (step in 1..200) {
                val r = step * 0.028f
                val sx = peak.x + r * dx
                val sz = peak.z + r * dz
                val h = heightfield.sampleHeight(sx, sz) ?: break
                chosenR = r
                if (h <= targetY) {
                    break
                }
            }
            rawRadii[i] = chosenR
        }

        // Smooth radii slightly across neighboring samples to avoid sharp low-poly ridge kinks
        val smoothRadii = FloatArray(count)
        for (i in 0 until count) {
            var sum = 0f
            var weight = 0f
            for (d in -3..3) {
                val j = (i + d).coerceIn(0, count - 1)
                val w = (4 - kotlin.math.abs(d)).toFloat()
                sum += rawRadii[j] * w
                weight += w
            }
            smoothRadii[i] = sum / weight
        }

        val samples = ArrayList<TrailSample3D>(count)
        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1).toFloat()
            val ang = angles[i]
            val r = smoothRadii[i]
            val x = peak.x + r * cos(ang)
            val z = peak.z + r * sin(ang)
            val y = sampleMaxRibbonHeight(heightfield, x, z, ang, halfWidth = 0.14f, fallback = peak.y) + 0.06f
            val outwardAzimuth = atan2(z - peak.z, x - peak.x)
            samples.add(
                TrailSample3D(
                    progress = t,
                    position = Vec3(x, y, z),
                    azimuthRad = if (r < 0.05f) ang else outwardAzimuth
                )
            )
        }
        return samples
    }

    private fun sampleMaxRibbonHeight(
        heightfield: MountainHeightfield,
        x: Float,
        z: Float,
        azimuthRad: Float,
        halfWidth: Float,
        fallback: Float
    ): Float {
        val dx = cos(azimuthRad) * halfWidth
        val dz = sin(azimuthRad) * halfWidth
        val hC = heightfield.sampleHeight(x, z) ?: fallback
        val hOut = heightfield.sampleHeight(x + dx, z + dz) ?: hC
        val hIn = heightfield.sampleHeight(x - dx, z - dz) ?: hC
        return max(hC, max(hOut, hIn))
    }

    private fun buildNodes(
        catalog: CourseCatalog,
        trailSamples: List<TrailSample3D>,
        heightfield: MountainHeightfield
    ): List<Mountain3DNode> {
        val codes = listOf("A", "B", "C", "D", "E")
        val subOffsets = listOf(0.16f, 0.34f, 0.52f, 0.70f, 0.88f)
        val totalLessons = catalog.lessons.size.coerceAtLeast(1)
        val nodes = ArrayList<Mountain3DNode>(totalLessons * 5)

        catalog.lessons.forEachIndexed { lessonIdx, meta ->
            val pStart = lessonIdx.toFloat() / totalLessons.toFloat()
            val pSpan = 1f / totalLessons.toFloat()
            for (subIdx in 0 until 5) {
                val code = codes[subIdx]
                val p = (pStart + pSpan * subOffsets[subIdx]).coerceIn(0f, 0.99f)
                val scaled = p * (trailSamples.size - 1)
                val i0 = scaled.toInt().coerceIn(0, trailSamples.size - 1)
                val i1 = (i0 + 1).coerceIn(0, trailSamples.size - 1)
                val frac = scaled - i0
                val s0 = trailSamples[i0]
                val s1 = trailSamples[i1]
                val wx = s0.position.x + (s1.position.x - s0.position.x) * frac
                val wz = s0.position.z + (s1.position.z - s0.position.z) * frac
                val az = lerpAngle(s0.azimuthRad, s1.azimuthRad, frac)
                val surfaceY = sampleMaxRibbonHeight(
                    heightfield = heightfield,
                    x = wx,
                    z = wz,
                    azimuthRad = az,
                    halfWidth = if (subIdx == 4) 0.22f else 0.14f,
                    fallback = s0.position.y
                ) + 0.08f

                val globalIndex = lessonIdx * 5 + subIdx
                val altitude = (((globalIndex + 1).toFloat() / (totalLessons * 5).toFloat()) * SUMMIT_ALTITUDE_METERS)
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
                        isPlateau = (subIdx == 4),
                        altitudeMeters = altitude,
                        trailProgress = p,
                        position = Vec3(wx, surfaceY, wz),
                        azimuthRad = az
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
