package io.github.timoke.notificationrouter.alert

import kotlin.math.log10
import org.junit.Assert.assertEquals
import org.junit.Test

class GainTest {
    @Test
    fun `covers the range from silent to full`() {
        assertEquals(0f, gainFor(0), 0f)
        assertEquals(0.25f, gainFor(50), 0.001f)
        assertEquals(1f, gainFor(100), 0f)
    }

    @Test
    fun `never goes outside the range`() {
        assertEquals(0f, gainFor(-5), 0f)
        assertEquals(1f, gainFor(120), 0f)
    }

    @Test
    fun `is equally loud at every phone volume`() {
        for (phoneDb in listOf(0f, -6f, -20f, -45f)) {
            val (volume, boost) = loudnessFor(50, phoneDb)
            assertEquals(-12.04f, 20 * log10(volume) + boost / 100f + phoneDb, 0.02f)
        }
    }

    @Test
    fun `only boosts when the phone volume is too low`() {
        assertEquals(0, loudnessFor(50, -6f).boostMillibels)
        assertEquals(Loudness(1f, 796), loudnessFor(50, -20f))
    }

    @Test
    fun `stays silent at 0 percent`() {
        assertEquals(Loudness(0f, 0), loudnessFor(0, -20f))
    }

    @Test
    fun `limits the boost when the phone volume is off`() {
        assertEquals(Loudness(1f, 6000), loudnessFor(100, Float.NEGATIVE_INFINITY))
    }
}
