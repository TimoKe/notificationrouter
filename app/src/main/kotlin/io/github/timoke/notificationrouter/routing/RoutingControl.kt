package io.github.timoke.notificationrouter.routing

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.timoke.notificationrouter.RouterApp
import io.github.timoke.notificationrouter.alert.AlertListener
import io.github.timoke.notificationrouter.devices.LinkedDevices
import io.github.timoke.notificationrouter.devices.normalizedAddress

val Context.routingControl: RoutingControl
    get() = (applicationContext as RouterApp).routingControl

/** Turns routing on and off when the music moves to another device, or a setting changes. */
class RoutingControl(private val context: Context, private val linkedDevices: LinkedDevices) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val stopUnlessRouting = Runnable {
        if (decide() ==
            RoutingDecision.DO_NOT_ROUTE
        ) {
            RoutingService.stop(context)
        }
    }

    /** Not stored, so it ends with the app's process. */
    var forced = false
        set(value) {
            field = value
            update()
        }

    fun start() {
        // Android also calls this right away with the current devices, so this is the first update as well.
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = update()

                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = update()
            },
            handler
        )
        // Catches music that moves while both devices stay connected.
        audio.registerAudioPlaybackCallback(
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = update()
            },
            handler
        )
        audio.addOnModeChangedListener(context.mainExecutor) { update() }
    }

    fun update() {
        val decision = decide()
        Log.i(TAG, "Decision: $decision, status ${RoutingService.status.value}")
        when (decision) {
            RoutingDecision.ROUTE -> if (RoutingService.status.value != RoutingStatus.ON) RoutingService.start(context)

            // Moving the music to another device looks like a disconnect first, so wait for the new one.
            RoutingDecision.DO_NOT_ROUTE ->
                if (!handler.hasCallbacks(stopUnlessRouting)) handler.postDelayed(stopUnlessRouting, STOP_DELAY_MS)

            RoutingDecision.KEEP_AS_IS -> Unit
        }
    }

    private fun decide() = decideRouting(
        RoutingFacts(
            canReplay = AlertListener.hasAccess(context),
            forced = forced,
            inCall = audio.mode != AudioManager.MODE_NORMAL,
            musicDevices = audio.getAudioDevicesForAttributes(MUSIC).map { normalizedAddress(it.address) }.toSet(),
            devicesWithSoundsOnPhone = linkedDevices.withSoundsOnPhone()
        )
    )

    private companion object {
        const val TAG = "RoutingControl"
        const val STOP_DELAY_MS = 1000L
        val MUSIC: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    }
}
