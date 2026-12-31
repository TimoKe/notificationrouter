package io.github.timoke.notificationrouter.ui

import io.github.timoke.notificationrouter.Permission
import io.github.timoke.notificationrouter.devices.BluetoothState
import io.github.timoke.notificationrouter.devices.DeviceKind
import io.github.timoke.notificationrouter.devices.LinkedDevice
import io.github.timoke.notificationrouter.devices.PairedDevice
import io.github.timoke.notificationrouter.routing.RoutingState
import io.github.timoke.notificationrouter.routing.RoutingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStateTest {
    private val speaker = PairedDevice("AA", "Speaker", DeviceKind.SPEAKER, connected = true)
    private val earbuds = PairedDevice("BB", "Earbuds", DeviceKind.HEADPHONES, connected = false)

    private fun link(device: PairedDevice, soundsOnPhone: Boolean = true) =
        LinkedDevice(device.address, device.name, device.kind, soundsOnPhone)

    private fun state(
        musicOn: Set<String> = setOf(speaker.address),
        enabled: Boolean = true,
        paused: Boolean = false,
        status: RoutingStatus = RoutingStatus.ON,
        missing: Set<Permission> = emptySet(),
        bluetooth: BluetoothState? = BluetoothState(on = true, listOf(speaker, earbuds)),
        linked: List<LinkedDevice> = listOf(link(speaker)),
        volumeIsStuck: Boolean = false
    ) = homeState(RoutingState(enabled, paused, musicOn), status, missing, bluetooth, linked, volumeIsStuck)

    @Test
    fun `names the device that keeps the music`() {
        val state = state()
        assertEquals(Headline.ACTIVE, state.headline)
        assertEquals("Speaker", state.headlineDevice?.name)
        assertEquals(true, state.canPause)
        assertEquals(emptyList<Warning>(), state.warnings)
    }

    @Test
    fun `explains why sounds play as normal`() {
        val off = RoutingStatus.OFF
        assertEquals(Headline.NORMAL, state(status = off, linked = listOf(link(speaker, false))).headline)
        assertEquals(Headline.MUSIC_ELSEWHERE, state(status = off, musicOn = setOf("")).headline)
        assertEquals(Headline.READY, state(status = off, musicOn = setOf(""), linked = listOf(link(earbuds))).headline)
        assertEquals(Headline.NO_DEVICES, state(status = off, linked = emptyList()).headline)
        assertEquals(Headline.OFF, state(status = off, enabled = false).headline)
    }

    @Test
    fun `can resume after a pause`() {
        val state = state(status = RoutingStatus.OFF, paused = true)
        assertEquals(Headline.PAUSED, state.headline)
        assertEquals(true, state.canPause)
    }

    @Test
    fun `a missing permission stops routing and is a warning`() {
        val state = state(status = RoutingStatus.OFF, missing = setOf(Permission.NOTIFICATION_ACCESS))
        assertEquals(Headline.WAITING_FOR_PERMISSION, state.headline)
        assertEquals(listOf(Warning.NO_NOTIFICATION_ACCESS), state.warnings)
        assertEquals(false, state.canPause)
    }

    @Test
    fun `works without permission to show notifications`() {
        assertEquals(Headline.ACTIVE, state(missing = setOf(Permission.NOTIFICATIONS)).headline)
    }

    @Test
    fun `shows in the app what a notification would have said`() {
        val blocked = state(status = RoutingStatus.MUTE_BLOCKED)
        assertEquals(Headline.MUTE_BLOCKED, blocked.headline)
        assertEquals(listOf(Warning.MUTE_BLOCKED), blocked.warnings)
        assertEquals(listOf(Warning.VOLUME_STILL_OFF), state(volumeIsStuck = true).warnings)
    }

    @Test
    fun `keeps the names of devices while Bluetooth is off`() {
        val state = state(
            musicOn = setOf(""),
            status = RoutingStatus.OFF,
            bluetooth = BluetoothState(on = false, emptyList())
        )
        assertEquals(listOf(Warning.BLUETOOTH_OFF), state.warnings)
        assertEquals("Speaker", state.devices.single().name)
        assertEquals(false, state.devices.single().connected)
    }

    @Test
    fun `offers only devices that are not added yet`() {
        assertEquals(listOf(earbuds), state().otherDevices)
    }

    @Test
    fun `setup asks one thing at a time and accepts a no to notifications`() {
        val all = Permission.entries.toSet()
        assertEquals(Permission.BLUETOOTH, SetupState(all, notificationsRefused = false).next)
        assertEquals(Permission.NOTIFICATIONS, SetupState(all - Permission.BLUETOOTH, false).next)
        assertEquals(Permission.NOTIFICATION_ACCESS, SetupState(all - Permission.BLUETOOTH, true).next)
        assertNull(SetupState(setOf(Permission.NOTIFICATIONS), true).next)
    }
}
