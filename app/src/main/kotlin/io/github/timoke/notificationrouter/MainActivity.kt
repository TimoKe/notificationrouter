package io.github.timoke.notificationrouter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.timoke.notificationrouter.ui.RouterScreen
import io.github.timoke.notificationrouter.ui.RouterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RouterApp
        // Repairs a link that Android does not watch, for example because the app stopped right after linking.
        app.linkedDevices.observeAll()
        setContent { RouterTheme { RouterScreen(app) } }
    }
}
