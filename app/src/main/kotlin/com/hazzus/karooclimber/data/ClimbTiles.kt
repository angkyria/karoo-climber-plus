package com.hazzus.karooclimber.data

import kotlin.math.max
import kotlin.math.min

/**
 * A climb cut into 100 m pieces of road, counted from its foot. The profile's colors,
 * the next-500 m strip and the grade fields all read these pieces, so they agree and a
 * piece keeps its grade while the rider crosses it.
 */
class ClimbTiles private constructor(
    /** In route order. The last one takes the remainder: 50 to 150 m. */
    val pieces: List<ElevationProfile.Segment>,
    /** False when Karoo gave no elevation and the pieces only repeat the climb's average. */
    private val measured: Boolean,
) {
    /** [pieces] with equal neighbors joined, to paint the profile without seams between them. */
    val slopes: List<ElevationProfile.Segment> = buildList {
        for (piece in pieces) {
            val last = lastOrNull()
            if (last?.grade == piece.grade) set(lastIndex, last.copy(end = piece.end)) else add(piece)
        }
    }

    /** The part of a piece inside the strip; [from] and [to] are fractions of its width. */
    data class StripTile(val from: Double, val to: Double, val grade: Double)

    /** What lies in the [STRIP_METERS] ahead of the rider, or of the foot before the climb. */
    fun strip(progress: Double): List<StripTile> {
        val foot = pieces.firstOrNull()?.start ?: return emptyList()
        val start = max(progress, foot)
        return pieces.mapNotNull {
            val from = (max(it.start, start) - start) / STRIP_METERS
            val to = min((it.end - start) / STRIP_METERS, 1.0)
            if (to > from) StripTile(from, to, it.grade) else null
        }
    }

    /** Grade of the piece under the rider; the last one's when past the end of the pieces. */
    fun gradeAt(progress: Double): Double? =
        (pieces.firstOrNull { progress >= it.start && progress < it.end } ?: pieces.lastOrNull())?.grade

    /** The highest grade still ahead, the piece under the rider included; null when unknown. */
    fun steepestAhead(progress: Double): Double? =
        if (measured) pieces.filter { it.end > progress }.maxOfOrNull { it.grade } else null

    companion object {
        const val PIECE_METERS = 100.0

        /** Road covered by the strip: five whole pieces. */
        const val STRIP_METERS = 500.0

        private const val MIN_TEXT_SCALE = 0.6f

        val EMPTY = ClimbTiles(emptyList(), measured = false)

        fun of(climb: ClimbData, profile: ElevationProfile?): ClimbTiles {
            val measured = profile?.segments(climb.startDistance, climb.endDistance, PIECE_METERS)
            return ClimbTiles(measured ?: plainPieces(climb), measured != null)
        }

        private fun plainPieces(climb: ClimbData): List<ElevationProfile.Segment> {
            val slope = ElevationProfile.fromPoints(
                listOf(
                    ElevationProfile.Point(climb.startDistance, 0.0),
                    ElevationProfile.Point(climb.endDistance, climb.totalElevation),
                ),
            ) ?: return emptyList()
            return slope.segments(climb.startDistance, climb.endDistance, PIECE_METERS)
                .map { it.copy(grade = climb.avgGrade) }
        }

        /**
         * How much to shrink a number [needed] wide to fit in [room]: 1 for full size, null
         * when it would get too small to read.
         */
        fun textScale(room: Float, needed: Float): Float? =
            min(room / needed, 1f).takeIf { it >= MIN_TEXT_SCALE }
    }
}
