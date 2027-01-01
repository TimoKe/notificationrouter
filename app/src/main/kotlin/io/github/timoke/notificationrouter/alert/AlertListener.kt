package io.github.timoke.notificationrouter.alert

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import io.github.timoke.notificationrouter.routing.RoutingService
import io.github.timoke.notificationrouter.routing.RoutingStatus
import io.github.timoke.notificationrouter.routing.notificationMuter
import io.github.timoke.notificationrouter.routing.routingControl

/** Replays the sound of each notification that would have been heard without routing. */
class AlertListener : NotificationListenerService() {
    private val seen = mutableSetOf<String>()
    private val player by lazy { AlertPlayer(this) { RoutingService.status.value == RoutingStatus.ON } }

    override fun onListenerConnected() {
        seen.clear()
        activeNotifications.orEmpty().mapTo(seen) { it.key }
        // The user may have just granted the access that routing was waiting for.
        routingControl.update()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val isUpdate = !seen.add(sbn.key)
        if (RoutingService.status.value != RoutingStatus.ON) return
        val ranking = Ranking()
        if (!rankingMap.getRanking(sbn.key, ranking)) return

        val decision = decideAlert(factsAbout(sbn.notification, ranking, isUpdate))
        // Never log what a notification says, or which app it comes from.
        Log.i(TAG, "Decision: $decision")
        if (decision == AlertDecision.Play) player.play(ranking.channel.sound)
        // Too late for this one, but the next one is replayed if routing missed that notifications moved.
        if (decision == AlertDecision.Skip(SkipReason.NOT_MUTED)) RoutingService.muteNewOutput(this)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen -= sbn.key
    }

    override fun onListenerDisconnected() {
        // Without access nothing replays the sounds, so the originals have to be heard again.
        if (!hasAccess(this)) RoutingService.stop(this)
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }

    private fun factsAbout(notification: Notification, ranking: Ranking, isUpdate: Boolean) = PostedAlert(
        hasSound = ranking.channel?.sound != null,
        isSilent = ranking.importance < NotificationManager.IMPORTANCE_DEFAULT,
        allowedByDoNotDisturb = ranking.matchesInterruptionFilter(),
        isUpdate = isUpdate,
        alertsOnlyOnce = notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0,
        group = groupRoleOf(notification),
        phoneIsSilent = getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL,
        mutedByRouting = notificationMuter(this).hidesSounds
    )

    private fun groupRoleOf(notification: Notification) = groupRole(
        inGroup = notification.group != null,
        isSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        alerting = when (notification.groupAlertBehavior) {
            Notification.GROUP_ALERT_SUMMARY -> GroupAlerting.SUMMARY
            Notification.GROUP_ALERT_CHILDREN -> GroupAlerting.CHILDREN
            else -> GroupAlerting.ALL
        }
    )

    companion object {
        private const val TAG = "AlertListener"

        /** Whether the user allowed this app to see notifications. */
        fun hasAccess(context: Context): Boolean = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context, AlertListener::class.java))
    }
}
