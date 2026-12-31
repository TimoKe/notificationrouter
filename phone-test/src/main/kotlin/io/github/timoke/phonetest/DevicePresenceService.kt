package io.github.timoke.phonetest

import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent

/** Android binds this when a linked device connects, also when the app is not running. */
class DevicePresenceService : CompanionDeviceService() {
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        when (event.event) {
            DevicePresenceEvent.EVENT_BT_CONNECTED -> RoutingService.start(this, "device connected")
            DevicePresenceEvent.EVENT_BT_DISCONNECTED -> {
                TestLog.add(this, "Linked device disconnected")
                RoutingService.stop(this)
            }
            else -> TestLog.add(this, "Other device event: ${event.event}")
        }
    }
}
