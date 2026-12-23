package com.hazzus.karooclimber

import com.hazzus.karooclimber.data.ClimbEngine
import com.hazzus.karooclimber.data.ClimbUiState
import com.hazzus.karooclimber.data.Polyline
import com.hazzus.karooclimber.data.RouteMapper
import com.hazzus.karooclimber.data.progressAlongRoute
import io.hammerhead.karooext.models.OnNavigationState.NavigationState.Climb
import io.hammerhead.karooext.models.OnNavigationState.NavigationState.NavigatingRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A reroute from end to end: Karoo's own events in, overlay state out.
 *
 * The two climb lists are what a Karoo reported on the Mallorca 312 route before and
 * during a reroute (route test of 2026-11-10, published in karoo-mountaineer's
 * ClimbListTest). The second one counts from where Karoo computed the new way, so the
 * climb at 70.7 km is listed at 20.7 km, behind a climb that is only on the detour.
 */
class RerouteTest {

    private fun climb(start: Double, length: Double, grade: Double) =
        Climb(startDistance = start, length = length, grade = grade, totalElevation = length * grade / 100)

    private val routeClimbs = listOf(
        climb(70_710.0, 4_440.0, 4.8),
        climb(78_870.0, 990.0, 3.0),
        climb(81_630.0, 6_480.0, 4.6),
        climb(91_110.0, 3_000.0, 4.4),
    )
    private val reroutedClimbs = listOf(
        climb(600.0, 5_100.0, 5.0),
        climb(20_670.0, 4_470.0, 4.7),
        climb(28_860.0, 960.0, 3.0),
        climb(31_620.0, 6_480.0, 4.6),
        climb(41_070.0, 3_000.0, 4.4),
    )

    private val mapper = RouteMapper()
    private val engine = ClimbEngine()

    private fun navigating(
        climbs: List<Climb>,
        rejoinDistance: Double? = null,
        rejoinPolyline: String? = rejoinDistance?.let { "_p~iF~ps|U_ulLnnqC" },
    ) = NavigatingRoute(
        routePolyline = "_p~iF~ps|U_ulLnnqC_mqNvxq`@",
        routeDistance = 312_000.0,
        routeElevationPolyline = Polyline.encode(listOf(0.0 to 10.0, 312_000.0 to 10.0), 10.0),
        rejoinPolyline = rejoinPolyline,
        rejoinDistance = rejoinDistance,
        name = "Mallorca 312",
        reversed = false,
        breadcrumb = false,
        pois = emptyList(),
        climbs = climbs,
    )

    /** One tick of the app: the navigation state and distance-to-destination Karoo reports. */
    private fun tick(event: NavigatingRoute, toDestination: Double?): ClimbUiState {
        val route = mapper.map(event)
        return engine.update(route, progressAlongRoute(route, toDestination), 500.0)
    }

    private fun shown(state: ClimbUiState): ClimbUiState.Shown {
        assertTrue("expected Shown, got $state", state is ClimbUiState.Shown)
        return state as ClimbUiState.Shown
    }

    @Test
    fun `climbs stay listed at their distance along the new way`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)

        val s = shown(tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0))

        assertEquals(
            listOf(600.0, 20_670.0, 28_860.0, 31_620.0, 41_070.0),
            s.upcoming.map { it.startDistance - s.progress },
        )
    }

    @Test
    fun `distances count down along the new way`() {
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0)

        val s = shown(tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_945.0))

        assertEquals(
            listOf(570.0, 20_640.0, 28_830.0, 31_590.0, 41_040.0),
            s.upcoming.map { it.startDistance - s.progress },
        )
    }

    @Test
    fun `rejoining goes back to the route's own list`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0)

        val s = shown(tick(navigating(routeClimbs), toDestination = 244_000.0)) // at 68 km

        assertEquals(
            listOf(2_710.0, 10_870.0, 13_630.0, 23_110.0),
            s.upcoming.map { it.startDistance - s.progress },
        )
    }

    @Test
    fun `rejoining halfway up a climb shows it though Karoo no longer lists it`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0)

        val s = shown(tick(navigating(routeClimbs.drop(1)), toDestination = 240_000.0)) // at 72 km

        assertEquals(70_710.0, s.active!!.climb.startDistance, 1e-9)
        assertEquals(3_150.0, s.active!!.distanceToTop, 1e-9)
    }

    @Test
    fun `distances count down on the way to the start line too`() {
        // 5 km before the start there is more to go than the route is long
        val toStart = navigating(listOf(climb(1_500.0, 900.0, 5.0)), rejoinDistance = 5_000.0)
        tick(toStart, toDestination = 317_000.0)

        val s = shown(tick(toStart, toDestination = 316_950.0))

        assertEquals(1_450.0, s.upcoming.single().startDistance - s.progress, 1e-9)
    }

    @Test
    fun `a climb on the new way shows to its top, then counts as done`() {
        var toDestination = 261_975.0
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination)
        // Karoo takes a climb off its list the moment the rider starts it
        val started = navigating(reroutedClimbs.drop(1), rejoinDistance = 18_000.0)
        fun rideOn(meters: Int): ClimbUiState.Shown {
            repeat(meters / 10) {
                toDestination -= 10.0
                tick(started, toDestination)
            }
            return shown(tick(started, toDestination))
        }

        val climbing = rideOn(1_600).active!!
        assertEquals(0.0, climbing.distanceToStart, 1e-9)
        assertEquals(4_100.0, climbing.distanceToTop, 1e-6)

        val topped = rideOn(4_200)
        assertEquals(1, topped.completedCount)
        assertEquals(4, topped.upcoming.size)
    }

    @Test
    fun `the route's climbs stay while Karoo still lists them during a reroute`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)

        val s = shown(tick(navigating(routeClimbs, rejoinDistance = 18_000.0), toDestination = 264_000.0))

        assertEquals(
            listOf(22_710.0, 30_870.0, 33_630.0, 43_110.0),
            s.upcoming.map { it.startDistance - s.progress },
        )
    }

    @Test
    fun `the route's climbs stay while Karoo lists none at the start of a reroute`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)

        val s = shown(tick(navigating(emptyList(), rejoinDistance = 18_000.0), toDestination = 264_000.0))

        assertEquals(
            listOf(22_710.0, 30_870.0, 33_630.0, 43_110.0),
            s.upcoming.map { it.startDistance - s.progress },
        )
    }

    @Test
    fun `the last climb on the new way stays when Karoo empties its list`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(listOf(climb(30.0, 900.0, 5.0)), rejoinDistance = 5_000.0), toDestination = 261_975.0)

        // the rider has started it, and it was the last one
        val s = shown(tick(navigating(emptyList(), rejoinDistance = 5_000.0), toDestination = 261_925.0))

        assertEquals(880.0, s.active!!.distanceToTop, 1e-9)
    }

    @Test
    fun `climbs of the new way still listed after rejoining are not the route's`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0)

        // back on the route at 72 km, on its first climb, before Karoo puts the list back
        tick(navigating(reroutedClimbs.drop(2)), toDestination = 240_000.0)
        val s = shown(tick(navigating(routeClimbs.drop(1)), toDestination = 239_990.0))

        assertEquals(70_710.0, s.active!!.climb.startDistance, 1e-9)
        assertEquals(3_140.0, s.active!!.distanceToTop, 1e-9)
    }

    @Test
    fun `a second reroute does not start with the climbs of the first`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_975.0)
        tick(navigating(routeClimbs), toDestination = 244_000.0)

        // off again at 68 km, before Karoo has the climbs of the new way
        val s = shown(tick(navigating(emptyList(), rejoinDistance = 700.0), toDestination = 244_000.0))

        assertEquals(2_710.0, s.upcoming.first().startDistance - s.progress, 1e-9)
    }

    @Test
    fun `a route first seen with a way back is its own once that is gone`() {
        tick(navigating(routeClimbs, rejoinDistance = 300.0), toDestination = 312_000.0)

        val s = shown(tick(navigating(routeClimbs), toDestination = 311_950.0))

        assertEquals(70_660.0, s.upcoming.first().startDistance - s.progress, 1e-9)
        assertNotNull(s.profile)
    }

    @Test
    fun `an empty way back on the start line leaves the route as it is`() {
        val near = climb(300.0, 2_000.0, 5.0)
        // first seen on the start line, where Karoo's way back has no length
        val onTheLine = shown(
            tick(navigating(listOf(near) + routeClimbs, rejoinDistance = 0.0, rejoinPolyline = ""), 312_000.0),
        )
        assertNotNull(onTheLine.profile)

        // on the first climb Karoo drops it from the list and the way back is gone
        val climbing = shown(tick(navigating(routeClimbs), toDestination = 311_640.0))
        assertEquals(1_940.0, climbing.active!!.distanceToTop, 1e-9)
    }

    @Test
    fun `an empty way back later in the ride does not replace the route's climbs`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0, rejoinPolyline = ""), toDestination = 261_975.0)

        // back on the route at 68 km, 2.71 km before its next climb
        val s = shown(tick(navigating(emptyList()), toDestination = 244_000.0))

        assertEquals(2_710.0, s.upcoming.first().startDistance - s.progress, 1e-9)
    }

    @Test
    fun `climbs listed late count from where Karoo computed the way`() {
        tick(navigating(routeClimbs), toDestination = 264_000.0)
        tick(navigating(emptyList(), rejoinDistance = 18_000.0), toDestination = 261_975.0)
        tick(navigating(emptyList(), rejoinDistance = 18_000.0), toDestination = 261_925.0)

        val s = shown(tick(navigating(reroutedClimbs, rejoinDistance = 18_000.0), toDestination = 261_925.0))

        assertEquals(550.0, s.upcoming.first().startDistance - s.progress, 1e-9)
    }
}
