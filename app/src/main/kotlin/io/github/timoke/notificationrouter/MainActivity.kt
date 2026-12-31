package io.github.timoke.notificationrouter

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.alert.ReplayVolume
import io.github.timoke.notificationrouter.devices.pairedAudioDevices
import io.github.timoke.notificationrouter.routing.RoutingService
import io.github.timoke.notificationrouter.routing.routingControl
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Repairs a link that Android does not watch, for example because the app stopped right after linking.
        (application as RouterApp).linkedDevices.observeAll()
        setContent {
            RouterTheme {
                Scaffold { insets -> TemporaryScreen(Modifier.padding(insets).padding(16.dp)) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RoutingService.restoreWhileVisible(this)
    }
}

/** Only for testing on the phone. The settings screen replaces it. */
@Composable
private fun TemporaryScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val control = context.routingControl
    val status by RoutingService.status.collectAsState()
    val volume = remember { ReplayVolume(context) }
    val slider = remember { SliderState(volume.percent.toFloat(), trackRange = 0f..100f) }
    var mayUseBluetooth by remember { mutableStateOf(context.mayUseBluetooth()) }
    val askPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        mayUseBluetooth = context.mayUseBluetooth()
        control.update()
    }

    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.temporary_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.temporary_state, status.name))
        Button(
            onClick = {
                askPermissions.launch(
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)
                )
            }
        ) { Text(stringResource(R.string.temporary_permissions)) }
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text(stringResource(R.string.temporary_access))
        }
        if (mayUseBluetooth) DeviceList()
        Text(stringResource(R.string.temporary_volume))
        Slider(
            state = slider,
            onValueChange = { slider.value = it },
            onValueChangeFinished = { volume.percent = slider.value.roundToInt() }
        )
        Button(onClick = { control.forced = true }) { Text(stringResource(R.string.temporary_force)) }
        Button(onClick = { control.forced = false }) { Text(stringResource(R.string.temporary_automatic)) }
    }
}

@SuppressLint("MissingPermission") // Only shown with the permission.
@Composable
private fun DeviceList() {
    val context = LocalContext.current
    val links = (context.applicationContext as RouterApp).linkedDevices
    val linked by links.devices.collectAsState()
    val paired = remember { pairedAudioDevices(context) }
    val askToLink = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}

    Text(stringResource(R.string.temporary_devices), style = MaterialTheme.typography.titleMedium)
    for (device in paired) {
        val link = linked.find { it.address == device.address }
        Column {
            Text(device.name)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (link == null) {
                    Button(
                        onClick = {
                            links.link(
                                device.address,
                                askUser = { askToLink.launch(IntentSenderRequest.Builder(it).build()) },
                                onLinked = context.routingControl::update
                            )
                        }
                    ) { Text(stringResource(R.string.temporary_link)) }
                } else {
                    Text(stringResource(R.string.temporary_on_phone))
                    Switch(
                        checked = link.soundsOnPhone,
                        onCheckedChange = {
                            links.setSoundsOnPhone(device.address, it)
                            context.routingControl.update()
                        }
                    )
                    Button(
                        onClick = {
                            links.unlink(device.address)
                            context.routingControl.update()
                        }
                    ) { Text(stringResource(R.string.temporary_unlink)) }
                }
            }
        }
    }
}

private fun Context.mayUseBluetooth() =
    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

@Composable
private fun RouterTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}
