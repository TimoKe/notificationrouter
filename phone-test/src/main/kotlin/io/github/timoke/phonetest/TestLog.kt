package io.github.timoke.phonetest

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Log on the screen and in a file, so results survive the app being closed. Never holds message text. */
object TestLog {
    private const val MAX_CHARS = 60_000
    private val main = Handler(Looper.getMainLooper())

    var onChange: (() -> Unit)? = null

    @Synchronized
    fun add(context: Context, line: String) {
        Log.i("PhoneTest", line)
        val file = file(context)
        val time = LocalTime.now().truncatedTo(ChronoUnit.SECONDS)
        file.writeText((read(context) + "$time  $line\n").takeLast(MAX_CHARS))
        main.post { onChange?.invoke() }
    }

    @Synchronized
    fun read(context: Context): String = file(context).let { if (it.exists()) it.readText() else "" }

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
        main.post { onChange?.invoke() }
    }

    private fun file(context: Context) = File(context.filesDir, "log.txt")
}
