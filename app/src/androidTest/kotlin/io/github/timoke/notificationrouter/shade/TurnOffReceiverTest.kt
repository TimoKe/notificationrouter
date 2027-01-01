package io.github.timoke.notificationrouter.shade

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.timoke.notificationrouter.routing.routingControl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class TurnOffReceiverTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val routing = context.routingControl

    @After
    fun cleanUp() = switch(on = true)

    @Test
    fun turnsTheMainSwitchOff() {
        switch(on = true)
        TurnOffReceiver.button(context).send()
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (routing.state.value.enabled && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
        assertEquals(false, routing.state.value.enabled)
    }

    private fun switch(on: Boolean) = instrumentation.runOnMainSync { routing.setEnabled(on) }
}
