package io.github.timoke.notificationrouter.routing

/** Everything that decides whether routing should be on. Devices are named by their Bluetooth address. */
data class RoutingFacts(
    /** Notification access is granted. Muting without replaying would make the user miss notifications. */
    val canReplay: Boolean,
    /** Turned on by hand, whatever is connected. */
    val forced: Boolean,
    /** Ringing or in a call, when Android sends media wherever the call goes. */
    val inCall: Boolean,
    /** The devices that music plays on, or would play on when it starts. More than one if Android plays to several. */
    val musicDevices: Set<String>,
    /** The linked devices of which the user wants the notification sounds on the phone. */
    val devicesWithSoundsOnPhone: Set<String>
)

enum class RoutingDecision { ROUTE, DO_NOT_ROUTE, KEEP_AS_IS }

fun decideRouting(facts: RoutingFacts): RoutingDecision = when {
    !facts.canReplay -> RoutingDecision.DO_NOT_ROUTE
    facts.forced -> RoutingDecision.ROUTE
    facts.inCall -> RoutingDecision.KEEP_AS_IS
    facts.musicDevices.any { it in facts.devicesWithSoundsOnPhone } -> RoutingDecision.ROUTE
    else -> RoutingDecision.DO_NOT_ROUTE
}
