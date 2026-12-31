package io.github.timoke.phonetest

import android.content.Context

object Prefs {
    private const val SAVED_VOLUME = "savedVolume"
    private const val USAGE = "usage"

    private fun prefs(context: Context) = context.getSharedPreferences("test", Context.MODE_PRIVATE)

    fun usage(context: Context): String =
        prefs(context).getString(USAGE, null) ?: SpeakerPlayer.usages.keys.first()

    fun setUsage(context: Context, value: String) = prefs(context).edit().putString(USAGE, value).apply()

    /** The volume to put back, or null when the notification volume is untouched. */
    fun savedVolume(context: Context): Int? =
        prefs(context).getInt(SAVED_VOLUME, -1).takeIf { it >= 0 }

    /** Written synchronously, because it has to survive a crash right after it. */
    fun setSavedVolume(context: Context, value: Int?) {
        prefs(context).edit().apply {
            if (value == null) remove(SAVED_VOLUME) else putInt(SAVED_VOLUME, value)
        }.commit()
    }
}
