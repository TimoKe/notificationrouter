package io.github.timoke.notificationrouter.alert

/** Squared, because half the amplitude still sounds much louder than half. */
fun gainFor(percent: Int): Float {
    val part = percent.coerceIn(0, 100) / 100f
    return part * part
}
