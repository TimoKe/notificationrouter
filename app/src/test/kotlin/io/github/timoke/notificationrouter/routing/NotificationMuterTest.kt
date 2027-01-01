package io.github.timoke.notificationrouter.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMuterTest {
    private val volume = FakeVolume(SPEAKER to 5, BLUETOOTH to 3)
    private val saved = FakeSaved()
    private val muter = NotificationMuter(volume, saved)

    @Test
    fun `mutes and puts the volume back`() {
        assertTrue(muter.mute())
        assertEquals(0, volume.level)

        assertTrue(muter.restore())
        assertEquals(5, volume.level)
        assertNull(saved[SPEAKER])
    }

    @Test
    fun `saves the volume before muting, so a crash in between loses nothing`() {
        volume.onRequest = { assertEquals(5, saved[SPEAKER]) }

        muter.mute()
    }

    @Test
    fun `muting twice keeps the original volume`() {
        muter.mute()
        muter.mute()

        muter.restore()
        assertEquals(5, volume.level)
    }

    @Test
    fun `a new process restores what an earlier one muted`() {
        muter.mute()

        NotificationMuter(volume, saved).restore()
        assertEquals(5, volume.level)
    }

    @Test
    fun `restoring without a saved volume changes nothing`() {
        assertTrue(muter.restore())
        assertEquals(5, volume.level)
    }

    @Test
    fun `a volume the user set during routing is kept`() {
        muter.mute()
        volume.level = 3

        assertTrue(muter.restore())
        assertEquals(3, volume.level)
        assertNull(saved[SPEAKER])
    }

    @Test
    fun `muting again after the user changed the volume saves the new one`() {
        muter.mute()
        volume.level = 3
        muter.mute()

        muter.restore()
        assertEquals(3, volume.level)
    }

    @Test
    fun `a phone that was already silent stays silent`() {
        volume.level = 0

        assertTrue(muter.mute())
        assertTrue(muter.restore())
        assertEquals(0, volume.level)
        assertNull(saved[SPEAKER])
    }

    @Test
    fun `hides sounds only while muted by routing`() {
        assertFalse(muter.hidesSounds)
        muter.mute()
        assertTrue(muter.hidesSounds)

        volume.level = 3
        assertFalse(muter.hidesSounds)
    }

    @Test
    fun `hides nothing when notifications were already at 0`() {
        volume.level = 0
        muter.mute()

        assertFalse(muter.hidesSounds)
    }

    @Test
    fun `reports that Android ignored muting`() {
        volume.ignoresRequests = true

        assertFalse(muter.mute())
        assertFalse(muter.hidesSounds)
        assertEquals(5, volume.level)

        volume.ignoresRequests = false
        assertTrue(muter.restore())
        assertEquals(5, volume.level)
    }

    @Test
    fun `keeps the original when Android reports the mute too late`() {
        volume.reportsLate = true
        assertFalse(muter.mute())
        volume.reportsLate = false

        assertTrue(muter.mute())
        muter.restore()
        assertEquals(5, volume.level)
    }

    @Test
    fun `stopping while notifications play on Bluetooth still restores the phone later`() {
        muter.mute()
        volume.output = BLUETOOTH
        muter.muteNewOutput()
        muter.restore()
        assertEquals(3, volume.level)

        volume.output = SPEAKER
        assertTrue(muter.needsRestore)
        assertTrue(muter.restore())
        assertEquals(5, volume.level)
        assertFalse(muter.needsRestore)
    }

    @Test
    fun `stopping on the phone restores Bluetooth when it comes back`() {
        volume.output = BLUETOOTH
        muter.mute()
        volume.output = SPEAKER
        muter.restore()
        assertEquals(5, volume.level)

        volume.output = BLUETOOTH
        assertTrue(muter.needsRestore)
        muter.restore()
        assertEquals(3, volume.level)
    }

    @Test
    fun `mutes an output that notifications move to, and replays there too`() {
        muter.mute()
        volume.output = BLUETOOTH
        assertFalse(muter.hidesSounds)

        muter.muteNewOutput()
        assertEquals(0, volume.level)
        assertTrue(muter.hidesSounds)
    }

    @Test
    fun `loses no volume when notifications move while muting`() {
        volume.movesTo = BLUETOOTH
        muter.mute()
        assertEquals(0, volume.level)

        muter.restore()
        assertTrue(volume.level > 0)
        volume.output = SPEAKER
        muter.restore()
        assertEquals(5, volume.level)
    }

    @Test
    fun `keeps the saved volume when notifications move while restoring`() {
        muter.mute()
        volume.movesTo = BLUETOOTH
        assertFalse(muter.restore())

        volume.output = SPEAKER
        assertTrue(muter.restore())
        assertEquals(5, volume.level)
    }

    @Test
    fun `never mutes the phone without knowing its level`() {
        // As on a Pixel: it reported the 0 of Bluetooth, and then changed the phone.
        volume.output = BLUETOOTH
        volume.level = 0
        volume.movesTo = SPEAKER
        muter.mute()
        muter.restore()

        volume.output = SPEAKER
        assertEquals(5, volume.level)
    }

    @Test
    fun `replays when only Bluetooth was at 0`() {
        muter.notePhoneLevel()
        volume.output = BLUETOOTH
        volume.level = 0
        muter.mute()
        assertTrue(muter.hidesSounds)
    }

    @Test
    fun `replays nothing when the phone and Bluetooth were both at 0`() {
        volume.level = 0
        muter.notePhoneLevel()
        volume.output = BLUETOOTH
        volume.level = 0
        muter.mute()
        assertFalse(muter.hidesSounds)
    }

    @Test
    fun `does not mute again after the user raised the volume`() {
        muter.mute()
        volume.level = 3

        muter.muteNewOutput()
        assertEquals(3, volume.level)
    }

    @Test
    fun `keeps the saved volume when Android ignores restoring`() {
        muter.mute()
        volume.ignoresRequests = true
        assertFalse(muter.restore())

        volume.ignoresRequests = false
        assertTrue(muter.restore())
        assertEquals(5, volume.level)
    }

    private class FakeVolume(vararg levels: Pair<String, Int>) : NotificationVolume {
        private val levels = mutableMapOf(*levels)
        override var output = SPEAKER
        override val isPhone get() = output == SPEAKER
        var ignoresRequests = false
        var reportsLate = false

        /** Notifications move there just before the next request. */
        var movesTo: String? = null
        var onRequest: () -> Unit = {}
        private var reported = 5

        override var level: Int
            get() = if (reportsLate) reported else levels.getValue(output)
            set(value) {
                levels[output] = value
            }

        override fun request(level: Int) {
            onRequest()
            reported = levels.getValue(output)
            movesTo?.let { output = it }
            movesTo = null
            if (!ignoresRequests) levels[output] = level
        }
    }

    private class FakeSaved : SavedVolumes {
        private val levels = mutableMapOf<String, Int?>()
        override var phoneLevel: Int? = null

        override fun get(output: String) = levels[output]

        override fun set(output: String, level: Int?) {
            levels[output] = level
        }
    }

    private companion object {
        const val SPEAKER = "speaker"
        const val BLUETOOTH = "bluetooth"
    }
}
