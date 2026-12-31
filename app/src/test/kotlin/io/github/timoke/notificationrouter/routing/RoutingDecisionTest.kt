package io.github.timoke.notificationrouter.routing

import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingDecisionTest {
    private val speaker = "AA:AA:AA:AA:AA:AA"
    private val earbuds = "BB:BB:BB:BB:BB:BB"
    private val phone = ""

    private fun decide(
        musicOn: Set<String>,
        soundsOnPhone: Set<String> = setOf(speaker),
        canReplay: Boolean = true,
        enabled: Boolean = true,
        paused: Boolean = false,
        inCall: Boolean = false
    ) = decideRouting(RoutingFacts(canReplay, enabled, paused, inCall, musicOn, soundsOnPhone))

    @Test
    fun `routes when the music device has its sounds on the phone`() {
        assertEquals(RoutingDecision.ROUTE, decide(musicOn = setOf(speaker)))
    }

    @Test
    fun `does not route when the music plays on the phone itself`() {
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = setOf(phone)))
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = emptySet()))
    }

    @Test
    fun `does not route for a device that is set to normal or not linked`() {
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = setOf(speaker), soundsOnPhone = emptySet()))
    }

    @Test
    fun `with two connected devices the one playing the music decides`() {
        assertEquals(RoutingDecision.ROUTE, decide(musicOn = setOf(speaker), soundsOnPhone = setOf(speaker)))
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = setOf(earbuds), soundsOnPhone = setOf(speaker)))
    }

    @Test
    fun `when two devices play at once, one with its sounds on the phone is enough`() {
        assertEquals(RoutingDecision.ROUTE, decide(musicOn = setOf(speaker, earbuds), soundsOnPhone = setOf(earbuds)))
    }

    @Test
    fun `keeps routing as it is during a call`() {
        assertEquals(RoutingDecision.KEEP_AS_IS, decide(musicOn = setOf(phone), inCall = true))
        assertEquals(RoutingDecision.KEEP_AS_IS, decide(musicOn = setOf(speaker), inCall = true))
    }

    @Test
    fun `never routes without notification access`() {
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = setOf(speaker), canReplay = false))
        assertEquals(RoutingDecision.DO_NOT_ROUTE, decide(musicOn = setOf(speaker), canReplay = false, inCall = true))
    }

    @Test
    fun `does not route when switched off or paused, also in a call`() {
        for (inCall in listOf(false, true)) {
            assertEquals(
                RoutingDecision.DO_NOT_ROUTE,
                decide(musicOn = setOf(speaker), enabled = false, inCall = inCall)
            )
            assertEquals(
                RoutingDecision.DO_NOT_ROUTE,
                decide(musicOn = setOf(speaker), paused = true, inCall = inCall)
            )
        }
    }

    @Test
    fun `a pause ends when the music leaves the device, but not during a call`() {
        fun facts(musicOn: String, inCall: Boolean = false) =
            RoutingFacts(true, true, paused = true, inCall, setOf(musicOn), setOf(speaker))

        assertEquals(false, pauseEnds(facts(musicOn = speaker)))
        assertEquals(true, pauseEnds(facts(musicOn = phone)))
        assertEquals(false, pauseEnds(facts(musicOn = phone, inCall = true)))
    }
}
