package io.github.timoke.notificationrouter.routing

/** Everything that decides whether routing should be on. Devices are named by their Bluetooth address. */
data class RoutingFacts(
    /** Notification access is granted. Muting without replaying would make the user miss notifications. */
    val canReplay: Boolean,
    /** The main switch in the app. */
    val enabled: Boolean,
    /** Off for now, see [pauseEnds]. */
    val paused: Boolean,
    /** Ringing or in a call, when Android sends media wherever the call goes. */
    val inCall: Boolean,
    /** The devices that music plays on, or would play on when it starts. More than one if Android plays to several. */
    val musicDevices: Set<String>,
    /** The linked devices of which the user wants the notification sounds on the phone. */
    val devicesWithSoundsOnPhone: Set<String>
) {
    val musicNeedsRouting: Boolean
        get() = musicDevices.any { it in devicesWithSoundsOnPhone }
}

enum class RoutingDecision { ROUTE, DO_NOT_ROUTE, KEEP_AS_IS }

fun decideRouting(facts: RoutingFacts): RoutingDecision = when {
    !facts.canReplay || !facts.enabled || facts.paused -> RoutingDecision.DO_NOT_ROUTE
    facts.inCall -> RoutingDecision.KEEP_AS_IS
    facts.musicNeedsRouting -> RoutingDecision.ROUTE
    else -> RoutingDecision.DO_NOT_ROUTE
}

/** A pause lasts until the device is gone, so routing works again the next time it connects. */
fun pauseEnds(facts: RoutingFacts): Boolean = facts.paused && !facts.inCall && !facts.musicNeedsRouting
