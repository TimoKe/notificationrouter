package io.github.timoke.notificationrouter.alert

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** What makes a sound as loud as the slider says. A player can only lower the volume, so the rest is a boost. */
data class Loudness(val playerVolume: Float, val boostMillibels: Int)

/** Android adds [phoneVolumeDb] to everything we play. Taking it off again leaves only the slider. */
fun loudnessFor(percent: Int, phoneVolumeDb: Float): Loudness {
    val wanted = gainFor(percent)
    if (wanted == 0f) return Loudness(0f, 0)
    val difference = 20 * log10(wanted) - phoneVolumeDb.coerceIn(LOWEST_DB, 0f)
    return if (difference > 0) {
        Loudness(1f, (difference * 100).roundToInt())
    } else {
        Loudness(10f.pow(difference / 20), 0)
    }
}

/** Squared, because half the amplitude still sounds much louder than half. */
fun gainFor(percent: Int): Float {
    val part = percent.coerceIn(0, 100) / 100f
    return part * part
}

/** Android reports a muted volume as hundreds of dB below 0, and no boost makes that audible. */
private const val LOWEST_DB = -60f
