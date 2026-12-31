package io.github.timoke.notificationrouter.shade

import io.github.timoke.notificationrouter.routing.RoutingState
import io.github.timoke.notificationrouter.routing.RoutingStatus

enum class TileState {
    OFF,
    PAUSED,
    ACTIVE,

    /** On, but no device with its sounds on the phone has the music. */
    READY,

    /** Something is wrong that only the app can explain. */
    NEEDS_APP
}

fun tileState(routing: RoutingState, status: RoutingStatus, permissionsMissing: Boolean): TileState = when {
    !routing.enabled -> TileState.OFF
    permissionsMissing || status == RoutingStatus.MUTE_BLOCKED -> TileState.NEEDS_APP
    routing.paused -> TileState.PAUSED
    status == RoutingStatus.ON -> TileState.ACTIVE
    else -> TileState.READY
}
