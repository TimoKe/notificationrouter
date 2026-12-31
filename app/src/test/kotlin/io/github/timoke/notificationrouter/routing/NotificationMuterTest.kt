package io.github.timoke.notificationrouter.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMuterTest {
    private val volume = FakeVolume(level = 5)
    private val saved = FakeSaved()
    private val muter = NotificationMuter(volume, saved)

    @Test
    fun `mutes and puts the volume back`() {
        assertTrue(muter.mute())
        assertEquals(0, volume.level)

        assertTrue(muter.restore())
        assertEquals(5, volume.level)
        assertNull(saved.level)
    }

    @Test
    fun `saves the volume before muting, so a crash in between loses nothing`() {
        volume.onRequest = { assertEquals(5, saved.level) }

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
        assertNull(saved.level)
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
        assertNull(saved.level)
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
        assertEquals(5, volume.level)
        assertNull(saved.level)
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

    private class FakeVolume(override var level: Int) : NotificationVolume {
        var ignoresRequests = false
        var onRequest: () -> Unit = {}

        override fun request(level: Int) {
            onRequest()
            if (!ignoresRequests) this.level = level
        }
    }

    private class FakeSaved : SavedVolume {
        override var level: Int? = null
    }
}
