package com.hazzus.karooclimber

import com.hazzus.karooclimber.data.ClimbData
import com.hazzus.karooclimber.data.ClimbEngine
import com.hazzus.karooclimber.data.ClimbUiState
import com.hazzus.karooclimber.data.ElevationProfile
import com.hazzus.karooclimber.data.RouteData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimbEngineTest {

    /**
     * Fixed test route (independent of DemoData):
     * flat to 2 km @ 100 m; climb A 2–4.5 km to 280 m; descent to 150 m at 7 km;
     * climb B 7–8.2 km to 240 m; flat finish at 10 km.
     */
    private val route = RouteData(
        routeDistance = 10000.0,
        profile = ElevationProfile.fromPoints(
            listOf(
                ElevationProfile.Point(0.0, 100.0),
                ElevationProfile.Point(2000.0, 100.0),
                ElevationProfile.Point(2500.0, 110.0),
                ElevationProfile.Point(3000.0, 145.0),
                ElevationProfile.Point(3500.0, 215.0),
                ElevationProfile.Point(4000.0, 255.0),
                ElevationProfile.Point(4500.0, 280.0),
                ElevationProfile.Point(6000.0, 160.0),
                ElevationProfile.Point(7000.0, 150.0),
                ElevationProfile.Point(8200.0, 240.0),
                ElevationProfile.Point(10000.0, 240.0),
            ),
        ),
        climbs = listOf(
            ClimbData(startDistance = 2000.0, length = 2500.0, avgGrade = 7.2, totalElevation = 180.0),
            ClimbData(startDistance = 7000.0, length = 1200.0, avgGrade = 7.5, totalElevation = 90.0),
        ),
        routeKey = "test",
    )
    private val trigger = 500.0

    private fun shownAt(engine: ClimbEngine, progress: Double): ClimbUiState.Shown {
        val state = engine.update(route, progress, trigger)
        assertTrue("expected Shown at $progress, got $state", state is ClimbUiState.Shown)
        return state as ClimbUiState.Shown
    }

    /** Rides from one point to another, a reading every 20 m, and returns the last state. */
    private fun ride(engine: ClimbEngine, from: Double, to: Double, on: RouteData = route): ClimbUiState.Shown {
        var at = from
        while (at < to) {
            engine.update(on, at, trigger)
            at += 20.0
        }
        return shown(engine.update(on, to, trigger))
    }

    private fun activeAt(engine: ClimbEngine, progress: Double): ClimbUiState.ActiveClimb {
        val shown = shownAt(engine, progress)
        val active = shown.active
        assertTrue("expected active climb at $progress", active != null)
        return active!!
    }

    @Test
    fun `hidden with no route or progress`() {
        val engine = ClimbEngine()
        assertEquals(ClimbUiState.Hidden, engine.update(null, 100.0, trigger))
        assertEquals(ClimbUiState.Hidden, engine.update(route, null, trigger))
    }

    @Test
    fun `hidden when the route has no climbs`() {
        val engine = ClimbEngine()
        assertEquals(ClimbUiState.Hidden, engine.update(route.copy(climbs = emptyList()), 1000.0, trigger))
    }

    @Test
    fun `shown without active before trigger window`() {
        val engine = ClimbEngine()
        // climb A starts at 2000, trigger 500 -> no active until 1500
        assertNull(shownAt(engine, 1000.0).active)
        assertNull(shownAt(engine, 1499.0).active)
    }

    @Test
    fun `counts total and completed climbs`() {
        val engine = ClimbEngine()
        val early = shownAt(engine, 1000.0)
        assertEquals(2, early.totalCount)
        assertEquals(0, early.completedCount)
        assertEquals(2, early.upcoming.size)

        val betweenClimbs = ride(engine, 3000.0, 6000.0) // topped A
        assertEquals(1, betweenClimbs.completedCount)
        assertEquals(2, betweenClimbs.totalCount)
        assertEquals(1, betweenClimbs.upcoming.size)

        val afterAll = ride(engine, 6000.0, 9500.0) // topped B
        assertEquals(2, afterAll.completedCount)
        assertEquals(2, afterAll.totalCount)
        assertTrue(afterAll.upcoming.isEmpty())
        assertNull(afterAll.active)
    }

    @Test
    fun `climbs never ridden do not count as completed or total`() {
        val engine = ClimbEngine()
        // rider joins the route between the climbs without ever riding climb A
        val s = shownAt(engine, 6000.0)
        assertEquals(0, s.completedCount)
        assertEquals(1, s.totalCount)
        assertEquals(1, s.upcoming.size)
    }

    @Test
    fun `completed climbs survive reroute list adoption`() {
        val engine = ClimbEngine()
        ride(engine, 3000.0, 5000.0) // topped climb A
        // reroute: climb list re-based and climb A dropped, same route key
        val rebasedB = ClimbData(startDistance = 6500.0, length = 1200.0, avgGrade = 7.5, totalElevation = 90.0)
        val rerouted = route.copy(climbs = listOf(rebasedB))
        val s = engine.update(rerouted, 5000.0, trigger) as ClimbUiState.Shown
        assertEquals(1, s.completedCount)
        assertEquals(2, s.totalCount)
        assertTrue(s.climbs.first().done)
        assertEquals(route.climbs[0], s.climbs.first().climb)
        assertEquals(rebasedB, s.climbs.last().climb)

        // riding and topping the re-based climb counts it on top
        val done = ride(engine, 5000.0, 7800.0, on = rerouted)
        assertEquals(2, done.completedCount)
        assertEquals(2, done.totalCount)
    }

    @Test
    fun `active when approaching within trigger distance`() {
        val engine = ClimbEngine()
        val active = activeAt(engine, 1600.0)
        assertEquals(0, active.index)
        assertEquals(400.0, active.distanceToStart, 1e-9)
        assertEquals(2900.0, active.distanceToTop, 1e-9) // 4500 - 1600
        // full climb ascent remains: 280 - 100
        assertEquals(180.0, active.elevationToTop, 1e-9)
    }

    @Test
    fun `values mid-climb`() {
        val engine = ClimbEngine()
        val active = activeAt(engine, 3500.0)
        assertEquals(0.0, active.distanceToStart, 1e-9)
        assertEquals(1000.0, active.distanceToTop, 1e-9)
        // profile at 3500 = 215; top 280
        assertEquals(65.0, active.elevationToTop, 1e-9)
    }

    @Test
    fun `no active after topping, then second climb activates`() {
        val engine = ClimbEngine()
        activeAt(engine, 3000.0)
        assertNull(ride(engine, 3000.0, 4510.0).active)
        assertNull(shownAt(engine, 6000.0).active)
        // climb B triggers at 6500
        val b = activeAt(engine, 6600.0)
        assertEquals(1, b.index)
        assertEquals(400.0, b.distanceToStart, 1e-9)
        assertEquals(90.0, b.elevationToTop, 1e-9)
    }

    @Test
    fun `boundary noise does not flap the active climb`() {
        val engine = ClimbEngine(reappearMargin = 100.0)
        activeAt(engine, 1501.0) // active just inside trigger
        // GPS noise drops progress back before boundary -> inactive
        assertNull(shownAt(engine, 1495.0).active)
        // creeping back barely over the boundary must NOT re-activate yet
        assertNull(shownAt(engine, 1505.0).active)
        // but well past the margin it activates again
        activeAt(engine, 1601.0)
    }

    @Test
    fun `reappear margin does not delay first activation`() {
        val engine = ClimbEngine(reappearMargin = 100.0)
        activeAt(engine, 1500.0)
    }

    @Test
    fun `on-climb activation is immediate even after flap`() {
        val engine = ClimbEngine(reappearMargin = 100.0)
        activeAt(engine, 1501.0)
        shownAt(engine, 1495.0) // deactivate
        // jumping straight onto the climb activates regardless of margin
        activeAt(engine, 2001.0)
    }

    @Test
    fun `no profile falls back to proportional elevation`() {
        val noProfile = route.copy(profile = null)
        val engine = ClimbEngine()
        val state = engine.update(noProfile, 3250.0, trigger) as ClimbUiState.Shown
        // halfway up climb A (2000 + 2500/2) -> half of 180
        assertEquals(90.0, state.active!!.elevationToTop, 1e-9)
    }

    @Test
    fun `the route is never entered before its start`() {
        // on the start line distance-to-destination can read a little over the route's length
        assertEquals(0.0, shownAt(ClimbEngine(), -40.0).progress, 1e-9)
    }

    @Test
    fun `route change resets state`() {
        val engine = ClimbEngine()
        activeAt(engine, 3000.0)
        assertEquals(ClimbUiState.Hidden, engine.update(null, null, trigger))
        val other = route.copy(routeKey = "other")
        val state = engine.update(other, 3000.0, trigger) as ClimbUiState.Shown
        assertTrue(state.active != null)
    }

    // --- Rerouting: climbs counted from where Karoo computed the new way ---

    /** The test route while Karoo guides the rider back to it, with [climbs] on the new way. */
    private fun rerouted(vararg climbs: ClimbData) = route.copy(climbs = climbs.toList(), rerouting = true)

    private fun climb(start: Double, length: Double = 600.0) =
        ClimbData(startDistance = start, length = length, avgGrade = 10.0, totalElevation = length / 10)

    private fun shown(state: ClimbUiState): ClimbUiState.Shown {
        assertTrue("expected Shown, got $state", state is ClimbUiState.Shown)
        return state as ClimbUiState.Shown
    }

    private fun toNextClimb(s: ClimbUiState.Shown): Double = s.upcoming.first().startDistance - s.progress

    @Test
    fun `reroute distances count down as the rider moves`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        assertEquals(1000.0, toNextClimb(shown(engine.update(way, 5000.0, trigger))), 1e-9)
        assertEquals(940.0, toNextClimb(shown(engine.update(way, 5060.0, trigger))), 1e-9)
        assertEquals(880.0, toNextClimb(shown(engine.update(way, 5120.0, trigger))), 1e-9)
    }

    @Test
    fun `a newly computed way counts from where it was computed`() {
        val engine = ClimbEngine()
        engine.update(rerouted(climb(1000.0)), 5000.0, trigger)
        engine.update(rerouted(climb(1000.0)), 5060.0, trigger)
        // rider ignored the way back: Karoo computes another one, from here
        val s = shown(engine.update(rerouted(climb(800.0)), 5060.0, trigger))
        assertEquals(800.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `a climb dropped from the reroute list does not restart the count`() {
        val engine = ClimbEngine()
        ride(engine, 5000.0, 5080.0, on = rerouted(climb(50.0, length = 40.0), climb(2000.0)))
        val s = shown(engine.update(rerouted(climb(2000.0)), 5095.0, trigger))
        assertEquals(1905.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `climbs added further on do not restart the count`() {
        val engine = ClimbEngine()
        engine.update(rerouted(climb(1000.0)), 5000.0, trigger)
        val s = shown(engine.update(rerouted(climb(1000.0), climb(9000.0)), 5060.0, trigger))
        assertEquals(940.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `a climb on the new way is a plain slope, not a piece of the route's profile`() {
        val s = shown(ClimbEngine().update(rerouted(climb(300.0)), 5000.0, trigger))
        assertNull(s.profile)
        val active = s.active!!
        assertEquals(300.0, active.distanceToStart, 1e-9)
        assertEquals(900.0, active.distanceToTop, 1e-9)
        assertEquals(60.0, active.elevationToTop, 1e-9) // the route is flat at 300-900 m
    }

    @Test
    fun `rejoining goes back to the route's distances and profile`() {
        val engine = ClimbEngine()
        engine.update(rerouted(climb(300.0)), 5000.0, trigger)
        val s = shown(engine.update(route, 6600.0, trigger))
        assertSame(route.profile, s.profile)
        assertEquals(400.0, s.active!!.distanceToStart, 1e-9) // climb B at 7000
    }

    @Test
    fun `a second reroute counts from its own start`() {
        val engine = ClimbEngine()
        engine.update(rerouted(climb(1000.0)), 5000.0, trigger)
        engine.update(route, 5080.0, trigger) // rejoined
        // off the route again, and the new way happens to have the same climb at the same distance
        val s = shown(engine.update(rerouted(climb(1000.0)), 5090.0, trigger))
        assertEquals(1000.0, toNextClimb(s), 1e-9)
    }

    // Karoo sends the new list and distance-to-destination separately: progress can step
    // by the difference between the two ways while the rider has hardly moved.

    @Test
    fun `progress stepping ahead to a shorter way is not riding`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        engine.update(way, 5000.0, trigger)
        engine.update(way, 8000.0, trigger) // the new way skips 3 km of the route
        assertEquals(980.0, toNextClimb(shown(engine.update(way, 8020.0, trigger))), 1e-9)
    }

    @Test
    fun `progress stepping back to a longer way does not hold up the count`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        engine.update(way, 5000.0, trigger)
        engine.update(way, 3000.0, trigger) // the new way adds 2 km
        assertEquals(980.0, toNextClimb(shown(engine.update(way, 3020.0, trigger))), 1e-9)
    }

    @Test
    fun `a way back of a few metres does not hold up the count`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        engine.update(way, 5000.0, trigger)
        engine.update(way, 4940.0, trigger)
        assertEquals(980.0, toNextClimb(shown(engine.update(way, 4960.0, trigger))), 1e-9)
    }

    @Test
    fun `position noise while stopped does not bring the climb closer`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        repeat(60) {
            engine.update(way, 5000.0, trigger)
            engine.update(way, 5008.0, trigger)
        }
        assertEquals(1000.0, toNextClimb(shown(engine.update(way, 5000.0, trigger))), 1e-9)
    }

    // Off the route Karoo can stop reporting distance-to-destination altogether.

    @Test
    fun `losing the position keeps the climbs already done`() {
        val engine = ClimbEngine()
        ride(engine, 3000.0, 5000.0) // topped climb A
        assertEquals(ClimbUiState.Hidden, engine.update(route, null, trigger))
        assertEquals(1, shownAt(engine, 5200.0).completedCount)
    }

    @Test
    fun `losing the position during a reroute holds the distances`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(1000.0))
        engine.update(way, 5000.0, trigger)
        engine.update(way, 5060.0, trigger)
        assertEquals(940.0, toNextClimb(shown(engine.update(way, null, trigger))), 1e-9)
    }

    @Test
    fun `a reroute without a position shows the distances Karoo gave`() {
        val s = shown(ClimbEngine().update(rerouted(climb(1000.0)), null, trigger))
        assertEquals(1000.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `ending navigation forgets the climbs already done`() {
        val engine = ClimbEngine()
        ride(engine, 3000.0, 5000.0) // topped climb A
        engine.update(null, null, trigger)
        assertEquals(0, shownAt(engine, 5200.0).completedCount)
    }

    @Test
    fun `a climb begun on the new way counts once, when it is topped on the route`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(50.0))
        engine.update(way, 7000.0, trigger)
        ride(engine, 7000.0, 7100.0, on = way) // 50 m up it
        // back on the route, on climb B (7000-8200)
        assertEquals(0, shownAt(engine, 7110.0).completedCount)
        assertEquals(1, ride(engine, 7110.0, 8210.0).completedCount)
    }

    @Test
    fun `a climb left halfway is not done when the position returns past its top`() {
        val engine = ClimbEngine()
        ride(engine, 1900.0, 2300.0) // 300 m up climb A, then off the route
        engine.update(route, null, trigger)
        assertEquals(0, shownAt(engine, 5000.0).completedCount)
    }

    @Test
    fun `a climb left halfway is not done when progress steps past its top`() {
        val engine = ClimbEngine()
        ride(engine, 1900.0, 2300.0) // 300 m up climb A; the new way skips its top
        assertEquals(0, shownAt(engine, 5000.0).completedCount)
    }

    @Test
    fun `a short dropout over the top still counts the climb`() {
        val engine = ClimbEngine()
        ride(engine, 4000.0, 4450.0)
        engine.update(route, null, trigger)
        assertEquals(1, shownAt(engine, 4550.0).completedCount)
    }

    @Test
    fun `distance ridden without readings counts once the way is settled`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(4000.0))
        ride(engine, 5000.0, 6000.0, on = way)
        engine.update(way, null, trigger)
        assertEquals(2700.0, toNextClimb(shown(engine.update(way, 6300.0, trigger))), 1e-9)
    }

    @Test
    fun `progress stepping to a slightly shorter way is not riding`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(2850.0))
        engine.update(way, 5000.0, trigger)
        assertEquals(2850.0, toNextClimb(shown(engine.update(way, 5150.0, trigger))), 1e-9)
    }

    @Test
    fun `a new way computed without a position counts from its first reading`() {
        val engine = ClimbEngine()
        ride(engine, 5000.0, 6000.0, on = rerouted(climb(4000.0)))
        val second = rerouted(climb(2850.0))
        engine.update(second, null, trigger)
        assertEquals(2850.0, toNextClimb(shown(engine.update(second, 6050.0, trigger))), 1e-9)
    }

    @Test
    fun `climbs listed late count from where the way back began`() {
        val engine = ClimbEngine()
        ride(engine, 5000.0, 5200.0, on = route.copy(awaitingClimbs = true))
        val s = shown(engine.update(rerouted(climb(4000.0)), 5200.0, trigger))
        assertEquals(3800.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `climbs of a second way back listed late count from where that one began`() {
        val engine = ClimbEngine()
        ride(engine, 5000.0, 5400.0, on = rerouted(climb(1000.0)))
        ride(engine, 5400.0, 6000.0) // back on the route, then off it again
        ride(engine, 6000.0, 6200.0, on = route.copy(awaitingClimbs = true))
        val s = shown(engine.update(rerouted(climb(4000.0)), 6200.0, trigger))
        assertEquals(3800.0, toNextClimb(s), 1e-9)
    }

    @Test
    fun `missing readings just after a new way are still ridden`() {
        val engine = ClimbEngine()
        val way = rerouted(climb(4000.0))
        engine.update(way, 5000.0, trigger)
        engine.update(way, null, trigger)
        assertEquals(3900.0, toNextClimb(shown(engine.update(way, 5100.0, trigger))), 1e-9)
    }

    @Test
    fun `a climb of the new way is not measured against the route`() {
        val engine = ClimbEngine()
        // off the route at its start: both count from about the same point
        ride(engine, 0.0, 600.0, on = rerouted(climb(100.0))) // 100 m below its top
        assertEquals(0, shownAt(engine, 750.0).completedCount)
    }

    // --- The same hill in other distances ---

    private fun active(start: Double, length: Double, progress: Double): ClimbUiState.ActiveClimb =
        shown(ClimbEngine().update(route.copy(climbs = listOf(climb(start, length))), progress, trigger)).active!!

    @Test
    fun `a climb keeps its identity when a reroute measures it anew`() {
        // 70.7 km + 4440 m on the route, 20.7 km + 4470 m on the way back, as Karoo listed it
        assertTrue(active(20_670.0, 4_470.0, 20_270.0).isSameHillAs(active(70_710.0, 4_440.0, 70_260.0)))
    }

    @Test
    fun `the next climb is another hill, even of the same length`() {
        val atTheTop = active(1000.0, 2000.0, 2990.0)
        assertFalse(active(3300.0, 2000.0, 3000.0).isSameHillAs(atTheTop))
    }

    @Test
    fun `a longer climb ending at the same distance is another hill`() {
        assertFalse(active(1000.0, 1000.0, 1000.0).isSameHillAs(active(600.0, 1400.0, 1000.0)))
    }
}
