package io.github.timoke.notificationrouter.shade

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.timoke.notificationrouter.routing.routingControl

/** The Pause and Resume buttons on the app's notifications. */
class PauseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PAUSE -> context.routingControl.setPaused(true)
            RESUME -> context.routingControl.setPaused(false)
        }
    }

    companion object {
        private const val PAUSE = "pause"
        private const val RESUME = "resume"

        fun pause(context: Context): PendingIntent = button(context, PAUSE)

        fun resume(context: Context): PendingIntent = button(context, RESUME)

        private fun button(context: Context, action: String) = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PauseReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE
        )
    }
}
