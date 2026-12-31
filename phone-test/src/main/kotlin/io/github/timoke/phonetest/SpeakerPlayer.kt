package io.github.timoke.phonetest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/** Plays one sound at a time on the built-in speaker, without asking for audio focus. */
object SpeakerPlayer {
    /** The audio type decides which volume applies, so the test lets you compare them. */
    val usages = linkedMapOf(
        "Media" to AudioAttributes.USAGE_MEDIA,
        "Alarm" to AudioAttributes.USAGE_ALARM,
        "Game" to AudioAttributes.USAGE_GAME,
        "System sound" to AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
    )

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    fun play(context: Context, uri: Uri, source: String) {
        val app = context.applicationContext
        main.post { start(app, uri, source) }
    }

    private fun start(context: Context, uri: Uri, source: String) {
        player?.release()
        player = null

        val audio = context.getSystemService(AudioManager::class.java)
        val speaker = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        if (speaker == null) {
            TestLog.add(context, "FAILED $source: no built-in speaker found")
            return
        }

        val usageName = Prefs.usage(context)
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usages.getValue(usageName))
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            next.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            next.setDataSource(context, uri)
            val accepted = next.setPreferredDevice(speaker)
            next.setOnPreparedListener {
                it.start()
                TestLog.add(context, "Playing $source as $usageName, speaker request accepted: $accepted")
                // The route is only known once audio is flowing.
                main.postDelayed({ logRoute(context, next) }, 300)
            }
            next.setOnErrorListener { _, what, extra ->
                TestLog.add(context, "FAILED $source: player error $what/$extra")
                true
            }
            next.setOnCompletionListener {
                it.release()
                if (player === it) player = null
            }
            next.prepareAsync()
            player = next
        } catch (e: Exception) {
            next.release()
            TestLog.add(context, "FAILED $source: cannot open sound (${e.javaClass.simpleName}), scheme ${uri.scheme}")
        }
    }

    private fun logRoute(context: Context, playing: MediaPlayer) {
        // A short sound may already be finished and released.
        if (player !== playing) return
        val route = playing.routedDevice
        val name = when (route?.type) {
            null -> "unknown"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "phone speaker"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
            else -> "device type ${route.type}"
        }
        TestLog.add(context, "Android reports the sound on: $name")
    }
}
