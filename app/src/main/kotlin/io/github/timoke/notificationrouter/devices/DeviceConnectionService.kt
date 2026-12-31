package io.github.timoke.notificationrouter.devices

import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.util.Log
import io.github.timoke.notificationrouter.routing.routingControl

/**
 * Android starts this when a linked device connects, also when the app is not running, and keeps it until the device
 * disconnects. In the meantime [io.github.timoke.notificationrouter.routing.RoutingControl] follows the music.
 */
class DeviceConnectionService : CompanionDeviceService() {
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        Log.i("DeviceConnection", "Linked device event ${event.event}")
        routingControl.update()
    }
}
