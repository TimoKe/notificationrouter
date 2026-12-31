package io.github.timoke.notificationrouter.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import io.github.timoke.notificationrouter.Permission
import io.github.timoke.notificationrouter.devices.BluetoothState
import io.github.timoke.notificationrouter.devices.DeviceKind
import io.github.timoke.notificationrouter.devices.LinkedDevice
import io.github.timoke.notificationrouter.devices.PairedDevice
import io.github.timoke.notificationrouter.routing.RoutingState
import io.github.timoke.notificationrouter.routing.RoutingStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The situations of the prototype. */
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val speaker = PairedDevice("AA", "Middleton II", DeviceKind.SPEAKER, connected = true)
    private val earbuds = PairedDevice("BB", "Pixel Buds Pro", DeviceKind.HEADPHONES, connected = false)
    private val calls = mutableListOf<String>()

    private val actions = object : HomeActions {
        override fun setEnabled(enabled: Boolean) = called("enabled $enabled")
        override fun setPaused(paused: Boolean) = called("paused $paused")
        override fun fix(warning: Warning) = called("fix $warning")
        override fun link(address: String) = called("link $address")
        override fun unlink(address: String) = called("unlink $address")
        override fun setSoundsOnPhone(address: String, value: Boolean) = called("$address on phone $value")
        override fun setVolume(percent: Int) = called("volume $percent")
        override fun playTestSound() = called("test sound")
        override fun addTile() = called("add tile")
        private fun called(what: String) {
            calls += what
        }
    }

    private fun show(
        musicOn: String = speaker.address,
        enabled: Boolean = true,
        paused: Boolean = false,
        status: RoutingStatus = RoutingStatus.ON,
        missing: Set<Permission> = emptySet(),
        bluetooth: BluetoothState = BluetoothState(on = true, listOf(speaker, earbuds)),
        linked: List<PairedDevice> = listOf(speaker),
        volumeIsStuck: Boolean = false,
        offerTile: Boolean = false
    ) = compose.setContent {
        RouterTheme {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                HomeScreen(
                    homeState(
                        RoutingState(enabled, paused, setOf(musicOn)),
                        status,
                        missing,
                        bluetooth,
                        linked.map { LinkedDevice(it.address, it.name, it.kind, soundsOnPhone = true) },
                        volumeIsStuck
                    ),
                    volume = 70,
                    offerTile,
                    actions
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun assertCalled(vararg expected: String) = compose.runOnIdle { assertEquals(expected.toList(), calls) }

    @Test
    fun routingIsActive() {
        show()
        compose.onNodeWithText("Sounds play on your phone").assertExists()
        compose.onNodeWithText("Music stays on Middleton II.").assertExists()
        tap("Pause for now")
        compose.onNodeWithContentDescription("Routing").assertIsOn().performClick()
        assertCalled("paused true", "enabled false")
    }

    @Test
    fun routingIsPaused() {
        show(paused = true, status = RoutingStatus.OFF)
        compose.onNodeWithText("Routing is paused").assertExists()
        tap("Resume")
        assertCalled("paused false")
    }

    @Test
    fun routingIsOff() {
        show(enabled = false, status = RoutingStatus.OFF)
        compose.onNodeWithText("Routing is off").assertExists()
        compose.onNodeWithText("Phone").assertIsNotEnabled()
        compose.onNodeWithText("Pause for now").assertDoesNotExist()
    }

    @Test
    fun choosesWhereSoundsPlay() {
        show()
        compose.onNode(isToggleable() and hasText("Phone")).performScrollTo().assertIsOn()
        compose.onNode(isToggleable() and hasText("Speaker")).performClick()
        assertCalled("AA on phone false")
    }

    @Test
    fun twoDevicesAreConnected() {
        show(
            bluetooth = BluetoothState(on = true, listOf(speaker, earbuds.copy(connected = true))),
            linked = listOf(speaker, earbuds)
        )
        compose.onNodeWithText("Connected, plays your music").assertExists()
        compose.onNodeWithText("Connected").assertExists()
    }

    @Test
    fun nothingIsConnected() {
        show(musicOn = "", status = RoutingStatus.OFF, linked = listOf(earbuds))
        compose.onNodeWithText("Ready").assertExists()
        compose.onNodeWithText("Not connected").assertExists()
    }

    @Test
    fun addsTheFirstDevice() {
        show(status = RoutingStatus.OFF, linked = emptyList())
        compose.onNodeWithText("No devices yet").assertExists()
        tap("Add a device")
        compose.onNodeWithText("Paired with your phone").assertExists()
        compose.onNodeWithText("Pixel Buds Pro").performClick()
        assertCalled("link BB")
        compose.onNodeWithText("Paired with your phone").assertDoesNotExist()
    }

    @Test
    fun removesADevice() {
        show()
        compose.onNodeWithContentDescription("Options for Middleton II").performScrollTo().performClick()
        compose.onNodeWithText("Remove from this app").performClick()
        assertCalled("unlink AA")
    }

    @Test
    fun permissionsWereRemoved() {
        show(
            status = RoutingStatus.OFF,
            missing = setOf(Permission.BLUETOOTH, Permission.NOTIFICATION_ACCESS)
        )
        compose.onNodeWithText("Waiting for permission").assertExists()
        compose.onNodeWithText("Bluetooth permission was removed").assertExists()
        tap("Allow")
        tap("Open settings")
        assertCalled("fix NO_BLUETOOTH_PERMISSION", "fix NO_NOTIFICATION_ACCESS")
    }

    @Test
    fun bluetoothIsOff() {
        show(musicOn = "", status = RoutingStatus.OFF, bluetooth = BluetoothState(on = false, emptyList()))
        compose.onNodeWithText("Bluetooth is off").assertExists()
        compose.onAllNodesWithText("Middleton II").onFirst().assertExists()
        tap("Turn on")
        assertCalled("fix BLUETOOTH_OFF")
    }

    @Test
    fun problemsShowWithoutANotification() {
        show(status = RoutingStatus.MUTE_BLOCKED, volumeIsStuck = true)
        compose.onNodeWithText("Android blocked muting").assertExists()
        tap("Restore the volume")
        assertCalled("fix VOLUME_STILL_OFF")
    }

    @Test
    fun setsTheVolumeAndPlaysTheTestSound() {
        show()
        compose.onNodeWithContentDescription("Volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        tap("Play test sound")
        assertCalled("volume 40", "test sound")
    }

    @Test
    fun offersTheTile() {
        show(offerTile = true)
        tap("Add the tile")
        assertCalled("add tile")
    }

    @Test
    fun setupLeadsThroughThePermissions() {
        var state by mutableStateOf(SetupState(Permission.entries.toSet(), notificationsRefused = false))
        compose.setContent {
            RouterTheme {
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    SetupScreen(state, onGrant = { calls += "$it" }, onOpenAppInfo = { calls += "app info" })
                }
            }
        }
        tap("Allow")
        compose.runOnIdle { state = state.copy(missing = state.missing - Permission.BLUETOOTH) }
        tap("Allow")
        compose.runOnIdle { state = state.copy(notificationsRefused = true) }
        compose.onNodeWithText("Allow").assertDoesNotExist()
        tap("Open App info")
        tap("Open settings")
        assertCalled("BLUETOOTH", "NOTIFICATIONS", "app info", "NOTIFICATION_ACCESS")
    }
}
