package io.github.timoke.notificationrouter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.timoke.notificationrouter.R
import io.github.timoke.notificationrouter.devices.PairedDevice

@Composable
fun AddDeviceSheet(paired: List<PairedDevice>, onAdd: (PairedDevice) -> Unit, onClose: () -> Unit) =
    Sheet(stringResource(R.string.paired_title), onClose) {
        for (device in paired) {
            SheetItem(onClick = { onAdd(device) }) {
                DeviceIcon(device.kind)
                Column {
                    Text(device.name)
                    SoftText(if (device.connected) R.string.connected else R.string.not_connected)
                }
            }
        }
        if (paired.isEmpty()) SoftText(R.string.paired_none, Modifier.padding(8.dp))
    }

@Composable
fun DeviceOptionsSheet(device: DeviceCard, onRemove: () -> Unit, onClose: () -> Unit) = Sheet(device.name, onClose) {
    SheetItem(onRemove) { Text(stringResource(R.string.device_remove)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) =
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(
                title,
                Modifier.padding(start = 8.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            content()
        }
    }

@Composable
private fun SheetItem(onClick: () -> Unit, content: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(8.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically
) { content() }
