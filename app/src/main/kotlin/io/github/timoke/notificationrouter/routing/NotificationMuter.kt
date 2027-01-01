package io.github.timoke.notificationrouter.routing

/**
 * The phone's notification volume. Android keeps a level for each output, such as the phone speaker and a Bluetooth
 * device, but muting applies to all of them at once and leaves the levels alone.
 */
interface NotificationVolume {
    /** Also true when the user moves the volume slider to 0, or when the phone is on silent. */
    val isMuted: Boolean

    /** A level of 0 without being muted, which a reboot can leave behind. */
    val isZeroOnPhone: Boolean

    /** The phone is on vibrate or silent, or on Do Not Disturb. Android then refuses to unmute, and does so itself. */
    val isSilencedByMode: Boolean

    /** Android can ignore the change without an error, so callers read [isMuted] back. */
    fun requestMuted(muted: Boolean)
}

/** Remembers who muted the notifications. Has to survive a crash and a reboot. */
interface SavedMute {
    var mutedByRouting: Boolean
}

/** Mutes the original notification sounds, and unmutes them afterwards. */
class NotificationMuter(private val volume: NotificationVolume, private val saved: SavedMute) {
    /**
     * Whether routing hides sounds that the user would otherwise hear.
     * Not the case when notifications were already muted before, or when the user raised the volume during routing.
     */
    val hidesSounds: Boolean
        get() = saved.mutedByRouting && volume.isMuted

    /** Whether routing muted notifications and has not unmuted them yet. */
    val needsRestore: Boolean
        get() = saved.mutedByRouting

    /** Returns whether the original sounds are muted now. */
    fun mute(): Boolean {
        // Muted by an earlier run, or by the user, who then wants silence.
        if (volume.isMuted || volume.isZeroOnPhone) return true
        // First, because the app may be killed right after muting.
        saved.mutedByRouting = true
        volume.requestMuted(true)
        return volume.isMuted
    }

    /** For a user who wanted silence when routing started. Once routing muted, a raised volume is the user's choice. */
    fun muteUnlessDoneBefore() {
        if (!saved.mutedByRouting) mute()
    }

    /** Returns whether routing no longer mutes anything. */
    fun restore(): Boolean {
        if (!saved.mutedByRouting) return true
        if (volume.isMuted) volume.requestMuted(false)
        // Keep remembering it until Android has really unmuted, because nobody else would try again.
        if (volume.isMuted) return volume.isSilencedByMode
        saved.mutedByRouting = false
        return true
    }
}
