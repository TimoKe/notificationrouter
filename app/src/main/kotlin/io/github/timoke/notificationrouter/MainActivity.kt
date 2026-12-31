package io.github.timoke.notificationrouter

import android.Manifest
import android.os.Bundle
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
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.routing.RoutingService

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
    val askPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted -> if (granted[Manifest.permission.BLUETOOTH_CONNECT] == true) RoutingService.start(context) }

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
    }
}

@Composable
private fun RouterTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}
