package io.github.timoke.phonetest

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.ComponentName
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

/** Throwaway test screen: plain buttons and a log, no design. */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var column: LinearLayout
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        label("Setup")
        button("1. Allow Bluetooth and notifications") {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS), 0,
            )
        }
        button("2. Allow notification access") {
            startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(this, SoundListener::class.java).flattenToString(),
                ),
            )
        }
        button("3. Only if the log asks: Do Not Disturb access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }

        label("Test A: sound on the phone speaker")
        usagePicker()
        button("Play sound now") { playTestSound() }

        label("Test B: mute and replay")
        button("Routing on") { RoutingService.start(this, "button") }
        button("Routing off") { RoutingService.stop(this) }
        button("Send test notification in 10 seconds") {
            TestLog.add(this, "Test notification coming in 10 seconds")
            main.postDelayed(::sendTestNotification, 10_000)
        }

        label("Test C: start automatically")
        button("Link a Bluetooth device") { chooseDevice() }

        label("Log")
        button("Share log") {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, TestLog.read(this))
            startActivity(Intent.createChooser(send, null))
        }
        button("Clear log") { TestLog.clear(this) }
        log = TextView(this).apply { setTextIsSelectable(true) }
        column.addView(log)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val side = (16 * resources.displayMetrics.density).toInt()
                view.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    override fun onStart() {
        super.onStart()
        TestLog.onChange = ::showLog
        showLog()
        // Routing is off but a volume is still saved: the app was killed before it could restore.
        if (!RoutingService.running) NotificationVolume.restore(this)
    }

    override fun onStop() {
        TestLog.onChange = null
        super.onStop()
    }

    private fun showLog() {
        log.text = TestLog.read(this).lines().asReversed().joinToString("\n").trim()
    }

    private fun playTestSound() {
        SpeakerPlayer.play(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), "test sound")
    }

    private fun sendTestNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(TEST_CHANNEL, "Test notifications", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.notify(
            TEST_NOTIFICATION,
            Notification.Builder(this, TEST_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Test notification")
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun chooseDevice() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            TestLog.add(this, "Use button 1 first")
            return
        }
        val devices = getSystemService(BluetoothManager::class.java).adapter?.bondedDevices.orEmpty().toList()
        if (devices.isEmpty()) {
            TestLog.add(this, "No paired devices found. Is Bluetooth on?")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Link a paired device")
            .setItems(devices.map { it.name ?: "Unnamed device" }.toTypedArray()) { _, index -> link(devices[index]) }
            .show()
    }

    private fun link(device: BluetoothDevice) {
        val manager = getSystemService(CompanionDeviceManager::class.java)
        val known = manager.myAssociations.firstOrNull {
            it.deviceMacAddress?.toString().equals(device.address, ignoreCase = true)
        }
        if (known != null) {
            observe(manager, known)
            return
        }
        // Android only offers already paired devices when asked for a single one by its address.
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(device.address).build())
            .setSingleDevice(true)
            .build()
        manager.associate(
            request,
            mainExecutor,
            object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(intentSender: IntentSender) {
                    startIntentSenderForResult(intentSender, 0, null, 0, 0, 0)
                }

                override fun onAssociationCreated(associationInfo: AssociationInfo) = observe(manager, associationInfo)

                override fun onFailure(error: CharSequence?) {
                    TestLog.add(this@MainActivity, "FAILED to link the device: $error")
                }
            },
        )
    }

    private fun observe(manager: CompanionDeviceManager, association: AssociationInfo) {
        try {
            manager.startObservingDevicePresence(
                ObservingDevicePresenceRequest.Builder().setAssociationId(association.id).build(),
            )
            TestLog.add(this, "Device linked. Disconnect and reconnect it to test the automatic start")
        } catch (e: Exception) {
            TestLog.add(this, "FAILED to watch the device: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun usagePicker() {
        val names = SpeakerPlayer.usages.keys.toList()
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        spinner.setSelection(names.indexOf(Prefs.usage(this)))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) =
                Prefs.setUsage(this@MainActivity, names[position])

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        column.addView(TextView(this).apply { text = "Play as (decides which volume applies):" })
        column.addView(spinner)
    }

    private fun label(text: String) {
        column.addView(
            TextView(this).apply {
                this.text = text
                textSize = 20f
                setPadding(0, 48, 0, 8)
            },
        )
    }

    private fun button(text: String, action: () -> Unit) {
        column.addView(
            Button(this).apply {
                this.text = text
                isAllCaps = false
                setOnClickListener { action() }
            },
        )
    }

    private companion object {
        const val TEST_CHANNEL = "test"
        const val TEST_NOTIFICATION = 2
    }
}
