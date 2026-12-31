package io.github.timoke.notificationrouter.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundQueueTest {
    private val queue = SoundQueue<String>()

    @Test
    fun `starts the first sound at once`() = assertEquals("mail", queue.add("mail", 0))

    @Test
    fun `lets the current sound finish before the next one`() {
        queue.add("mail", 0)

        assertNull(queue.add("chat", 100))
        assertEquals("chat", queue.next(2000))
        assertNull(queue.next(4000))
    }

    @Test
    fun `a message and its group summary sound once`() {
        queue.add("chat", 0)
        queue.add("chat", 200)

        assertNull(queue.next(2000))
    }

    @Test
    fun `a later message with the same sound is heard`() {
        queue.add("chat", 0)
        queue.add("chat", 1500)

        assertEquals("chat", queue.next(2000))
    }

    @Test
    fun `a burst with the same sound waits only once`() {
        queue.add("chat", 0)
        repeat(20) { queue.add("chat", 1500L + it) }

        assertEquals("chat", queue.next(2000))
        assertNull(queue.next(4000))
    }

    @Test
    fun `a burst with different sounds does not pile up`() {
        repeat(20) { queue.add("sound $it", it.toLong()) }

        assertEquals("sound 1", queue.next(2000))
        assertEquals("sound 2", queue.next(4000))
        assertNull(queue.next(6000))
    }

    @Test
    fun `plays again after the queue was empty`() {
        queue.add("chat", 0)
        queue.next(500)

        assertEquals("chat", queue.add("chat", 600))
    }

    @Test
    fun `clearing drops the waiting sounds`() {
        queue.add("mail", 0)
        queue.add("chat", 100)
        queue.clear()

        assertEquals("news", queue.add("news", 200))
        assertNull(queue.next(2000))
    }
}
