package com.hazzus.karooclimber

import com.hazzus.karooclimber.data.ClimbData
import com.hazzus.karooclimber.data.ClimbEngine
import com.hazzus.karooclimber.data.ClimbTiles
import com.hazzus.karooclimber.data.ClimbUiState
import com.hazzus.karooclimber.data.ElevationProfile
import com.hazzus.karooclimber.data.RouteData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClimbTilesTest {

    /** Foot at 1000 m; each 100 m of road has one of these grades. */
    private val grades = listOf(4.0, 8.0, 12.0, 6.0, 2.0, 9.0, 5.0, 7.0)

    private val profile = ElevationProfile.fromPoints(
        buildList {
            var elevation = 100.0
            add(ElevationProfile.Point(0.0, elevation))
            add(ElevationProfile.Point(1000.0, elevation))
            grades.forEachIndexed { i, grade ->
                elevation += grade
                add(ElevationProfile.Point(1100.0 + i * 100, elevation))
            }
        },
    )!!

    private fun climb(length: Double = 800.0) =
        ClimbData(startDistance = 1000.0, length = length, avgGrade = 6.5, totalElevation = 52.0)

    private val tiles = ClimbTiles.of(climb(), profile)

    private fun strip(progress: Double, of: ClimbTiles = tiles) =
        of.strip(progress).map { Triple(round(it.from), round(it.to), round(it.grade)) }

    private fun round(v: Double) = Math.round(v * 1000) / 1000.0

    // --- Pieces ---

    @Test
    fun `pieces are 100 m from the foot of the climb`() {
        assertEquals(grades, tiles.pieces.map { round(it.grade) })
        assertEquals(1000.0, tiles.pieces.first().start, 1e-9)
        assertEquals(1800.0, tiles.pieces.last().end, 1e-9)
    }

    @Test
    fun `without a profile every piece has the climb's average`() {
        val plain = ClimbTiles.of(climb(length = 260.0), null)
        assertEquals(listOf(1100.0, 1200.0, 1260.0), plain.pieces.map { it.end })
        assertEquals(listOf(6.5, 6.5, 6.5), plain.pieces.map { it.grade })
    }

    @Test
    fun `equal neighbours are one slope, so no seam is drawn between them`() {
        val plain = ClimbTiles.of(climb(), null).slopes.single()
        assertEquals(1000.0, plain.start, 1e-9)
        assertEquals(1800.0, plain.end, 1e-9)
        assertEquals(grades, tiles.slopes.map { round(it.grade) })
    }

    // --- Strip ---

    @Test
    fun `at the foot the strip is five whole tiles`() {
        assertEquals(
            listOf(
                Triple(0.0, 0.2, 4.0),
                Triple(0.2, 0.4, 8.0),
                Triple(0.4, 0.6, 12.0),
                Triple(0.6, 0.8, 6.0),
                Triple(0.8, 1.0, 2.0),
            ),
            strip(1000.0),
        )
    }

    @Test
    fun `within a tile the row has moved left and shows part of a sixth`() {
        assertEquals(
            listOf(
                Triple(0.0, 0.08, 4.0),
                Triple(0.08, 0.28, 8.0),
                Triple(0.28, 0.48, 12.0),
                Triple(0.48, 0.68, 6.0),
                Triple(0.68, 0.88, 2.0),
                Triple(0.88, 1.0, 9.0),
            ),
            strip(1060.0),
        )
    }

    @Test
    fun `tiles keep their grades while the rider crosses them`() {
        for (metres in 1000..1799) {
            val piece = (metres - 1000) / 100
            val shown = strip(metres.toDouble()).map { it.third }
            assertEquals(grades.drop(piece).take(shown.size), shown)
        }
    }

    @Test
    fun `on a border the tile behind is gone`() {
        assertEquals(Triple(0.0, 0.2, 8.0), strip(1100.0).first())
        assertEquals(5, strip(1100.0).size)
    }

    @Test
    fun `before the climb the strip stands still at its foot`() {
        assertEquals(strip(1000.0), strip(600.0))
    }

    @Test
    fun `the strip ends at the top`() {
        assertEquals(listOf(Triple(0.0, 0.1, 5.0), Triple(0.1, 0.3, 7.0)), strip(1650.0))
        assertEquals(emptyList<Any>(), strip(1800.0))
    }

    @Test
    fun `the last piece is as wide as it is long`() {
        val long = ClimbTiles.of(climb(length = 140.0), profile)
        assertEquals(listOf(Triple(0.0, 0.28, 5.143)), strip(1000.0, long))
        val short = ClimbTiles.of(climb(length = 160.0), profile)
        assertEquals(listOf(Triple(0.0, 0.2, 4.0), Triple(0.2, 0.32, 8.0)), strip(1000.0, short))
    }

    @Test
    fun `a climb running past the profile ends with it`() {
        val tiles = ClimbTiles.of(climb(length = 1500.0), profile)
        assertEquals(1800.0, tiles.pieces.last().end, 1e-9)
        assertEquals(emptyList<Any>(), strip(1900.0, tiles))
        assertEquals(7.0, tiles.gradeAt(1900.0)!!, 1e-9)
        assertNull(tiles.steepestAhead(1900.0))
    }

    // --- Numbers in tiles ---

    @Test
    fun `a number shrinks to sixty percent and then goes`() {
        assertEquals(1f, ClimbTiles.textScale(room = 90f, needed = 60f)!!, 1e-6f)
        assertEquals(0.75f, ClimbTiles.textScale(room = 45f, needed = 60f)!!, 1e-6f)
        assertEquals(0.6f, ClimbTiles.textScale(room = 36f, needed = 60f)!!, 1e-6f)
        assertNull(ClimbTiles.textScale(room = 35f, needed = 60f))
    }

    // --- Fields ---

    @Test
    fun `the grade is the one of the tile under the rider`() {
        assertEquals(4.0, tiles.gradeAt(1099.0)!!, 1e-9)
        assertEquals(8.0, tiles.gradeAt(1100.0)!!, 1e-9)
        assertEquals(strip(1230.0).first().third, tiles.gradeAt(1230.0)!!, 1e-9)
    }

    @Test
    fun `the steepest tile ahead includes the one being ridden`() {
        assertEquals(12.0, tiles.steepestAhead(500.0)!!, 1e-9)
        assertEquals(12.0, tiles.steepestAhead(1299.0)!!, 1e-9)
        assertEquals(9.0, tiles.steepestAhead(1300.0)!!, 1e-9)
        assertEquals(7.0, tiles.steepestAhead(1799.0)!!, 1e-9)
    }

    @Test
    fun `without a profile there is no steepest tile`() {
        assertNull(ClimbTiles.of(climb(), null).steepestAhead(1000.0))
    }

    private fun gradeToTop(
        progress: Double,
        profile: ElevationProfile? = this.profile,
        climb: ClimbData = climb(),
    ): Double? {
        val route = RouteData(1800.0, profile, listOf(climb), "test")
        return (ClimbEngine().update(route, progress, 500.0) as ClimbUiState.Shown).gradeToTop
    }

    @Test
    fun `the average to the top leaves out the approach`() {
        assertEquals(53.0 / 8, gradeToTop(700.0)!!, 1e-9)
        assertEquals(53.0 / 8, gradeToTop(1000.0)!!, 1e-9)
    }

    @Test
    fun `the average to the top is about the road that is left`() {
        assertEquals(29.0 / 5, gradeToTop(1300.0)!!, 1e-9)
        assertEquals(7.0, gradeToTop(1799.0)!!, 1e-6)
    }

    @Test
    fun `without a profile the average to the top is the climb's, like the tiles`() {
        // Karoo's total ascent counts every rise, so it can be more than the average gives
        val dips = climb().copy(totalElevation = 60.0)
        for (progress in listOf(700.0, 1000.0, 1300.0)) {
            assertEquals(6.5, gradeToTop(progress, profile = null, climb = dips)!!, 1e-9)
        }
    }

    @Test
    fun `there is no average to the top without road or climb`() {
        assertNull(gradeToTop(900.0, climb = climb(length = 0.0)))
        assertNull(gradeToTop(100.0)) // no climb within reach
    }
}
