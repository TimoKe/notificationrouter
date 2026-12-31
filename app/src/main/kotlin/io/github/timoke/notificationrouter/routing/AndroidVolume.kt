package io.github.timoke.notificationrouter.routing

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit

fun notificationMuter(context: Context) =
    NotificationMuter(SystemNotificationVolume(context), StoredSavedVolume(context))

fun hasSavedVolume(context: Context): Boolean = StoredSavedVolume(context).level != null

private class SystemNotificationVolume(context: Context) : NotificationVolume {
    private val audio = context.getSystemService(AudioManager::class.java)

    override val level: Int
        get() = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)

    override fun request(level: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, level, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb can forbid the change. The caller sees that the level stayed the same.
            Log.w("NotificationVolume", "Android refused the volume change", e)
        }
    }
}

private class StoredSavedVolume(context: Context) : SavedVolume {
    private val prefs = context.getSharedPreferences("routing", Context.MODE_PRIVATE)

    override var level: Int?
        get() = prefs.getInt(KEY, NONE).takeIf { it != NONE }
        set(value) {
            // Written at once, because the app may be killed right after muting.
            prefs.edit(commit = true) { if (value == null) remove(KEY) else putInt(KEY, value) }
        }

    private companion object {
        const val KEY = "savedNotificationVolume"
        const val NONE = -1
    }
}
