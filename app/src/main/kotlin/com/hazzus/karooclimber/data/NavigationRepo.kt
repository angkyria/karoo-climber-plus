package com.hazzus.karooclimber.data

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.OnNavigationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Subscribes to [OnNavigationState] and exposes the normalized [RouteData]
 * for either route or destination navigation (null when idle).
 */
class NavigationRepo(private val karooSystem: KarooSystemService) {

    private val _route = MutableStateFlow<RouteData?>(null)
    val route: StateFlow<RouteData?> = _route

    private var consumerId: String? = null
    private val mapper = RouteMapper()

    fun start() {
        if (consumerId != null) return
        consumerId = karooSystem.addConsumer<OnNavigationState> { event ->
            _route.value = mapper.map(event.state)
        }
    }

    fun stop() {
        consumerId?.let { karooSystem.removeConsumer(it) }
        consumerId = null
        mapper.clear()
        _route.value = null
    }
}

/**
 * Turns Karoo's navigation states into [RouteData]. Karoo repeats the state during a
 * ride with a changing climb list, so this keeps the lists it has seen: the route's own,
 * and during a reroute the new way's, which counts from where Karoo computed that way.
 */
class RouteMapper {
    private val climbCache = ClimbListCache()
    private val rerouteCache = ClimbListCache()

    fun clear() {
        climbCache.clear()
        rerouteCache.clear()
    }

    fun map(state: OnNavigationState.NavigationState): RouteData? = when (state) {
        is OnNavigationState.NavigationState.Idle -> {
            clear()
            null
        }
        // Keys deliberately exclude the polylines: a mid-ride reroute may regenerate
        // them, and the climb lists and engine completed-list must survive that.
        is OnNavigationState.NavigationState.NavigatingRoute -> {
            val routeKey = "route:${state.name}:${state.reversed}"
            val listed = state.climbs.map { it.toClimbData() }
            // On the start line the way back has no length, and the list is the route's own.
            val onStartLine = !climbCache.holds(routeKey) && isEmptyWay(state.rejoinPolyline)
            val wayBack = state.rejoinDistance != null && !onStartLine
            // The way back and the list may not change in the same event: in between, Karoo
            // lists no climbs or still the previous ones, so known climbs tell whose they are.
            val rerouting = wayBack && when {
                listed.isEmpty() -> rerouteCache.holds(routeKey)
                else -> !climbCache.holdsAny(routeKey, listed)
            }
            val leftover = !wayBack && climbCache.holds(routeKey) && rerouteCache.holdsAny(routeKey, listed)
            if (!rerouting && !leftover) rerouteCache.clear()
            RouteData(
                routeDistance = state.routeDistance,
                profile = ElevationProfile.fromPolyline(state.routeElevationPolyline),
                climbs = (if (rerouting) rerouteCache else climbCache)
                    .reconcile(routeKey, if (leftover) emptyList() else listed),
                routeKey = routeKey,
                rerouting = rerouting,
                awaitingClimbs = wayBack && !rerouting,
            )
        }
        is OnNavigationState.NavigationState.NavigatingToDestination -> {
            val routeKey = "dest:${state.destination.id}"
            RouteData(
                routeDistance = null,
                profile = ElevationProfile.fromPolyline(state.elevationPolyline),
                climbs = climbCache.reconcile(routeKey, state.climbs.map { it.toClimbData() }),
                routeKey = routeKey,
            )
        }
    }

    private fun isEmptyWay(polyline: String?): Boolean =
        polyline.isNullOrEmpty() || Polyline.decode(polyline, ROUTE_POLYLINE_FACTOR).distinct().size < 2

    private fun OnNavigationState.NavigationState.Climb.toClimbData() = ClimbData(
        startDistance = startDistance,
        length = length,
        avgGrade = grade,
        totalElevation = totalElevation,
    )

    private companion object {
        const val ROUTE_POLYLINE_FACTOR = 1e5
    }
}

/**
 * Karoo OS re-emits [OnNavigationState] during a ride with climbs removed from
 * the `climbs` list once the rider reaches them (and may report an empty list
 * mid-reroute). Those two shrink cases keep the fuller cached list so climb
 * count and progress stay stable for the whole ride. Any other content change —
 * a newly computed way re-bases `startDistance` values and drops climbs the rider
 * will skip (karoo-ext climbs carry no id, so full value equality is the only
 * identity) — adopts the incoming list: it is the route truth now, and stale
 * distances trigger climbs kilometers off.
 */
class ClimbListCache {
    private var key: String? = null
    private var climbs: List<ClimbData> = emptyList()

    fun reconcile(routeKey: String, incoming: List<ClimbData>): List<ClimbData> {
        if (routeKey != key) {
            key = routeKey
            climbs = incoming
        } else if (incoming.isNotEmpty() && !incoming.all { it in climbs }) {
            climbs = incoming
        }
        return climbs
    }

    fun holds(routeKey: String): Boolean = routeKey == key && climbs.isNotEmpty()

    fun holdsAny(routeKey: String, listed: List<ClimbData>): Boolean =
        routeKey == key && listed.any { it in climbs }

    fun clear() {
        key = null
        climbs = emptyList()
    }
}
