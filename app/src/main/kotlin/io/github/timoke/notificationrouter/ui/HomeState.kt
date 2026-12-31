package io.github.timoke.notificationrouter.ui

import io.github.timoke.notificationrouter.devices.BluetoothState
import io.github.timoke.notificationrouter.devices.DeviceKind
import io.github.timoke.notificationrouter.devices.LinkedDevice
import io.github.timoke.notificationrouter.devices.PairedDevice
import io.github.timoke.notificationrouter.routing.RoutingState
import io.github.timoke.notificationrouter.routing.RoutingStatus

enum class Permission { BLUETOOTH, NOTIFICATIONS, NOTIFICATION_ACCESS }

data class DeviceCard(
    val address: String,
    val name: String,
    val kind: DeviceKind,
    val connected: Boolean,
    val playsMusic: Boolean,
    val soundsOnPhone: Boolean
)

/** Something the user has to fix, shown above everything else. */
enum class Warning { NO_BLUETOOTH_PERMISSION, NO_NOTIFICATION_ACCESS, VOLUME_STILL_OFF, MUTE_BLOCKED, BLUETOOTH_OFF }

enum class Headline {
    OFF,
    WAITING_FOR_PERMISSION,
    PAUSED,
    ACTIVE,
    MUTE_BLOCKED,

    /** The music plays on a device that is set to normal. */
    NORMAL,

    /** A device with its sounds on the phone is connected, but the music plays somewhere else. */
    MUSIC_ELSEWHERE,
    READY,
    NO_DEVICES
}

data class HomeState(
    val enabled: Boolean,
    val headline: Headline,
    /** The device that the headline is about. */
    val headlineDevice: DeviceCard?,
    val canPause: Boolean,
    val warnings: List<Warning>,
    val devices: List<DeviceCard>,
    /** Paired, but not linked yet. */
    val otherDevices: List<PairedDevice>
)

fun homeState(
    routing: RoutingState,
    status: RoutingStatus,
    missing: Set<Permission>,
    /** Null as long as it is unknown, for example without the permission. */
    bluetooth: BluetoothState?,
    linked: List<LinkedDevice>,
    volumeIsStuck: Boolean
): HomeState {
    val paired = bluetooth?.paired.orEmpty()
    val devices = linked.map { link ->
        val device = paired.find { it.address == link.address }
        val playsMusic = link.address in routing.musicDevices
        DeviceCard(
            address = link.address,
            name = device?.name ?: link.name ?: link.address,
            kind = device?.kind ?: link.kind,
            connected = playsMusic || device?.connected == true,
            playsMusic = playsMusic,
            soundsOnPhone = link.soundsOnPhone
        )
    }
    val routed = devices.find { it.playsMusic && it.soundsOnPhone }
    val normal = devices.find { it.playsMusic && !it.soundsOnPhone }
    val waiting = devices.find { it.connected && it.soundsOnPhone }
    val blocked = Permission.BLUETOOTH in missing || Permission.NOTIFICATION_ACCESS in missing
    val (headline, device) = when {
        !routing.enabled -> Headline.OFF to null

        blocked -> Headline.WAITING_FOR_PERMISSION to null

        routing.paused -> Headline.PAUSED to routed

        status == RoutingStatus.MUTE_BLOCKED -> Headline.MUTE_BLOCKED to routed

        status == RoutingStatus.ON && routed != null -> Headline.ACTIVE to routed

        // Routing is about to start.
        routed != null -> Headline.READY to null

        normal != null -> Headline.NORMAL to normal

        waiting != null -> Headline.MUSIC_ELSEWHERE to waiting

        devices.isNotEmpty() -> Headline.READY to null

        else -> Headline.NO_DEVICES to null
    }
    return HomeState(
        enabled = routing.enabled,
        headline = headline,
        headlineDevice = device,
        canPause = routing.enabled && !blocked && routed != null,
        warnings = buildList {
            if (Permission.BLUETOOTH in missing) add(Warning.NO_BLUETOOTH_PERMISSION)
            if (Permission.NOTIFICATION_ACCESS in missing) add(Warning.NO_NOTIFICATION_ACCESS)
            if (volumeIsStuck) add(Warning.VOLUME_STILL_OFF)
            if (status == RoutingStatus.MUTE_BLOCKED) add(Warning.MUTE_BLOCKED)
            if (bluetooth?.on == false) add(Warning.BLUETOOTH_OFF)
        },
        devices = devices,
        otherDevices = paired.filter { candidate -> linked.none { it.address == candidate.address } }
    )
}
