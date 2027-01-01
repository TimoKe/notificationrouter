package io.github.timoke.notificationrouter.routing

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit

fun notificationMuter(context: Context) =
    NotificationMuter(SystemNotificationVolume(context), StoredSavedVolumes(context))

private class SystemNotificationVolume(context: Context) : NotificationVolume {
    private val audio = context.getSystemService(AudioManager::class.java)

    override val output: String
        get() {
            val types = audio.getAudioDevicesForAttributes(NOTIFICATION).map { it.type }
            // When notifications play on the phone speaker and another device at once, the speaker's volume counts.
            return if (types.isEmpty() || AudioDeviceInfo.TYPE_BUILTIN_SPEAKER in types) {
                PHONE_SPEAKER
            } else {
                "type${types.first()}"
            }
        }

    override val isPhone: Boolean
        get() = output == PHONE_SPEAKER

    override val level: Int
        // Android caches the volume for apps, so it can still be that of the previous output. This check is not cached.
        get() = if (audio.isStreamMute(AudioManager.STREAM_NOTIFICATION)) {
            0
        } else {
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
        }

    override fun request(level: Int) {
        val before = this.level
        try {
            audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, level, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb can forbid the change. The caller sees that the level stayed the same.
            Log.w(TAG, "Android refused the volume change", e)
        }
        Log.i(TAG, "Output $output: asked $level, was $before, is ${this.level}")
    }

    private companion object {
        const val TAG = "NotificationVolume"
        val NOTIFICATION: AudioAttributes =
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
    }
}

private class StoredSavedVolumes(context: Context) : SavedVolumes {
    private val prefs = context.getSharedPreferences("routing", Context.MODE_PRIVATE)

    override fun get(output: String): Int? = prefs.getInt(key(output), 0).takeIf { it > 0 }

    override fun set(output: String, level: Int?) {
        // Written at once, because the app may be killed right after muting.
        prefs.edit(commit = true) { if (level == null) remove(key(output)) else putInt(key(output), level) }
    }

    override var phoneLevel: Int?
        get() = prefs.getInt(PHONE_LEVEL, NONE).takeIf { it != NONE }
        set(value) {
            if (value == phoneLevel) return
            prefs.edit(commit = true) { if (value == null) remove(PHONE_LEVEL) else putInt(PHONE_LEVEL, value) }
        }

    // The phone speaker has the name from before there was one per output, so an update finds its saved level.
    private fun key(output: String) = if (output == PHONE_SPEAKER) KEY else "$KEY.$output"

    private companion object {
        const val KEY = "savedNotificationVolume"
        const val PHONE_LEVEL = "phoneLevel"
        const val NONE = -1
    }
}

private const val PHONE_SPEAKER = "speaker"
