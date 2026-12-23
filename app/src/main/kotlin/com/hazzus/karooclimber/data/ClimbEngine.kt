package com.hazzus.karooclimber.data

import kotlin.math.abs
import kotlin.math.min

/**
 * Pure logic producing the overlay state. With a route that has climbs the state
 * is always [ClimbUiState.Shown] (permanent chip); [ClimbUiState.Shown.active] is
 * set while approaching/on a climb.
 *
 * Holds per-ride state:
 *  - stickiness so trigger-boundary GPS noise doesn't flap the active climb;
 *  - the climbs the rider actually topped. Karoo climbs carry no id and a
 *    reroute re-bases their distances (and drops passed ones from the list),
 *    so completions are recorded separately, with the climb data frozen at
 *    completion time, and only for climbs the rider was observed on — climbs
 *    skipped by joining the route mid-way never count;
 *  - during a reroute, where the count along the new way began: Karoo lists its
 *    climbs from there, see [RouteData.rerouting].
 */
class ClimbEngine(
    /** Extra meters past the trigger boundary required to re-activate after a drop-out. */
    private val reappearMargin: Double = 100.0,
) {
    private var routeKey: String? = null
    private var shownKey: String? = null
    private var recentlyHiddenKey: String? = null

    /** Climb currently under the rider; completion is recorded when leaving it past the top. */
    private var riding: ClimbData? = null
    private val completed = mutableListOf<ClimbData>()

    /** Where the rider was placed last, to tell riding over a top from landing past it. */
    private var placedAt: Double? = null

    /** Progress where the count along the new way starts; null while not rerouting. */
    private var rerouteAnchor: Double? = null
    private var rerouteClimbs: List<ClimbData> = emptyList()
    private var rerouteProgress: Double? = null

    /** How often progress has changed on the new way so far, and whether a reading is missing. */
    private var rerouteReadings = 0
    private var rerouteGap = false

    /** Forget all per-ride state (ride ended, demo loop wrapped). */
    fun reset() {
        routeKey = null
        shownKey = null
        recentlyHiddenKey = null
        riding = null
        placedAt = null
        completed.clear()
        forgetReroute()
    }

    private fun forgetReroute() {
        rerouteAnchor = null
        rerouteClimbs = emptyList()
        rerouteProgress = null
        rerouteReadings = 0
        rerouteGap = false
    }

    fun update(route: RouteData?, progress: Double?, triggerDistance: Double): ClimbUiState {
        if (route == null) {
            reset()
            return ClimbUiState.Hidden
        }
        if (route.routeKey != routeKey) {
            reset()
            routeKey = route.routeKey
        }
        if (route.rerouting) {
            // Karoo gives no elevation for the new way, and the route's profile is about
            // another piece of road: without a profile climbs are drawn as a plain slope.
            val moved = movedSinceReroute(route.climbs, progress)
            return stateAt(route.copy(profile = null), moved, triggerDistance)
        }
        // the count starts with the way back, even when Karoo lists its climbs later
        if (route.awaitingClimbs) movedSinceReroute(emptyList(), progress) else forgetReroute()
        // off the route without a way back: nothing to place, but the ride goes on
        if (progress == null) return ClimbUiState.Hidden
        return stateAt(route, progress.coerceAtLeast(0.0), triggerDistance)
    }

    private fun movedSinceReroute(climbs: List<ClimbData>, reading: Double?): Double {
        // Karoo leaves the list alone until it computes another way, so a list without
        // any climb of the last one counts from here.
        if (climbs.isNotEmpty()) {
            if (rerouteClimbs.isNotEmpty() && climbs.none { it in rerouteClimbs }) forgetReroute()
            rerouteClimbs = climbs
        }

        val last = rerouteProgress
        val progress = reading ?: last ?: return 0.0
        val step = progress - (last ?: progress)
        val anchor = rerouteAnchor?.let { if (switchedWays(step)) it + step else min(it, progress) }
            ?: progress
        if (step != 0.0) rerouteReadings++
        rerouteGap = reading == null
        rerouteProgress = progress
        rerouteAnchor = anchor
        return progress - anchor
    }

    /**
     * Whether a step in progress is distance-to-destination switching to the new way rather
     * than riding. That can happen just after Karoo reports the way; later steps are ridden,
     * however long the readings were missing.
     */
    private fun switchedWays(step: Double): Boolean =
        rerouteReadings < SETTLING_READINGS &&
            abs(step) > if (rerouteGap) MAX_RIDDEN_GAP_METERS else MAX_RIDDEN_STEP_METERS

    /** The state with the rider at [progress], in the distances [route]'s climbs are given in. */
    private fun stateAt(route: RouteData, progress: Double, triggerDistance: Double): ClimbUiState {
        if (route.climbs.isEmpty() && completed.isEmpty()) return ClimbUiState.Hidden

        val sorted = route.climbs.sortedBy { it.startDistance }
        recordCompletion(sorted, progress)

        // Climbs still to ride: skipped-behind ones (never ridden, progress already
        // past their top) drop out here — a reroute took them off the rider's path.
        val ahead = sorted.filter { progress < it.endDistance }
        val active = selectActive(route, ahead, progress, triggerDistance)

        return ClimbUiState.Shown(
            climbs = completed.map { ClimbEntry(it, done = true) } +
                ahead.map { ClimbEntry(it, done = false) },
            progress = progress,
            profile = route.profile,
            active = active,
        )
    }

    private fun recordCompletion(sorted: List<ClimbData>, progress: Double) {
        val onClimb = sorted.firstOrNull { progress >= it.startDistance && progress < it.endDistance }
        // a climb no longer on the list was measured from elsewhere: its top can't be placed now
        val prev = riding?.takeIf { it in sorted }
        // landing far past the top is a shortcut or a lost position, not riding over it
        val ridden = progress - (placedAt ?: progress) <= MAX_RIDDEN_GAP_METERS
        placedAt = progress
        if (ridden && prev != null && prev != onClimb && progress >= prev.endDistance && prev !in completed) {
            completed += prev
        }
        riding = onClimb
    }

    private fun selectActive(
        route: RouteData,
        ahead: List<ClimbData>,
        progress: Double,
        triggerDistance: Double,
    ): ClimbUiState.ActiveClimb? {
        // First climb not yet topped whose trigger window has been entered.
        val aheadIndex = ahead.indexOfFirst { progress >= it.startDistance - triggerDistance }
        if (aheadIndex < 0) {
            if (shownKey != null) {
                recentlyHiddenKey = shownKey
                shownKey = null
            }
            return null
        }

        val climb = ahead[aheadIndex]
        val key = "${route.routeKey}:${climb.startDistance}"

        // Hysteresis: this climb just flapped off at the trigger boundary — require
        // progress a margin beyond the boundary (or actual climb start) to re-activate.
        if (shownKey != key && recentlyHiddenKey == key &&
            progress < climb.startDistance - triggerDistance + reappearMargin &&
            progress < climb.startDistance
        ) {
            return null
        }
        shownKey = key
        recentlyHiddenKey = null

        return ClimbUiState.ActiveClimb(
            climb = climb,
            index = completed.size + aheadIndex,
            distanceToStart = (climb.startDistance - progress).coerceAtLeast(0.0),
            distanceToTop = (climb.endDistance - progress).coerceAtLeast(0.0),
            elevationToTop = elevationToTop(route.profile, climb, progress),
        )
    }

    private fun elevationToTop(profile: ElevationProfile?, climb: ClimbData, progress: Double): Double {
        val onClimbProgress = progress.coerceIn(climb.startDistance, climb.endDistance)
        return if (profile != null) {
            (profile.elevationAt(climb.endDistance) - profile.elevationAt(onClimbProgress))
                .coerceAtLeast(0.0)
        } else {
            // no profile: assume constant grade
            val remainingFraction =
                ((climb.endDistance - onClimbProgress) / climb.length).coerceIn(0.0, 1.0)
            climb.totalElevation * remainingFraction
        }
    }

    private companion object {
        /** The most a rider covers between two readings, about a second apart. */
        const val MAX_RIDDEN_STEP_METERS = 60.0

        /** The most taken for riding when readings were missing in between. */
        const val MAX_RIDDEN_GAP_METERS = 200.0

        /** Changes in progress within which Karoo may still switch to a new way. */
        const val SETTLING_READINGS = 4
    }
}
