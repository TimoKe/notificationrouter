package io.github.timoke.notificationrouter.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.timoke.notificationrouter.R
import io.github.timoke.notificationrouter.RouterApp
import io.github.timoke.notificationrouter.alert.AlertListener
import io.github.timoke.notificationrouter.alert.AlertPlayer
import io.github.timoke.notificationrouter.alert.ReplayVolume
import io.github.timoke.notificationrouter.devices.bluetoothState
import io.github.timoke.notificationrouter.routing.RoutingService
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Connects the screens to the phone. */
@SuppressLint("MissingPermission") // Bluetooth is only read when the permission is not missing.
@Composable
fun RouterScreen(app: RouterApp) {
    val activity = checkNotNull(LocalActivity.current)
    val prefs = remember { app.getSharedPreferences("setup", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    val player = remember { AlertPlayer(app, mayPlay = { true }) }
    val replayVolume = remember { ReplayVolume(app) }

    var missing by remember { mutableStateOf(missingPermissions(app)) }
    var notificationsRefused by remember { mutableStateOf(prefs.getBoolean(REFUSED, false)) }
    var setupDone by remember { mutableStateOf(prefs.getBoolean(DONE, false)) }
    var volumeIsStuck by remember { mutableStateOf(false) }

    val status by RoutingService.status.collectAsStateWithLifecycle()
    val routing by app.routingControl.state.collectAsStateWithLifecycle()
    val linked by app.linkedDevices.devices.collectAsStateWithLifecycle()
    val mayUseBluetooth = Permission.BLUETOOTH !in missing
    val bluetooth by remember(mayUseBluetooth) {
        if (mayUseBluetooth) bluetoothState(app) else flowOf(null)
    }.collectAsStateWithLifecycle(null)

    fun show(@StringRes message: Int) {
        scope.launch {
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(app.getString(message))
        }
    }

    fun refresh() {
        missing = missingPermissions(app)
        volumeIsStuck = !RoutingService.restoreWhileVisible(app)
        app.routingControl.update()
    }

    val askBluetooth = rememberPermissionRequest(Manifest.permission.BLUETOOTH_CONNECT) { granted, canAskAgain ->
        refresh()
        if (!granted && !canAskAgain) openAppInfo(activity)
    }
    val askNotifications = rememberPermissionRequest(Manifest.permission.POST_NOTIFICATIONS) { granted, _ ->
        refresh()
        notificationsRefused = !granted
        prefs.edit { putBoolean(REFUSED, !granted) }
    }
    val askToLink = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}

    // The user can change every permission outside the app.
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose {}
    }
    LaunchedEffect(status) { volumeIsStuck = !RoutingService.restoreWhileVisible(app) }
    LaunchedEffect(bluetooth) { bluetooth?.let { app.linkedDevices.remember(it.paired) } }
    DisposableEffect(player) { onDispose { player.release() } }

    val setup = SetupState(missing, notificationsRefused)
    LaunchedEffect(setup.next) {
        if (setup.next == null && !setupDone) {
            setupDone = true
            prefs.edit { putBoolean(DONE, true) }
        }
    }

    val actions = object : HomeActions {
        override fun setEnabled(enabled: Boolean) = app.routingControl.setEnabled(enabled)

        override fun setPaused(paused: Boolean) = app.routingControl.setPaused(paused)

        override fun fix(warning: Warning) = when (warning) {
            Warning.NO_BLUETOOTH_PERMISSION -> askBluetooth()
            Warning.NO_NOTIFICATION_ACCESS -> openNotificationAccess(activity)
            Warning.BLUETOOTH_OFF -> activity.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            Warning.VOLUME_STILL_OFF, Warning.MUTE_BLOCKED -> refresh()
        }

        override fun link(address: String) = app.linkedDevices.link(
            address,
            askUser = { askToLink.launch(IntentSenderRequest.Builder(it).build()) },
            onLinked = {
                bluetooth?.let { app.linkedDevices.remember(it.paired) }
                app.routingControl.settingChanged()
                show(R.string.message_added)
            }
        )

        override fun unlink(address: String) {
            app.linkedDevices.unlink(address)
            app.routingControl.settingChanged()
            show(R.string.message_removed)
        }

        override fun setSoundsOnPhone(address: String, value: Boolean) {
            app.linkedDevices.setSoundsOnPhone(address, value)
            app.routingControl.settingChanged()
        }

        override fun setVolume(percent: Int) {
            replayVolume.percent = percent
        }

        override fun playTestSound() {
            player.play(Settings.System.DEFAULT_NOTIFICATION_URI)
            show(R.string.message_test)
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(messages) }) { insets ->
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets)
                .padding(horizontal = 16.dp, vertical = 28.dp)
        ) {
            if (setupDone) {
                val state = homeState(routing, status, missing, bluetooth, linked, volumeIsStuck)
                HomeScreen(state, replayVolume.percent, actions)
            } else {
                SetupScreen(
                    setup,
                    onGrant = {
                        when (it) {
                            Permission.BLUETOOTH -> askBluetooth()
                            Permission.NOTIFICATIONS -> askNotifications()
                            Permission.NOTIFICATION_ACCESS -> openNotificationAccess(activity)
                        }
                    },
                    onOpenAppInfo = { openAppInfo(activity) }
                )
            }
        }
    }
}

/**
 * After a second refusal Android no longer shows the question, and only says that the answer is no.
 * Then the user can still change it on the page with the app's settings.
 */
@Composable
private fun rememberPermissionRequest(
    permission: String,
    onAnswer: (granted: Boolean, canAskAgain: Boolean) -> Unit
): () -> Unit {
    val activity = checkNotNull(LocalActivity.current)
    var refusedBefore by rememberSaveable { mutableStateOf(false) }
    val launcher: ActivityResultLauncher<String> = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onAnswer(granted, !refusedBefore || activity.shouldShowRequestPermissionRationale(permission))
        refusedBefore = !granted
    }
    return { launcher.launch(permission) }
}

private fun missingPermissions(context: Context): Set<Permission> = buildSet {
    if (!context.isGranted(Manifest.permission.BLUETOOTH_CONNECT)) add(Permission.BLUETOOTH)
    if (!context.isGranted(Manifest.permission.POST_NOTIFICATIONS)) add(Permission.NOTIFICATIONS)
    if (!AlertListener.hasAccess(context)) add(Permission.NOTIFICATION_ACCESS)
}

private fun Context.isGranted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun openNotificationAccess(activity: Activity) = activity.startActivity(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        ComponentName(activity, AlertListener::class.java).flattenToString()
    )
)

private fun openAppInfo(activity: Activity) = activity.startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
)

private const val REFUSED = "notificationsRefused"
private const val DONE = "done"
