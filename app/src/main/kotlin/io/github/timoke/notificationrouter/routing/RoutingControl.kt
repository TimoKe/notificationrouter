package io.github.timoke.notificationrouter.routing

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import io.github.timoke.notificationrouter.RouterApp
import io.github.timoke.notificationrouter.alert.AlertListener
import io.github.timoke.notificationrouter.devices.LinkedDevices
import io.github.timoke.notificationrouter.devices.normalizedAddress
import io.github.timoke.notificationrouter.shade.showPaused
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

val Context.routingControl: RoutingControl
    get() = (applicationContext as RouterApp).routingControl

data class RoutingState(
    val enabled: Boolean,
    val paused: Boolean = false,
    /** The devices that music plays on, or would play on when it starts. */
    val musicDevices: Set<String> = emptySet()
)

/** Turns routing on and off when the music moves to another device, or a setting changes. */
class RoutingControl(private val context: Context, private val linkedDevices: LinkedDevices) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val stopUnlessRouting = Runnable {
        val now = facts()
        if (pauseEnds(now)) mutableState.update { it.copy(paused = false) }
        if (decideRouting(now) == RoutingDecision.DO_NOT_ROUTE) RoutingService.stop(context)
        showPaused(context, state.value.paused)
    }
    private val muteAgain = Runnable {
        RoutingService.muteAgain(context)
        // When routing stopped during such a mode, this finishes the restore.
        update()
    }
    private val mutableState = MutableStateFlow(RoutingState(enabled = prefs.getBoolean(ENABLED, true)))
    val state: StateFlow<RoutingState> = mutableState.asStateFlow()

    /** Stands in for a Bluetooth device that plays music, because an emulator has none. Only debug builds set it. */
    var simulatedMusicDevice: String? = null
        set(value) {
            field = value
            update()
        }

    fun start() {
        // Left behind when the app was killed during a pause, and the pause itself is gone.
        showPaused(context, false)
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
        // Android unmutes notifications itself when one of these modes ends, also when routing had muted them.
        val modeChanges = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply {
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        val modeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                handler.removeCallbacks(muteAgain)
                handler.postDelayed(muteAgain, MODE_SETTLE_MS)
            }
        }
        context.registerReceiver(modeReceiver, modeChanges, Context.RECEIVER_NOT_EXPORTED)
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(ENABLED, enabled) }
        mutableState.update { it.copy(enabled = enabled, paused = false) }
        settingChanged()
    }

    fun setPaused(paused: Boolean) {
        mutableState.update { it.copy(paused = paused) }
        settingChanged()
    }

    /** Unlike music that moves, a choice of the user takes effect without waiting. */
    fun settingChanged() {
        update()
        showPaused(context, state.value.paused)
        if (handler.hasCallbacks(stopUnlessRouting)) {
            handler.removeCallbacks(stopUnlessRouting)
            stopUnlessRouting.run()
        }
    }

    fun update() {
        val now = facts()
        mutableState.update { it.copy(musicDevices = now.musicDevices) }
        val status = RoutingService.status.value
        when (decideRouting(now)) {
            // Also tries again when Android refused to mute.
            RoutingDecision.ROUTE ->
                if (status == RoutingStatus.ON) {
                    RoutingService.muteUnlessDoneBefore(context)
                } else {
                    RoutingService.start(context)
                }

            // Moving the music to another device looks like a disconnect first, so wait for the new one.
            RoutingDecision.DO_NOT_ROUTE ->
                if (status != RoutingStatus.OFF || pauseEnds(now)) {
                    if (!handler.hasCallbacks(stopUnlessRouting)) {
                        handler.postDelayed(stopUnlessRouting, STOP_DELAY_MS)
                    }
                } else {
                    // Tries again when Android did not accept it as routing stopped.
                    RoutingService.restoreFromBackground(context)
                }

            RoutingDecision.KEEP_AS_IS -> Unit
        }
    }

    private fun facts() = RoutingFacts(
        canReplay = AlertListener.hasAccess(context),
        enabled = state.value.enabled,
        paused = state.value.paused,
        inCall = audio.mode != AudioManager.MODE_NORMAL,
        musicDevices = audio.getAudioDevicesForAttributes(MUSIC).map { normalizedAddress(it.address) }.toSet() +
            setOfNotNull(simulatedMusicDevice),
        devicesWithSoundsOnPhone = linkedDevices.withSoundsOnPhone()
    )

    private companion object {
        const val ENABLED = "routingEnabled"
        const val STOP_DELAY_MS = 1000L
        const val MODE_SETTLE_MS = 1000L
        val MUSIC: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    }
}
