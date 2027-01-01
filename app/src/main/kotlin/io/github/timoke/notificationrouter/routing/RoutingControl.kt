package io.github.timoke.notificationrouter.routing

import android.content.Context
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

    // The same work, but each has its own timer.
    private val updateSoon = Runnable { update() }
    private val updateAgain = Runnable { update() }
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
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = audioChanged()

                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = audioChanged()
            },
            handler
        )
        // Catches music that moves while both devices stay connected.
        audio.registerAudioPlaybackCallback(
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = audioChanged()
            },
            handler
        )
        audio.addOnModeChangedListener(context.mainExecutor) { update() }
    }

    /**
     * While the audio moves, Android can mute one output and then report the volume of another. So this waits until the
     * move is over, and does not start over for every change, because there may be many.
     */
    private fun audioChanged() {
        if (!handler.hasCallbacks(updateSoon)) handler.postDelayed(updateSoon, SETTLE_MS)
        // Android only moves notifications to another output a few seconds after the music stops, and tells nobody.
        handler.removeCallbacks(updateAgain)
        handler.postDelayed(updateAgain, NOTIFICATIONS_MOVE_MS)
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
        if (status == RoutingStatus.OFF) notificationMuter(context).notePhoneLevel()
        when (decideRouting(now)) {
            // Also tries again when Android refused to mute.
            RoutingDecision.ROUTE ->
                if (status == RoutingStatus.ON) {
                    RoutingService.muteNewOutput(context)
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
                    // An output that notifications had left when routing stopped gets its volume back here.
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
        const val SETTLE_MS = 1000L
        const val NOTIFICATIONS_MOVE_MS = 6000L
        val MUSIC: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    }
}
