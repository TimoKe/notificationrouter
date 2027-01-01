package io.github.timoke.notificationrouter.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMuterTest {
    private val volume = FakeVolume()
    private val saved = FakeSaved()
    private val muter = NotificationMuter(volume, saved)

    @Test
    fun `mutes and unmutes`() {
        assertTrue(muter.mute())
        assertTrue(volume.isMuted)
        assertTrue(muter.hidesSounds)
        assertTrue(muter.needsRestore)

        assertTrue(muter.restore())
        assertFalse(volume.isMuted)
        assertFalse(muter.hidesSounds)
        assertFalse(muter.needsRestore)
    }

    @Test
    fun `remembers it before muting, so a crash in between loses nothing`() {
        volume.onRequest = { assertTrue(saved.mutedByRouting) }

        muter.mute()
    }

    @Test
    fun `a new process unmutes what an earlier one muted`() {
        muter.mute()

        val next = NotificationMuter(volume, saved)
        assertTrue(next.mute())
        assertTrue(next.hidesSounds)
        next.restore()
        assertFalse(volume.isMuted)
    }

    @Test
    fun `restoring without muting changes nothing`() {
        assertTrue(muter.restore())
        assertEquals(0, volume.requests)
    }

    @Test
    fun `leaves a volume alone that the user raised during routing`() {
        muter.mute()
        volume.isMuted = false
        assertFalse(muter.hidesSounds)

        muter.muteUnlessDoneBefore()
        assertFalse(volume.isMuted)
        assertTrue(muter.restore())
        assertEquals(1, volume.requests)
    }

    @Test
    fun `mutes again after Android unmuted`() {
        muter.mute()
        volume.isMuted = false

        muter.mute()
        assertTrue(muter.hidesSounds)
    }

    @Test
    fun `a phone that the user muted stays silent`() {
        volume.isMuted = true

        assertTrue(muter.mute())
        assertFalse(muter.hidesSounds)
        assertTrue(muter.restore())
        assertTrue(volume.isMuted)
    }

    @Test
    fun `a phone at 0 after a reboot stays silent`() {
        volume.isZeroOnPhone = true

        assertTrue(muter.mute())
        assertFalse(muter.hidesSounds)
        assertEquals(0, volume.requests)
    }

    @Test
    fun `mutes when a user who wanted silence raises the volume`() {
        volume.isMuted = true
        muter.mute()
        volume.isMuted = false

        muter.muteUnlessDoneBefore()
        assertTrue(muter.hidesSounds)
    }

    @Test
    fun `reports that Android ignored muting`() {
        volume.ignoresRequests = true

        assertFalse(muter.mute())
        assertFalse(muter.hidesSounds)
        assertTrue(muter.restore())
    }

    @Test
    fun `tries again when Android ignored unmuting`() {
        muter.mute()
        volume.ignoresRequests = true
        assertFalse(muter.restore())
        assertTrue(muter.needsRestore)

        volume.ignoresRequests = false
        assertTrue(muter.restore())
        assertFalse(volume.isMuted)
    }

    @Test
    fun `does not complain when the phone is on silent, but tries again`() {
        muter.mute()
        volume.ignoresRequests = true
        volume.isSilencedByMode = true

        assertTrue(muter.restore())
        assertTrue(muter.needsRestore)

        // The mode ended, and Android unmuted.
        volume.isMuted = false
        assertTrue(muter.restore())
        assertFalse(muter.needsRestore)
    }

    private class FakeVolume : NotificationVolume {
        override var isMuted = false
        override var isZeroOnPhone = false
        override var isSilencedByMode = false
        var ignoresRequests = false
        var onRequest: () -> Unit = {}
        var requests = 0

        override fun requestMuted(muted: Boolean) {
            onRequest()
            requests++
            if (!ignoresRequests) isMuted = muted
        }
    }

    private class FakeSaved : SavedMute {
        override var mutedByRouting = false
    }
}
