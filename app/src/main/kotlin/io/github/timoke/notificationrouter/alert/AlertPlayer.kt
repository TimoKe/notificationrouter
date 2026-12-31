package io.github.timoke.notificationrouter.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import io.github.timoke.notificationrouter.routing.RoutingService
import io.github.timoke.notificationrouter.routing.RoutingStatus
import java.io.IOException

/**
 * Plays sounds on the phone's own speaker. Never asks for audio focus, because that would lower or pause the music.
 *
 * Use it from the main thread only.
 */
class AlertPlayer(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val queue = SoundQueue<Uri>()
    private var player: MediaPlayer? = null

    fun play(sound: Uri) {
        queue.add(sound, SystemClock.elapsedRealtime())?.let { start(it) }
    }

    fun release() {
        queue.clear()
        stopCurrent()
    }

    private fun start(sound: Uri) {
        // Routing can stop while a sound is waiting.
        if (RoutingService.status.value != RoutingStatus.ON) return release()

        val audio = context.getSystemService(AudioManager::class.java)
        val speaker = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        if (speaker == null) {
            Log.w(TAG, "No built-in speaker found")
            return finish()
        }

        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(ATTRIBUTES)
            next.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            next.setDataSource(context, sound)
            // Then Android picks the device. Hearing the sound there is better than missing it.
            if (!next.setPreferredDevice(speaker)) Log.w(TAG, "Android refused the built-in speaker")
            val gain = gainFor(ReplayVolume(context).percent)
            next.setVolume(gain, gain)
            next.addOnRoutingChangedListener({ Log.i(TAG, "Playing on device type ${it.routedDevice?.type}") }, main)
            next.setOnPreparedListener { it.start() }
            next.setOnCompletionListener { finish() }
            next.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Player error $what/$extra")
                playDefaultInstead(sound)
                true
            }
            next.prepareAsync()
            // A channel can have a complete song as its sound, or one that never finishes loading.
            main.postDelayed({ if (player === next) finish() }, MAX_DURATION)
        } catch (e: IOException) {
            cannotOpen(sound, e)
        } catch (e: RuntimeException) {
            // The sound belongs to another app, so its address can be anything. A crash here would leave the phone muted.
            cannotOpen(sound, e)
        }
    }

    private fun cannotOpen(sound: Uri, e: Exception) {
        // The type is enough. The message contains the address of the sound.
        Log.w(TAG, "Cannot open the sound: ${e.javaClass.simpleName}")
        playDefaultInstead(sound)
    }

    /** Sounds inside another app can be out of reach, and the default still tells the user that something came in. */
    private fun playDefaultInstead(failed: Uri) {
        stopCurrent()
        val default = Settings.System.DEFAULT_NOTIFICATION_URI
        if (failed == default) finish() else start(default)
    }

    private fun finish() {
        stopCurrent()
        queue.next(SystemClock.elapsedRealtime())?.let { start(it) }
    }

    private fun stopCurrent() {
        player?.release()
        player = null
    }

    private companion object {
        const val TAG = "AlertPlayer"
        const val MAX_DURATION = 10_000L

        // Notification usage follows the notification volume, and that is 0 during routing.
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}
