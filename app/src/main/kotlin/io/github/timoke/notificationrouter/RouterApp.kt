package io.github.timoke.notificationrouter

import android.app.Application
import io.github.timoke.notificationrouter.devices.LinkedDevices
import io.github.timoke.notificationrouter.routing.RoutingControl

class RouterApp : Application() {
    val linkedDevices by lazy { LinkedDevices(this) }
    val routingControl by lazy { RoutingControl(this, linkedDevices) }

    override fun onCreate() {
        super.onCreate()
        // Here, so routing is right again whatever made Android start the app: a connected device, a reboot, an update
        // or a restart after a crash.
        routingControl.start()
    }
}
