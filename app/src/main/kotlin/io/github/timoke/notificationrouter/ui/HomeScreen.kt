package io.github.timoke.notificationrouter.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.R
import io.github.timoke.notificationrouter.devices.DeviceKind
import kotlin.math.roundToInt

/** What the user can do on the home screen. Devices are named by their address. */
interface HomeActions {
    fun setEnabled(enabled: Boolean)
    fun setPaused(paused: Boolean)
    fun fix(warning: Warning)
    fun link(address: String)
    fun unlink(address: String)
    fun setSoundsOnPhone(address: String, value: Boolean)
    fun setVolume(percent: Int)
    fun playTestSound()
    fun addTile()
}

@Composable
fun HomeScreen(state: HomeState, volume: Int, offerTile: Boolean, actions: HomeActions) {
    // The address of the device whose options are open.
    var optionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    Column {
        ScreenTitle(stringResource(R.string.app_name))
        for (warning in state.warnings) WarningCard(warning, onFix = { actions.fix(warning) })
        RoutingCard(state, actions)
        SectionTitle(stringResource(R.string.devices_title))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (device in state.devices) {
                DeviceSettings(
                    device,
                    enabled = state.enabled,
                    active = state.headline == Headline.ACTIVE && device == state.headlineDevice,
                    severalConnected = state.devices.count { it.connected } > 1,
                    onChoose = { actions.setSoundsOnPhone(device.address, it) },
                    onOptions = { optionsFor = device.address }
                )
            }
        }
        FilledTonalButton({ adding = true }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(R.string.device_add))
        }
        SectionTitle(stringResource(R.string.sound_title))
        SoundCard(volume, actions)
        if (offerTile) TileOffer(actions)
    }

    state.devices.find { it.address == optionsFor }?.let { device ->
        DeviceOptionsSheet(
            device,
            onRemove = {
                optionsFor = null
                actions.unlink(device.address)
            },
            onClose = { optionsFor = null }
        )
    }
    if (adding) {
        AddDeviceSheet(
            state.otherDevices,
            onAdd = {
                adding = false
                actions.link(it.address)
            },
            onClose = { adding = false }
        )
    }
}

@Composable
private fun WarningCard(warning: Warning, onFix: () -> Unit) {
    val (title, text, button) = when (warning) {
        Warning.NO_BLUETOOTH_PERMISSION ->
            Triple(R.string.warning_bluetooth, R.string.warning_routing_off, R.string.allow)

        Warning.NO_NOTIFICATION_ACCESS ->
            Triple(R.string.warning_access, R.string.warning_routing_off, R.string.open_settings)

        Warning.VOLUME_STILL_OFF ->
            Triple(R.string.warning_volume, R.string.warning_volume_text, R.string.warning_volume_fix)

        Warning.MUTE_BLOCKED ->
            Triple(R.string.warning_mute, R.string.warning_mute_text, R.string.try_again)

        Warning.BLUETOOTH_OFF ->
            Triple(R.string.warning_bluetooth_off, R.string.warning_bluetooth_off_text, R.string.turn_on)
    }
    Card(Modifier.padding(top = 20.dp), MaterialTheme.colorScheme.errorContainer) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text), Modifier.padding(top = 4.dp, bottom = 12.dp))
        Button(
            onFix,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.onErrorContainer,
                contentColor = MaterialTheme.colorScheme.errorContainer
            )
        ) { Text(stringResource(button)) }
    }
}

@Composable
private fun RoutingCard(state: HomeState, actions: HomeActions) {
    val active = state.headline == Headline.ACTIVE
    val color = with(MaterialTheme.colorScheme) { if (active) primaryContainer else surfaceContainerHigh }
    val device = state.headlineDevice?.name.orEmpty()
    val (title, text) = when (state.headline) {
        Headline.OFF -> R.string.headline_off to R.string.headline_off_text
        Headline.WAITING_FOR_PERMISSION -> R.string.headline_waiting to R.string.headline_waiting_text
        Headline.PAUSED -> R.string.headline_paused to R.string.headline_paused_text
        Headline.ACTIVE -> R.string.headline_active to R.string.headline_active_text
        Headline.MUTE_BLOCKED -> R.string.headline_normal to R.string.headline_blocked_text
        Headline.NORMAL -> R.string.headline_normal to R.string.headline_normal_text
        Headline.MUSIC_ELSEWHERE -> R.string.headline_normal to R.string.headline_elsewhere_text
        Headline.READY -> R.string.headline_ready to R.string.headline_ready_text
        Headline.NO_DEVICES -> R.string.headline_no_devices to R.string.headline_no_devices_text
    }
    Card(Modifier.padding(top = 20.dp), color, corner = 28.dp, padding = 20.dp) {
        RoutingPicture(active, connected = state.devices.any { it.connected }, background = color)
        Row(
            Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(text, device), style = MaterialTheme.typography.bodyMedium)
            }
            val label = stringResource(R.string.routing)
            Switch(state.enabled, actions::setEnabled, Modifier.semantics { contentDescription = label })
        }
        if (state.canPause) {
            val paused = state.headline == Headline.PAUSED
            Button(
                onClick = { actions.setPaused(!paused) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) { Text(stringResource(if (paused) R.string.resume else R.string.pause)) }
        }
    }
}

@Composable
private fun DeviceSettings(
    device: DeviceCard,
    enabled: Boolean,
    active: Boolean,
    severalConnected: Boolean,
    onChoose: (soundsOnPhone: Boolean) -> Unit,
    onOptions: () -> Unit
) = Card(Modifier.alpha(if (enabled) 1f else 0.5f)) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        DeviceIcon(device.kind, highlighted = active)
        Column(Modifier.weight(1f)) {
            Text(device.name, style = MaterialTheme.typography.titleMedium)
            SoftText(
                when {
                    !device.connected -> R.string.not_connected
                    device.playsMusic && severalConnected -> R.string.connected_plays_music
                    else -> R.string.connected
                }
            )
        }
        IconButton(onOptions, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.device_options, device.name))
        }
    }
    SoftText(R.string.sounds_play_on, Modifier.padding(top = 12.dp, bottom = 6.dp))
    Row(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        for (onPhone in listOf(true, false)) {
            ToggleButton(
                checked = device.soundsOnPhone == onPhone,
                onCheckedChange = { onChoose(onPhone) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                enabled = enabled,
                shapes = if (onPhone) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                // The default is the color of the card, which makes it look like plain text.
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            ) {
                // Not the name, because that is often too long for half the width.
                Text(stringResource(if (onPhone) R.string.phone else labelOf(device.kind)))
            }
        }
    }
}

@StringRes
private fun labelOf(kind: DeviceKind): Int = when (kind) {
    DeviceKind.SPEAKER -> R.string.kind_speaker
    DeviceKind.HEADPHONES -> R.string.kind_headphones
    DeviceKind.CAR -> R.string.kind_car
}

@Composable
fun DeviceIcon(kind: DeviceKind, highlighted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(
            44.dp
        ).background(if (highlighted) colors.primary else colors.surfaceContainerHighest, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(
                when (kind) {
                    DeviceKind.SPEAKER -> R.drawable.ic_speaker
                    DeviceKind.HEADPHONES -> R.drawable.ic_headphones
                    DeviceKind.CAR -> R.drawable.ic_car
                }
            ),
            contentDescription = null,
            tint = if (highlighted) colors.onPrimary else LocalContentColor.current
        )
    }
}

@Composable
private fun TileOffer(actions: HomeActions) {
    SectionTitle(stringResource(R.string.tile_title))
    Card {
        Text(stringResource(R.string.tile_text))
        FilledTonalButton(actions::addTile, Modifier.padding(top = 12.dp)) {
            Text(stringResource(R.string.tile_add))
        }
    }
}

@Composable
private fun SoundCard(volume: Int, actions: HomeActions) = Card {
    val slider = remember { SliderState(volume.toFloat(), trackRange = 0f..100f) }
    val label = stringResource(R.string.volume)
    Text(label, style = MaterialTheme.typography.titleMedium)
    Slider(
        state = slider,
        onValueChange = { slider.value = it },
        modifier = Modifier.semantics { contentDescription = label },
        onValueChangeFinished = { actions.setVolume(slider.value.roundToInt()) }
    )
    FilledTonalButton(actions::playTestSound) { Text(stringResource(R.string.test_sound)) }
}
