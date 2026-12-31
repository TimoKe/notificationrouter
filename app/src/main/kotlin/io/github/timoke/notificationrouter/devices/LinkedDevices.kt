package io.github.timoke.notificationrouter.devices

import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LinkedDevice(
    val address: String,
    /** The last known name, because Android only tells it while Bluetooth is on. Null if it was never seen. */
    val name: String?,
    val kind: DeviceKind,
    /** False is "Normal": Android plays notification sounds where it always does. */
    val soundsOnPhone: Boolean
)

/** Android writes the same address in capitals in one place and in small letters in another. */
fun normalizedAddress(address: String): String = address.uppercase()

/**
 * The devices the user linked, with their setting.
 *
 * Android keeps the links themselves. A link is what allows the app to start routing from the background.
 */
class LinkedDevices(private val context: Context) {
    private val manager = context.getSystemService(CompanionDeviceManager::class.java)
    private val prefs = context.getSharedPreferences("devices", Context.MODE_PRIVATE)
    private val mutableDevices = MutableStateFlow(read())
    val devices: StateFlow<List<LinkedDevice>> = mutableDevices.asStateFlow()

    /** Reads the links again, because the user can also remove one in Android's own settings. */
    fun withSoundsOnPhone(): Set<String> {
        refresh()
        return devices.value.filter { it.soundsOnPhone }.map { it.address }.toSet()
    }

    /** Android asks the user to confirm, through [askUser]. The address must be of an already paired device. */
    fun link(address: String, askUser: (IntentSender) -> Unit, onLinked: () -> Unit) {
        // Android only offers a device that is already paired when asked for that single one.
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .setSingleDevice(true)
            .build()
        manager.associate(
            request,
            context.mainExecutor,
            object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(intentSender: IntentSender) = askUser(intentSender)

                override fun onAssociationCreated(associationInfo: AssociationInfo) {
                    // Not in unlink, because the user can also unlink in Android's own settings.
                    prefs.edit { remove(address) }
                    observe(associationInfo)
                    refresh()
                    onLinked()
                }

                override fun onFailure(error: CharSequence?) {
                    // Also when the user says no.
                    Log.w(TAG, "Not linked: $error")
                }
            }
        )
    }

    fun unlink(address: String) {
        associations().filter { it.address == address }.forEach { manager.disassociate(it.id) }
        refresh()
    }

    /** Keeps the names of linked devices for when Bluetooth is off. */
    fun remember(paired: List<PairedDevice>) {
        prefs.edit {
            for (device in paired) {
                if (devices.value.none { it.address == device.address }) continue
                putString(NAME + device.address, device.name)
                putString(KIND + device.address, device.kind.name)
            }
        }
        refresh()
    }

    fun setSoundsOnPhone(address: String, value: Boolean) {
        prefs.edit { putBoolean(address, value) }
        refresh()
    }

    /** Asks Android to wake the app when a linked device connects. Repeating it is harmless. */
    fun observeAll() = associations().forEach(::observe)

    private fun observe(association: AssociationInfo) = manager.startObservingDevicePresence(
        ObservingDevicePresenceRequest.Builder().setAssociationId(association.id).build()
    )

    private fun refresh() {
        mutableDevices.value = read()
    }

    private fun read() = associations().mapNotNull { it.address }.distinct().map {
        LinkedDevice(
            address = it,
            name = prefs.getString(NAME + it, null),
            kind = DeviceKind.entries.find { kind -> kind.name == prefs.getString(KIND + it, null) }
                ?: DeviceKind.SPEAKER,
            // Someone links a device because they want the sounds on the phone.
            soundsOnPhone = prefs.getBoolean(it, true)
        )
    }

    private fun associations(): List<AssociationInfo> = manager.myAssociations

    private val AssociationInfo.address: String?
        get() = deviceMacAddress?.let { normalizedAddress(it.toString()) }

    private companion object {
        const val TAG = "LinkedDevices"
        const val NAME = "name "
        const val KIND = "kind "
    }
}
