package io.github.timoke.notificationrouter.routing

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import io.github.timoke.notificationrouter.R
import io.github.timoke.notificationrouter.alert.AlertListener
import io.github.timoke.notificationrouter.shade.TurnOffReceiver
import io.github.timoke.notificationrouter.shade.activeNotification
import io.github.timoke.notificationrouter.shade.addButton
import io.github.timoke.notificationrouter.shade.statusNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the original notification sounds muted for as long as it runs.
 *
 * It has to be a foreground service, because Android 17 ignores volume changes from the background.
 */
class RoutingService : Service() {
    private val muter by lazy { notificationMuter(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            // Android demands this for every start, also when the service is already running.
            enterForeground(statusNotification(this, R.string.status_adjusting))
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // Can happen when Android restarts the service after a crash. Notifications stay muted until a later restore.
            Log.e(TAG, "Android does not allow the restart from the background", e)
            stopSelf()
            return START_NOT_STICKY
        } catch (e: SecurityException) {
            // The Bluetooth permission was revoked, which kills the app, and then Android restarted the service.
            Log.e(TAG, "Android does not allow the restart without the Bluetooth permission", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RESTORE && status.value == RoutingStatus.OFF) {
            // Restores in onDestroy.
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!AlertListener.hasAccess(this)) {
            // Muting without replaying would make the user miss notifications.
            Log.w(TAG, "Not routing, notification access is missing")
            stopSelf()
            return START_NOT_STICKY
        }
        // A restore that arrives while routing is on is outdated, and muting again is harmless.
        // Without an intent, Android restarted the service after a crash, and routing continues.
        mutableStatus.value = if (muter.mute()) RoutingStatus.ON else RoutingStatus.MUTE_BLOCKED
        Log.i(TAG, "Started, status ${status.value}")
        val notification = if (status.value == RoutingStatus.ON) {
            activeNotification(this)
        } else {
            statusNotification(this, R.string.status_mute_blocked)
        }
        enterForeground(notification.addButton(this, R.string.turn_off, TurnOffReceiver.button(this)))
        // The music may have moved while the app was not running.
        if (intent == null) routingControl.update()
        return START_STICKY
    }

    override fun onDestroy() {
        // Still in the foreground here, so Android accepts the change.
        val restored = restoreNow(this)
        Log.i(TAG, "Stopped, volume restored: $restored")
        if (!restored) askToOpenApp(this)
        mutableStatus.value = RoutingStatus.OFF
        super.onDestroy()
    }

    private fun enterForeground(notification: Notification.Builder) = startForeground(
        NOTIFICATION_ID,
        notification.setOngoing(true).build(),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
    )

    companion object {
        private const val TAG = "RoutingService"
        private const val NOTIFICATION_ID = 1
        private const val RESTORE_NOTIFICATION_ID = 2
        private const val ACTION_RESTORE = "restore"

        private val mutableStatus = MutableStateFlow(RoutingStatus.OFF)
        val status: StateFlow<RoutingStatus> = mutableStatus.asStateFlow()

        fun start(context: Context) {
            launch(context, Intent(context, RoutingService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RoutingService::class.java))
        }

        fun muteUnlessDoneBefore(context: Context) {
            if (status.value == RoutingStatus.ON) notificationMuter(context).muteUnlessDoneBefore()
        }

        /** Call when something else than the user may have unmuted notifications. */
        fun muteAgain(context: Context) {
            if (status.value == RoutingStatus.ON) notificationMuter(context).mute()
        }

        /**
         * Puts the volume back when routing ended before it could, for example by a forced stop.
         * Only works while the app is visible, because no service is involved.
         * Returns false when the volume is still muted without a reason.
         */
        fun restoreWhileVisible(context: Context): Boolean = status.value != RoutingStatus.OFF || restoreNow(context)

        /** Does the same from the background, where Android only accepts the change from a foreground service. */
        fun restoreFromBackground(context: Context) {
            if (status.value != RoutingStatus.OFF || !notificationMuter(context).needsRestore) return
            val restore = Intent(context, RoutingService::class.java).setAction(ACTION_RESTORE)
            if (!launch(context, restore)) askToOpenApp(context)
        }

        private fun restoreNow(context: Context): Boolean {
            val restored = notificationMuter(context).restore()
            // The request to open the app is outdated once the volume is back.
            if (restored) {
                context.getSystemService(NotificationManager::class.java).cancel(RESTORE_NOTIFICATION_ID)
            }
            return restored
        }

        /** Returns false when the service could not be started. */
        private fun launch(context: Context, intent: Intent): Boolean {
            // Once started, a service that cannot enter the foreground crashes the app.
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Not started, the Bluetooth permission is missing")
                return false
            }
            return try {
                context.startForegroundService(intent)
                true
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.e(TAG, "Android does not allow starting from the background", e)
                false
            }
        }

        /** The phone would stay muted without anyone noticing. Opening the app restores the volume. */
        private fun askToOpenApp(context: Context) {
            context.getSystemService(NotificationManager::class.java).notify(
                RESTORE_NOTIFICATION_ID,
                statusNotification(context, R.string.status_restore_failed).setAutoCancel(true).build()
            )
        }
    }
}
