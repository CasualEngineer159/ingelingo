package cz.ingelingo.app.ui.learn

import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.repository.SUMMIT_ALTITUDE_METERS
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow

data class WorldPoint(val x: Float, val y: Float)

data class MountainNode(
    val globalIndex: Int,
    val lessonNumber: Int,
    val lessonId: String,
    val subchapterCode: String,
    val subchapterId: String,
    val titleDe: String,
    val isPlateau: Boolean,
    val altitudeMeters: Int,
    val trailProgress: Float,
    val worldPoint: WorldPoint
)

/**
 * Pure-math coordinate model of the 16-lesson mountain from Base Camp (0 m)
 * to the Summit Flag (2 962 m), with wide alpine proportions and plateau ledges per lesson.
 */
object MountainGeometry {
    const val WORLD_WIDTH = 2200f
    const val WORLD_HEIGHT = 4000f
    const val SUMMIT_PEAK_Y = 360f
    const val SUMMIT_RIDGE_Y = 500f
    const val BASE_Y = 3820f
    const val CENTER_X = 1100f

    private const val TRAIL_TOP_Y = 560f
    private const val TRAIL_BOTTOM_Y = 3740f

    fun halfWidthAtY(y: Float): Float {
        if (y <= SUMMIT_PEAK_Y) return 0f
        if (y <= SUMMIT_RIDGE_Y) {
            val capT = (y - SUMMIT_PEAK_Y) / (SUMMIT_RIDGE_Y - SUMMIT_PEAK_Y)
            return 140f * capT
        }
        val t = ((y - SUMMIT_RIDGE_Y) / (BASE_Y - SUMMIT_RIDGE_Y)).coerceIn(0f, 1f)
        return 140f + 920f * t.pow(0.84f)
    }

    fun pointAtProgress(progress: Float): WorldPoint {
        val p = progress.coerceIn(0f, 1f)
        val y = TRAIL_BOTTOM_Y - (TRAIL_BOTTOM_Y - TRAIL_TOP_Y) * p
        val safeHalfW = (halfWidthAtY(y) * 0.64f).coerceAtLeast(80f)
        // 16 cosine switchbacks so every lesson's plateau lands cleanly on an outer ledge.
        val wave = -cos(PI * p * 16.0).toFloat()
        val summitBlend = ((p - 0.96f) / 0.04f).coerceIn(0f, 1f)
        val x = CENTER_X + wave * safeHalfW * (1f - summitBlend * 0.65f)
        return WorldPoint(x = x, y = y)
    }

    fun buildNodes(catalog: CourseCatalog): List<MountainNode> {
        val codes = listOf("A", "B", "C", "D", "E")
        val subOffsets = listOf(0.16f, 0.34f, 0.52f, 0.70f, 0.88f)
        val totalLessons = catalog.lessons.size.coerceAtLeast(1)
        val nodes = ArrayList<MountainNode>(totalLessons * 5)

        catalog.lessons.forEachIndexed { lessonIdx, meta ->
            val pStart = lessonIdx.toFloat() / totalLessons.toFloat()
            val pSpan = 1f / totalLessons.toFloat()
            for (subIdx in 0 until 5) {
                val code = codes[subIdx]
                val p = (pStart + pSpan * subOffsets[subIdx]).coerceIn(0f, 0.99f)
                val pt = pointAtProgress(p)
                val titleDe = meta.subchapterTitlesDe.getOrNull(subIdx) ?: "Kapitola $code"
                val subId = "l%02d_%s".format(meta.number, code.lowercase())
                val globalIndex = lessonIdx * 5 + subIdx
                val altitude = (((globalIndex + 1).toFloat() / (totalLessons * 5).toFloat()) * SUMMIT_ALTITUDE_METERS)
                    .toInt()
                    .coerceIn(0, SUMMIT_ALTITUDE_METERS)
                nodes.add(
                    MountainNode(
                        globalIndex = globalIndex,
                        lessonNumber = meta.number,
                        lessonId = meta.id,
                        subchapterCode = code,
                        subchapterId = subId,
                        titleDe = titleDe,
                        isPlateau = (subIdx == 4),
                        altitudeMeters = altitude,
                        trailProgress = p,
                        worldPoint = pt
                    )
                )
            }
        }
        return nodes
    }

    fun findNearestNode(
        nodes: List<MountainNode>,
        worldX: Float,
        worldY: Float,
        maxDistanceWorld: Float
    ): MountainNode? {
        var best: MountainNode? = null
        var bestDist = maxDistanceWorld
        for (node in nodes) {
            val d = hypot(node.worldPoint.x - worldX, node.worldPoint.y - worldY)
            if (d <= bestDist) {
                bestDist = d
                best = node
            }
        }
        return best
    }
}
