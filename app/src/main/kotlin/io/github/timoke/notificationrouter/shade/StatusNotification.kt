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
private const val ACTIVE_CHANNEL = "active"

/** A silent notification that opens the app. */
fun statusNotification(context: Context, @StringRes title: Int): Notification.Builder = builder(
    context,
    title,
    NotificationChannel(CHANNEL, context.getString(R.string.status_channel), NotificationManager.IMPORTANCE_LOW)
)

/** Just as silent, but important enough for an icon in the status bar. */
fun activeNotification(context: Context): Notification.Builder = builder(
    context,
    R.string.headline_active,
    NotificationChannel(
        ACTIVE_CHANNEL,
        context.getString(R.string.active_channel),
        NotificationManager.IMPORTANCE_DEFAULT
    ).apply {
        setSound(null, null)
        enableVibration(false)
    }
)
    // Otherwise Android can wait ten seconds before it shows the notification of a service.
    .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)

private fun builder(context: Context, @StringRes title: Int, channel: NotificationChannel): Notification.Builder {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    val openApp = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE
    )
    return Notification.Builder(context, channel.id)
        .setSmallIcon(R.drawable.ic_phone_speaker)
        .setContentTitle(context.getString(title))
        .setContentIntent(openApp)
}

fun Notification.Builder.addButton(context: Context, @StringRes text: Int, action: PendingIntent) = addAction(
    Notification.Action.Builder(null as Icon?, context.getString(text), action).build()
)
