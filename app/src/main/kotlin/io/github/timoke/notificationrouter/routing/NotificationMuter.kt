package io.github.timoke.notificationrouter.routing

/** The phone's notification volume. */
interface NotificationVolume {
    val level: Int

    /** Android can ignore the change without an error, so callers read [level] back. */
    fun request(level: Int)
}

/** Remembers the volume to put back. Has to survive a crash and a reboot. */
interface SavedVolume {
    var level: Int?
}

/** Mutes the original notification sounds, and puts the volume back afterwards. */
class NotificationMuter(private val volume: NotificationVolume, private val saved: SavedVolume) {
    /**
     * Whether routing hides sounds that the user would otherwise hear.
     * Not the case when notifications were already at 0 before, or when the user raised the volume during routing.
     */
    val hidesSounds: Boolean
        get() = volume.level == 0 && (saved.level ?: 0) > 0

    /** Returns whether the original sounds are muted now. */
    fun mute(): Boolean {
        val current = volume.level
        // At 0 with a saved level, an earlier run never got to restore it. That saved level is still the real one.
        if (current != 0 || saved.level == null) saved.level = current
        volume.request(0)
        val muted = volume.level == 0
        // The volume never changed, so there is nothing to put back later.
        if (!muted) saved.level = null
        return muted
    }

    /** Returns whether nothing is left to restore. */
    fun restore(): Boolean {
        val target = saved.level ?: return true
        // Anything but 0 means the user changed the volume in the meantime, and that choice wins.
        if (volume.level == 0) volume.request(target)
        val restored = volume.level != 0 || target == 0
        if (restored) saved.level = null
        return restored
    }
}
