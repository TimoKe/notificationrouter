package io.github.timoke.notificationrouter

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.alert.AlertListener
import io.github.timoke.notificationrouter.alert.ReplayVolume
import io.github.timoke.notificationrouter.routing.RoutingService
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
    val status by RoutingService.status.collectAsState()
    val volume = remember { ReplayVolume(context) }
    val slider = remember { SliderState(volume.percent.toFloat(), trackRange = 0f..100f) }
    val askPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (!AlertListener.hasAccess(context)) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } else if (granted[Manifest.permission.BLUETOOTH_CONNECT] == true) {
            RoutingService.start(context)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.temporary_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.temporary_state, status.name))
        Button(
            onClick = {
                askPermissions.launch(
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)
                )
            }
        ) { Text(stringResource(R.string.temporary_start)) }
        Button(onClick = { RoutingService.stop(context) }) { Text(stringResource(R.string.temporary_stop)) }
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text(stringResource(R.string.temporary_access))
        }
        Text(stringResource(R.string.temporary_volume))
        Slider(
            state = slider,
            onValueChange = { slider.value = it },
            onValueChangeFinished = { volume.percent = slider.value.roundToInt() }
        )
    }
}

@Composable
private fun RouterTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}
