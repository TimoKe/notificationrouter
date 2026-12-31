package io.github.timoke.notificationrouter.devices

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.annotation.RequiresPermission

data class PairedDevice(val address: String, val name: String)

/** The Bluetooth devices that are paired with the phone and can play sound. */
@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
fun pairedAudioDevices(context: Context): List<PairedDevice> =
    context.getSystemService(BluetoothManager::class.java).adapter?.bondedDevices.orEmpty()
        .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
        .map { PairedDevice(normalizedAddress(it.address), it.alias ?: it.address) }
        .sortedBy { it.name }
