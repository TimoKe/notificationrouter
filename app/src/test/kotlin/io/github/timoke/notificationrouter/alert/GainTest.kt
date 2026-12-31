package io.github.timoke.notificationrouter.alert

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
}
