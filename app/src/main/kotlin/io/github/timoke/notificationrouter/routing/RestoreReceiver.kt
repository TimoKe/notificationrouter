package io.github.timoke.notificationrouter.routing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** A reboot or an app update ends routing without a chance to restore the volume, so do it afterwards. */
class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> RoutingService.restoreFromBackground(
                context
            )
        }
    }
}
