package io.github.timoke.notificationrouter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.timoke.notificationrouter.routing.routingControl

/** Lets the emulator test pretend that a Bluetooth device gets the music, or no longer gets it. */
class SimulateMusicReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.routingControl.simulatedMusicDevice = intent.getStringExtra("address")
    }
}
