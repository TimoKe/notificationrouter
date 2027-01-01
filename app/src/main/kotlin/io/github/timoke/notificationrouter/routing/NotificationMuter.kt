package io.github.timoke.notificationrouter.routing

/**
 * The phone's notification volume. Android keeps a separate one for each output, such as the phone speaker and a
 * Bluetooth device, and only lets an app read and change that of the output where notifications play right now.
 */
interface NotificationVolume {
    val output: String
    val level: Int

    /** Android can ignore the change without an error, so callers read [level] back. */
    fun request(level: Int)
}

/** Remembers the volume to put back on each output. Has to survive a crash and a reboot. */
interface SavedVolumes {
    operator fun get(output: String): Int?
    operator fun set(output: String, level: Int?)
}

/** Mutes the original notification sounds, and puts the volume back afterwards. */
class NotificationMuter(private val volume: NotificationVolume, private val saved: SavedVolumes) {
    /**
     * Whether routing hides sounds that the user would otherwise hear.
     * Not the case when notifications were already at 0 before, or when the user raised the volume during routing.
     */
    val hidesSounds: Boolean
        get() = volume.level == 0 && (saved[volume.output] ?: 0) > 0

    /** Whether routing muted the current output, or found it at 0, and has not put it back yet. */
    val needsRestore: Boolean
        get() = saved[volume.output] != null

    /** Returns whether the original sounds are muted now. */
    fun mute(): Boolean {
        val output = volume.output
        val current = volume.level
        // At 0 with a saved level, an earlier run never got to restore it. That saved level is still the real one.
        if (current != 0 || saved[output] == null) saved[output] = current
        volume.request(0)
        // When it is not muted, the saved level stays. Restoring then leaves the volume alone, but if Android was only
        // late, this is the last chance to know the original.
        return volume.level == 0
    }

    /** Notifications can move to another output during routing. One that is muted already belongs to the user. */
    fun muteNewOutput() {
        if (!needsRestore) mute()
    }

    /** Returns whether nothing is left to restore on the current output. The others wait until notifications move. */
    fun restore(): Boolean {
        val output = volume.output
        val target = saved[output] ?: return true
        // Anything but 0 means the user changed the volume in the meantime, and that choice wins.
        if (volume.level == 0) volume.request(target)
        val restored = volume.level != 0 || target == 0
        if (restored) saved[output] = null
        return restored
    }
}
