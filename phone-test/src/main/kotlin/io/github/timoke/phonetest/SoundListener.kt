package io.github.timoke.phonetest

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Replays the sound of each notification that Android would have played. */
class SoundListener : NotificationListenerService() {
    private val seen = mutableSetOf<String>()

    override fun onListenerConnected() {
        activeNotifications.orEmpty().mapTo(seen) { it.key }
        TestLog.add(this, "Notification access is working")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val isUpdate = !seen.add(sbn.key)
        if (!RoutingService.running) return
        // The routing status notification itself.
        if (sbn.packageName == packageName && sbn.isOngoing) return

        val ranking = Ranking()
        if (!rankingMap.getRanking(sbn.key, ranking)) return
        val skip = skipReason(sbn.notification, ranking, isUpdate)
        if (skip != null) {
            TestLog.add(this, "Skipped ${sbn.packageName}: $skip")
            return
        }
        SpeakerPlayer.play(this, ranking.channel.sound, sbn.packageName)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen.remove(sbn.key)
    }

    private fun skipReason(notification: Notification, ranking: Ranking, isUpdate: Boolean): String? {
        val flags = notification.flags
        val isSummary = flags and Notification.FLAG_GROUP_SUMMARY != 0
        return when {
            ranking.importance < NotificationManager.IMPORTANCE_DEFAULT -> "silent notification"
            ranking.channel?.sound == null -> "no sound set"
            !ranking.matchesInterruptionFilter() -> "Do Not Disturb"
            isUpdate && flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 -> "update that alerts only once"
            notification.group != null && isSummary &&
                notification.groupAlertBehavior == Notification.GROUP_ALERT_CHILDREN -> "group summary"
            notification.group != null && !isSummary &&
                notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY -> "silent group member"
            else -> null
        }
    }
}
