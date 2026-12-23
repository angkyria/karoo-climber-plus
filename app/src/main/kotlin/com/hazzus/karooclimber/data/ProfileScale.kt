package com.hazzus.karooclimber.data

import kotlin.math.max

/**
 * Height scale of the climb profile: [bottom] is drawn [base] of the way up, and [span]
 * meters above it reach the full height.
 */
data class ProfileScale(val bottom: Double, val span: Double, val base: Double) {

    /** Where an elevation is drawn, as a fraction of the full height. */
    fun heightOf(elevation: Double): Double = base + (1 - base) * (elevation - bottom) / span

    companion object {
        private const val MIN_SPAN_METERS = 10.0

        /** A zoomed stretch gentler than this isn't stretched to the full height. */
        private const val MIN_ZOOMED_GRADE = 0.03

        /** Keeps the colors visible at the low end of a zoomed stretch, where the rider is. */
        private const val ZOOMED_BASE = 0.15

        fun whole(climb: ElevationProfile?): ProfileScale =
            fit(climb?.points.orEmpty(), MIN_SPAN_METERS, base = 0.0)

        /** Fitted to the stretch between [from] and [to] instead of the whole climb. */
        fun zoomed(climb: ElevationProfile?, from: Double, to: Double): ProfileScale =
            fit(
                climb?.slice(from, to).orEmpty(),
                max(MIN_SPAN_METERS, (to - from) * MIN_ZOOMED_GRADE),
                ZOOMED_BASE,
            )

        private fun fit(points: List<ElevationProfile.Point>, minSpan: Double, base: Double): ProfileScale {
            val bottom = points.minOfOrNull { it.elevation } ?: 0.0
            val top = points.maxOfOrNull { it.elevation } ?: 0.0
            return ProfileScale(bottom, max(top - bottom, minSpan), base)
        }
    }
}
