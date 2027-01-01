package io.github.timoke.notificationrouter.routing

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit

fun notificationMuter(context: Context) = NotificationMuter(SystemNotificationVolume(context), StoredMute(context))

private class SystemNotificationVolume(context: Context) : NotificationVolume {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override val isMuted: Boolean
        get() = audio.isStreamMute(AudioManager.STREAM_NOTIFICATION)

    override val isZeroOnPhone: Boolean
        get() = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0 &&
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER in outputs()

    override val isSilencedByMode: Boolean
        get() = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    override fun requestMuted(muted: Boolean) {
        val direction = if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        try {
            audio.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, direction, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb can forbid the change. The caller sees that nothing changed.
            Log.w(TAG, "Android refused the volume change", e)
        }
        val level = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
        Log.i(TAG, "Asked muted=$muted, is muted=$isMuted at level $level on ${outputs()}")
    }

    private fun outputs(): List<Int> = audio.getAudioDevicesForAttributes(NOTIFICATION).map { it.type }

    private companion object {
        const val TAG = "NotificationVolume"
        val NOTIFICATION: AudioAttributes =
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
    }
}

private class StoredMute(context: Context) : SavedMute {
    private val prefs = context.getSharedPreferences("routing", Context.MODE_PRIVATE)

    override var mutedByRouting: Boolean
        get() = prefs.getBoolean(KEY, false)
        // Written at once, because the app may be killed right after muting.
        set(value) = prefs.edit(commit = true) { putBoolean(KEY, value) }

    private companion object {
        const val KEY = "mutedByRouting"
    }
}
