package io.github.timoke.notificationrouter.devices

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class DeviceKind { SPEAKER, HEADPHONES, CAR }

/** A Bluetooth device that is paired with the phone and can play sound. */
data class PairedDevice(val address: String, val name: String, val kind: DeviceKind, val connected: Boolean)

data class BluetoothState(val on: Boolean, val paired: List<PairedDevice>)

/** Sends the current state, and again after every change. */
@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
fun bluetoothState(context: Context): Flow<BluetoothState> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onReceive(context: Context, intent: Intent) {
            trySend(readBluetoothState(context))
        }
    }
    val changes = IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
        addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        addAction(BluetoothDevice.ACTION_ALIAS_CHANGED)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
    }
    // Exported, because these come from the Bluetooth app. Android does not let other apps send them.
    context.registerReceiver(receiver, changes, Context.RECEIVER_EXPORTED)
    trySend(readBluetoothState(context))
    awaitClose { context.unregisterReceiver(receiver) }
}

@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
private fun readBluetoothState(context: Context): BluetoothState {
    val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    return BluetoothState(
        on = adapter?.isEnabled == true,
        paired = adapter?.bondedDevices.orEmpty()
            .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
            .map {
                PairedDevice(
                    address = normalizedAddress(it.address),
                    name = it.alias ?: it.address,
                    kind = deviceKind(it.bluetoothClass.deviceClass),
                    connected = it.isConnectedNow()
                )
            }
            .sortedBy { it.name }
    )
}

@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
private fun BluetoothDevice.isConnectedNow(): Boolean =
    // Older versions do not tell apps. There a device only counts as connected while it gets the music.
    Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1 &&
        (isConnected(BluetoothDevice.TRANSPORT_BREDR) || isConnected(BluetoothDevice.TRANSPORT_LE))

private fun deviceKind(deviceClass: Int): DeviceKind = when (deviceClass) {
    BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> DeviceKind.CAR

    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
    BluetoothClass.Device.AUDIO_VIDEO_HEARING_AID -> DeviceKind.HEADPHONES

    else -> DeviceKind.SPEAKER
}
