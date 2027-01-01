package io.github.timoke.notificationrouter.alert

import android.Manifest
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Measures the sound that Android sends to the speaker, after its own volume. */
class LoudnessTest {
    /** Android 17 silences apps that are not on the screen. */
    @get:Rule
    val compose = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val audio = context.getSystemService(AudioManager::class.java)
    private val settings = ReplayVolume(context)
    private val player = AlertPlayer(context) { true }
    private val tone = File(context.cacheDir, "tone.wav")
    private val volumeBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
    private val percentBefore = settings.percent

    @Before
    fun prepare() {
        compose.setContent {}
        instrumentation.uiAutomation.adoptShellPermissionIdentity(Manifest.permission.RECORD_AUDIO)
        tone.writeBytes(wav())
    }

    @After
    fun cleanUp() {
        setAlarmVolume(volumeBefore)
        settings.percent = percentBefore
        tone.delete()
        instrumentation.uiAutomation.dropShellPermissionIdentity()
    }

    @Test
    fun theAlarmVolumeMakesNoDifference() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val levels = listOf(1, max / 2, max).map { measure(percent = 50, alarmVolume = it) }
        assertTrue("Measured $levels mB", levels.max() - levels.min() < 200)
    }

    @Test
    fun theSliderMakesADifference() {
        val soft = measure(percent = 25, alarmVolume = 3)
        val loud = measure(percent = 75, alarmVolume = 3)
        // 25% is -24 dB and 75% is -5 dB.
        assertTrue("Measured $soft and $loud mB", abs(loud - soft - 1900) < 300)
    }

    /** The average loudness in hundredths of a dB. */
    private fun measure(percent: Int, alarmVolume: Int): Int {
        setAlarmVolume(alarmVolume)
        settings.percent = percent
        instrumentation.runOnMainSync { player.play(Uri.fromFile(tone)) }
        SystemClock.sleep(500)
        val visualizer = Visualizer(player.audioSession!!)
        try {
            visualizer.scalingMode = Visualizer.SCALING_MODE_AS_PLAYED
            visualizer.measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS
            visualizer.enabled = true
            SystemClock.sleep(1000)
            val result = Visualizer.MeasurementPeakRms()
            assertEquals(Visualizer.SUCCESS, visualizer.getMeasurementPeakRms(result))
            Log.i("LoudnessTest", "Slider $percent%, alarm volume $alarmVolume: ${result.mRms} mB")
            return result.mRms
        } finally {
            visualizer.release()
            instrumentation.runOnMainSync { player.release() }
            // The same sound within a second counts as one.
            SystemClock.sleep(1000)
        }
    }

    private fun setAlarmVolume(level: Int) {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
        SystemClock.sleep(300)
        assertEquals(level, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    /** Four seconds of a soft tone, so that no step reaches the maximum. */
    private fun wav(): ByteArray {
        val rate = 48_000
        val samples = rate * 4
        val buffer = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray())
        buffer.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { buffer.putShort((8000 * sin(2 * PI * 1000 * it / rate)).toInt().toShort()) }
        return buffer.array()
    }
}
