package io.github.timoke.notificationrouter.alert

/**
 * Decides which sound plays next, so sounds do not cut each other off and a burst of messages stays short.
 *
 * Times are in milliseconds, from any clock that only moves forward.
 */
class SoundQueue<T : Any> {
    private val waiting = ArrayDeque<T>()
    private var current: T? = null
    private var startedAt = 0L

    /** Returns the sound to start now, or null when it has to wait or is dropped. */
    fun add(sound: T, now: Long): T? {
        if (current == null) return start(sound, now)
        // Some apps post a message and its group summary together, and Android lets that sound like one alert.
        val sameMoment = sound == current && now - startedAt < SAME_MOMENT
        if (!sameMoment && sound !in waiting && waiting.size < MAX_WAITING) waiting += sound
        return null
    }

    /** Call when the current sound has ended. Returns the sound to start now, if any. */
    fun next(now: Long): T? {
        current = null
        return waiting.removeFirstOrNull()?.let { start(it, now) }
    }

    fun clear() {
        waiting.clear()
        current = null
    }

    private fun start(sound: T, now: Long): T {
        current = sound
        startedAt = now
        return sound
    }

    private companion object {
        const val MAX_WAITING = 2
        const val SAME_MOMENT = 1000L
    }
}
