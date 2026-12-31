package io.github.timoke.notificationrouter.shade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.annotation.StringRes
import io.github.timoke.notificationrouter.MainActivity
import io.github.timoke.notificationrouter.R

private const val CHANNEL = "status"
private const val PAUSED_NOTIFICATION_ID = 3

/** A silent notification that opens the app. */
fun statusNotification(context: Context, @StringRes title: Int): Notification.Builder {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.status_channel), NotificationManager.IMPORTANCE_LOW)
    )
    val openApp = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE
    )
    return Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_phone_speaker)
        .setContentTitle(context.getString(title))
        .setContentIntent(openApp)
}

fun Notification.Builder.addButton(context: Context, @StringRes text: Int, action: PendingIntent) = addAction(
    Notification.Action.Builder(null as Icon?, context.getString(text), action).build()
)

/** Routing's own notification is gone during a pause, so this one offers to resume. */
fun showPaused(context: Context, paused: Boolean) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!paused) return manager.cancel(PAUSED_NOTIFICATION_ID)
    manager.notify(
        PAUSED_NOTIFICATION_ID,
        statusNotification(context, R.string.headline_paused)
            .setContentText(context.getString(R.string.headline_paused_text))
            .addButton(context, R.string.resume, PauseReceiver.resume(context))
            .build()
    )
}
