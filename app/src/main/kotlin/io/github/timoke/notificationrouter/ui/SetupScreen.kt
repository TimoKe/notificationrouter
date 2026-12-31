package io.github.timoke.notificationrouter.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.Permission
import io.github.timoke.notificationrouter.R

data class SetupState(
    val missing: Set<Permission>,
    /** The user said no to notifications. The app works without them, so setup goes on. */
    val notificationsRefused: Boolean
) {
    /** The first thing left to ask. Null when setup is complete. */
    val next: Permission?
        get() = Permission.entries.firstOrNull {
            it in missing && !(it == Permission.NOTIFICATIONS && notificationsRefused)
        }
}

@Composable
fun SetupScreen(state: SetupState, onGrant: (Permission) -> Unit, onOpenAppInfo: () -> Unit) = Column {
    ScreenTitle(stringResource(R.string.setup_title))
    Text(stringResource(R.string.setup_text), Modifier.padding(top = 12.dp))
    val color = MaterialTheme.colorScheme.primaryContainer
    Card(Modifier.padding(top = 20.dp), color, corner = 28.dp, padding = 20.dp) {
        RoutingPicture(soundsOnPhone = true, connected = true, background = color)
    }
    SectionTitle(stringResource(R.string.setup_permissions))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (permission in Permission.entries) Step(permission, state, { onGrant(permission) }, onOpenAppInfo)
    }
}

@Composable
private fun Step(permission: Permission, state: SetupState, onGrant: () -> Unit, onOpenAppInfo: () -> Unit) = Card {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StepNumber(permission.ordinal + 1, done = permission !in state.missing)
        Column {
            Text(stringResource(titleOf(permission)), style = MaterialTheme.typography.titleMedium)
            SoftText(reasonFor(permission), Modifier.padding(top = 2.dp))
            if (permission == state.next) {
                val opensSettings = permission == Permission.NOTIFICATION_ACCESS
                if (opensSettings) RestrictedNote(onOpenAppInfo)
                Button(onGrant, Modifier.padding(top = 12.dp)) {
                    Text(stringResource(if (opensSettings) R.string.open_settings else R.string.allow))
                }
            }
        }
    }
}

/** Android can block notification access for apps that do not come from a store. */
@Composable
private fun RestrictedNote(onOpenAppInfo: () -> Unit) = Card(
    Modifier.padding(top = 12.dp),
    MaterialTheme.colorScheme.surfaceContainerHighest,
    corner = 12.dp,
    padding = 12.dp
) {
    Text(stringResource(R.string.restricted_title), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.restricted_text), style = MaterialTheme.typography.bodyMedium)
    TextButton(onOpenAppInfo) { Text(stringResource(R.string.open_app_info)) }
}

@Composable
private fun StepNumber(number: Int, done: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(36.dp).background(if (done) colors.primary else colors.surfaceContainerHighest, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Icon(painterResource(R.drawable.ic_check), stringResource(R.string.done), tint = colors.onPrimary)
        } else {
            Text("$number", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@StringRes
private fun titleOf(permission: Permission): Int = when (permission) {
    Permission.BLUETOOTH -> R.string.setup_bluetooth
    Permission.NOTIFICATIONS -> R.string.setup_notifications
    Permission.NOTIFICATION_ACCESS -> R.string.setup_access
}

@StringRes
private fun reasonFor(permission: Permission): Int = when (permission) {
    Permission.BLUETOOTH -> R.string.setup_bluetooth_text
    Permission.NOTIFICATIONS -> R.string.setup_notifications_text
    Permission.NOTIFICATION_ACCESS -> R.string.setup_access_text
}
