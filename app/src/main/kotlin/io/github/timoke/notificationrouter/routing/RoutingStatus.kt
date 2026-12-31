package io.github.timoke.notificationrouter.routing

enum class RoutingStatus {
    OFF,
    ON,

    /** Routing runs, but Android did not allow muting, so the original sounds still play. */
    MUTE_BLOCKED
}
