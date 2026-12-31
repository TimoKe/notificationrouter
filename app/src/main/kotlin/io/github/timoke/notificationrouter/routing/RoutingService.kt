package io.github.timoke.notificationrouter.routing

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import io.github.timoke.notificationrouter.MainActivity
import io.github.timoke.notificationrouter.R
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
            enterForeground(status.value)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // Can happen when Android restarts the service after a crash. The saved volume stays for a later restore.
            Log.e(TAG, "Android does not allow the restart from the background", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RESTORE && status.value == RoutingStatus.OFF) {
            muter.restore()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // A restore that arrives while routing is on is outdated, and muting again is harmless.
        // Without an intent, Android restarted the service after a crash, and routing continues.
        mutableStatus.value = if (muter.mute()) RoutingStatus.ON else RoutingStatus.MUTE_BLOCKED
        enterForeground(status.value)
        return START_STICKY
    }

    override fun onDestroy() {
        // Still in the foreground here, so Android accepts the change.
        muter.restore()
        mutableStatus.value = RoutingStatus.OFF
        super.onDestroy()
    }

    private fun enterForeground(status: RoutingStatus) = startForeground(
        NOTIFICATION_ID,
        statusNotification(status),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
    )

    private fun statusNotification(status: RoutingStatus): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.status_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val text = when (status) {
            RoutingStatus.MUTE_BLOCKED -> R.string.status_mute_blocked
            RoutingStatus.ON, RoutingStatus.OFF -> R.string.status_on
        }
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_phone_speaker)
            .setContentTitle(getString(text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "RoutingService"
        private const val CHANNEL = "status"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_RESTORE = "restore"

        private val mutableStatus = MutableStateFlow(RoutingStatus.OFF)
        val status: StateFlow<RoutingStatus> = mutableStatus.asStateFlow()

        fun start(context: Context) = launch(context, Intent(context, RoutingService::class.java))

        fun stop(context: Context) {
            context.stopService(Intent(context, RoutingService::class.java))
        }

        /**
         * Puts the volume back when routing ended before it could, for example by a forced stop.
         * Only works while the app is visible, because no service is involved.
         */
        fun restoreWhileVisible(context: Context) {
            if (status.value == RoutingStatus.OFF) notificationMuter(context).restore()
        }

        /** Does the same from the background, where Android only accepts the change from a foreground service. */
        fun restoreFromBackground(context: Context) {
            if (status.value != RoutingStatus.OFF || !hasSavedVolume(context)) return
            launch(context, Intent(context, RoutingService::class.java).setAction(ACTION_RESTORE))
        }

        private fun launch(context: Context, intent: Intent) {
            // Once started, a service that cannot enter the foreground crashes the app.
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Not started, the Bluetooth permission is missing")
                return
            }
            try {
                context.startForegroundService(intent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.e(TAG, "Android does not allow starting from the background", e)
            }
        }
    }
}
