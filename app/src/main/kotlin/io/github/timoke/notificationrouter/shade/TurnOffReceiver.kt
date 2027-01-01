package io.github.timoke.notificationrouter.shade

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.timoke.notificationrouter.routing.routingControl

/** The "Turn off" button on routing's notification. */
class TurnOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.routingControl.setEnabled(false)

    companion object {
        fun button(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TurnOffReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
    }
}
