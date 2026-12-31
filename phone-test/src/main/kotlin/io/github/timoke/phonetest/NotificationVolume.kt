package io.github.timoke.phonetest

import android.content.Context
import android.media.AudioManager

/** Sets the notification volume to 0 so Android skips the original sounds, and puts it back. */
object NotificationVolume {
    fun mute(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        // A saved value means an earlier run never restored it. The current 0 is then not the real volume.
        if (Prefs.savedVolume(context) == null) {
            Prefs.setSavedVolume(context, audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION))
        }
        set(context, audio, 0, "Mute")
    }

    fun restore(context: Context) {
        val saved = Prefs.savedVolume(context) ?: return
        val audio = context.getSystemService(AudioManager::class.java)
        if (set(context, audio, saved, "Restore")) Prefs.setSavedVolume(context, null)
    }

    private fun set(context: Context, audio: AudioManager, target: Int, action: String): Boolean {
        val before = describe(audio)
        try {
            audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, target, 0)
        } catch (e: SecurityException) {
            TestLog.add(context, "FAILED $action: Android wants Do Not Disturb access (button 3)")
            return false
        }
        // Android 17 ignores a blocked volume change without an error, so read it back.
        val worked = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == target
        TestLog.add(context, "${if (worked) "" else "FAILED "}$action: $before -> ${describe(audio)}")
        return worked
    }

    private fun describe(audio: AudioManager): String {
        val notification = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
        val ring = audio.getStreamVolume(AudioManager.STREAM_RING)
        return "notification $notification, ring $ring, ringer mode ${audio.ringerMode}"
    }
}
