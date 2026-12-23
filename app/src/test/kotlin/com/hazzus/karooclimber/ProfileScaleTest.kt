package com.hazzus.karooclimber

import com.hazzus.karooclimber.data.ElevationProfile
import com.hazzus.karooclimber.data.ProfileScale
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileScaleTest {

    private fun profile(vararg points: Pair<Double, Double>) =
        ElevationProfile.fromPoints(points.map { ElevationProfile.Point(it.first, it.second) })!!

    /** 15 km, 1000 m up: 2 km at 7%, 2 km at 1%, then on to the top. */
    private val climb = profile(0.0 to 200.0, 2000.0 to 340.0, 4000.0 to 360.0, 15000.0 to 1200.0)

    @Test
    fun `the whole climb goes from the bottom to the full height`() {
        val scale = ProfileScale.whole(climb)
        assertEquals(0.0, scale.heightOf(200.0), 1e-9)
        assertEquals(1.0, scale.heightOf(1200.0), 1e-9)
    }

    @Test
    fun `a zoomed stretch fills the height above its base`() {
        val scale = ProfileScale.zoomed(climb, 0.0, 2000.0)
        assertEquals(0.15, scale.heightOf(200.0), 1e-9)
        assertEquals(1.0, scale.heightOf(340.0), 1e-9)
    }

    @Test
    fun `the ends of the stretch count between two points`() {
        val scale = ProfileScale.zoomed(climb, 500.0, 1500.0)
        assertEquals(0.15, scale.heightOf(235.0), 1e-9)
        assertEquals(1.0, scale.heightOf(305.0), 1e-9)
    }

    @Test
    fun `a gentle stretch does not fill the height`() {
        // 20 m up in 2 km is drawn on the scale of 3%: 60 m
        val scale = ProfileScale.zoomed(climb, 2000.0, 4000.0)
        assertEquals(0.15 + 0.85 / 3, scale.heightOf(360.0), 1e-9)
    }

    @Test
    fun `a dip in the stretch stays above the base`() {
        val dip = profile(0.0 to 300.0, 1000.0 to 260.0, 2000.0 to 360.0)
        val scale = ProfileScale.zoomed(dip, 0.0, 2000.0)
        assertEquals(0.15, scale.heightOf(260.0), 1e-9)
        assertEquals(0.49, scale.heightOf(300.0), 1e-9)
    }

    @Test
    fun `the last metres are not blown up`() {
        // 100 m at 7.6% is 7.6 m, drawn on a scale of 10 m
        val scale = ProfileScale.zoomed(climb, 14_900.0, 15_000.0)
        val rise = 840.0 / 110
        assertEquals(0.15 + 0.85 * rise / 10, scale.heightOf(1200.0), 1e-9)
    }

    @Test
    fun `nothing to draw still has a scale`() {
        assertEquals(10.0, ProfileScale.whole(null).span, 1e-9)
        assertEquals(10.0, ProfileScale.zoomed(climb, 15_000.0, 15_000.0).span, 1e-9)
    }
}
