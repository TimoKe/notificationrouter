package io.github.timoke.notificationrouter.routing

/**
 * The phone's notification volume. Android keeps a separate one for each output, such as the phone speaker and a
 * Bluetooth device, and only lets an app read and change that of the output where notifications play right now.
 */
interface NotificationVolume {
    val output: String
    val level: Int

    /** The phone speaker, where the sounds are replayed. */
    val isPhone: Boolean

    /** Android can ignore the change without an error, so callers read [level] back. */
    fun request(level: Int)
}

/** Remembers the volume to put back on each output. Has to survive a crash and a reboot. */
interface SavedVolumes {
    operator fun get(output: String): Int?
    operator fun set(output: String, level: Int?)

    /** What the user chose for the phone speaker, as far as the app has seen it. */
    var phoneLevel: Int?
}

/** Mutes the original notification sounds, and puts the volume back afterwards. */
class NotificationMuter(private val volume: NotificationVolume, private val saved: SavedVolumes) {
    /**
     * Whether routing hides sounds that the user would otherwise hear.
     * Not the case when notifications were already at 0 before, or when the user raised the volume during routing.
     * Sounds are replayed on the phone, so a Bluetooth device that was at 0 only counts when the phone was as well.
     */
    val hidesSounds: Boolean
        get() = volume.level == 0 &&
            ((saved[volume.output] ?: 0) > 0 || (!volume.isPhone && saved.phoneLevel != 0))

    /** Whether routing muted the current output and has not put it back yet. */
    val needsRestore: Boolean
        get() = saved[volume.output] != null

    /** Call when the audio changes, because the volume of the phone cannot be read while it plays elsewhere. */
    fun notePhoneLevel() {
        if (volume.isPhone && !needsRestore) saved.phoneLevel = volume.level
    }

    /**
     * Returns whether the original sounds are muted now.
     *
     * Only writes a 0 right after reading another level. While the audio switches, Android can report the level of one
     * output and change that of another, so writing 0 over a 0 could mute an output of which the level is not saved.
     */
    fun mute(): Boolean {
        val output = volume.output
        notePhoneLevel()
        val current = volume.level
        if (current == 0) return true
        saved[output] = current
        volume.request(0)
        // Notifications moved in between, so this may have muted an output of which nobody read the level. The level of
        // the other one is the best guess, and much better than staying at 0.
        val now = volume.output
        if (now != output && volume.level == 0 && saved[now] == null) saved[now] = current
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
        // When notifications moved in between, that level can be of another output. Try again later.
        val restored = volume.level != 0 && volume.output == output
        if (restored) saved[output] = null
        return restored
    }
}
