package io.github.timoke.notificationrouter.shade

import io.github.timoke.notificationrouter.routing.RoutingState
import io.github.timoke.notificationrouter.routing.RoutingStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TileStateTest {
    private fun state(
        status: RoutingStatus,
        enabled: Boolean = true,
        paused: Boolean = false,
        permissionsMissing: Boolean = false
    ) = tileState(RoutingState(enabled, paused), status, permissionsMissing)

    @Test
    fun `follows routing`() {
        assertEquals(TileState.ACTIVE, state(RoutingStatus.ON))
        assertEquals(TileState.READY, state(RoutingStatus.OFF))
        assertEquals(TileState.PAUSED, state(RoutingStatus.OFF, paused = true))
        assertEquals(TileState.OFF, state(RoutingStatus.OFF, enabled = false))
    }

    @Test
    fun `sends the user to the app when something is wrong`() {
        assertEquals(TileState.NEEDS_APP, state(RoutingStatus.MUTE_BLOCKED))
        assertEquals(TileState.NEEDS_APP, state(RoutingStatus.OFF, permissionsMissing = true))
    }

    @Test
    fun `does not ask for permissions while switched off`() {
        assertEquals(TileState.OFF, state(RoutingStatus.OFF, enabled = false, permissionsMissing = true))
    }
}
