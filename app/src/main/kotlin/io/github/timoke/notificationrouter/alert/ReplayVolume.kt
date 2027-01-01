package io.github.timoke.notificationrouter.alert

import android.content.Context
import androidx.core.content.edit

/** How loud the replayed sounds are on the phone speaker, whatever the phone's own volumes are. */
class ReplayVolume(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var percent: Int
        get() = prefs.getInt(KEY, DEFAULT)
        set(value) = prefs.edit { putInt(KEY, value.coerceIn(0, 100)) }

    private companion object {
        const val KEY = "replayLoudness"
        const val DEFAULT = 50
    }
}
