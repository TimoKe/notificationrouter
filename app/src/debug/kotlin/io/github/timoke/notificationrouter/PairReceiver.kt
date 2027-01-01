package io.github.timoke.notificationrouter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Lets the emulator test pair with a virtual speaker, because adb has no command for that. */
class PairReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val adapter = context.getSystemService(BluetoothManager::class.java).adapter
        val device = adapter.getRemoteDevice(intent.getStringExtra("address"))
        Log.i("PairReceiver", "Pairing started: ${device.createBond()}, state ${device.bondState}")
    }
}
