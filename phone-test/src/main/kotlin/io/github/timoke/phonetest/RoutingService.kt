package io.github.timoke.phonetest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** While this runs, notification sounds are muted by Android and replayed by [SoundListener]. */
class RoutingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(1, statusNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: Exception) {
            TestLog.add(this, "FAILED to start routing: ${e.javaClass.simpleName}: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            TestLog.add(this, "Routing ON, started by: ${intent?.getStringExtra(REASON) ?: "Android restart"}")
            NotificationVolume.mute(this)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (running) {
            // Still in the foreground here, so the volume change is allowed.
            NotificationVolume.restore(this)
            running = false
            TestLog.add(this, "Routing OFF")
        }
        super.onDestroy()
    }

    private fun statusNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Routing status", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Notification sounds go to the phone")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "status"
        private const val REASON = "reason"

        @Volatile
        var running = false
            private set

        fun start(context: Context, reason: String) {
            try {
                context.startForegroundService(
                    Intent(context, RoutingService::class.java).putExtra(REASON, reason),
                )
            } catch (e: Exception) {
                TestLog.add(context, "FAILED to start routing from $reason: ${e.javaClass.simpleName}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RoutingService::class.java))
        }
    }
}
