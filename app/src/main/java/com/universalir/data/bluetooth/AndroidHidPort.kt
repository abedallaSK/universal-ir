package com.universalir.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.util.concurrent.Executor

/** Android's side of the Bluetooth remote: the HID device profile (Android 9+). Decides nothing; see [BtConnection]. */
@SuppressLint("MissingPermission") // nothing is called before status() says OK, which checks
internal class AndroidHidPort(private val context: Context, private val permissions: List<String>) : HidPort {
    private val adapter: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var receiver: BroadcastReceiver? = null
    private var session: Any? = null // Session; typed loosely so Android 8 never loads the class

    override fun status(): PortStatus {
        val a = adapter
        return when {
            Build.VERSION.SDK_INT < 28 || a == null -> PortStatus.UNSUPPORTED
            permissions.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } -> PortStatus.NEEDS_PERMISSION
            !a.isEnabled -> PortStatus.OFF
            else -> PortStatus.OK
        }
    }

    override fun watch(events: HidEvents) {
        unwatch()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                        BluetoothAdapter.STATE_ON, BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> events.adapterChanged()
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) == BluetoothDevice.BOND_BONDED) {
                        @Suppress("DEPRECATION") // the typed variant crashes on some Android 13 phones
                        i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.let { events.paired(hostOf(it)) }
                    }
                }
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply { addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED) }
        // Only the system may send these two; they come from the Bluetooth process, which needs an exported receiver.
        runCatching { ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_EXPORTED) }.onSuccess { receiver = r }
    }

    override fun unwatch() { receiver?.let { r -> runCatching { context.unregisterReceiver(r) } }; receiver = null }

    override fun open(events: HidEvents): Boolean {
        val a = adapter ?: return false
        if (Build.VERSION.SDK_INT < 28) return false
        return Session(a, events).also { session = it }.open()
    }

    override fun register(): Boolean = Build.VERSION.SDK_INT >= 28 && (session as? Session)?.register() == true

    /** Paired devices, those that can be controlled first. */
    override fun hosts(): List<BtHost> = runCatching { adapter?.bondedDevices.orEmpty().map(::hostOf) }.getOrDefault(emptyList())
        .sortedWith(compareBy({ !it.likely }, { it.name.lowercase() }))

    override fun connect(address: String): Boolean = Build.VERSION.SDK_INT >= 28 && (session as? Session)?.connect(address) == true
    override fun disconnect(address: String) { if (Build.VERSION.SDK_INT >= 28) (session as? Session)?.disconnect(address) }
    override fun send(address: String, report: Int, data: ByteArray): Boolean = Build.VERSION.SDK_INT >= 28 && (session as? Session)?.send(address, report, data) == true
    override fun close() { if (Build.VERSION.SDK_INT >= 28) (session as? Session)?.close(); session = null }

    private fun hostOf(d: BluetoothDevice): BtHost {
        val c = runCatching { d.bluetoothClass }.getOrNull()
        val likely = when (c?.majorDeviceClass) {
            BluetoothClass.Device.Major.WEARABLE, BluetoothClass.Device.Major.PERIPHERAL, BluetoothClass.Device.Major.HEALTH,
            BluetoothClass.Device.Major.IMAGING, BluetoothClass.Device.Major.TOY -> false
            BluetoothClass.Device.Major.AUDIO_VIDEO -> c.deviceClass !in SOUND_ONLY
            else -> true
        }
        return BtHost(d.address, runCatching { d.name }.getOrNull() ?: d.address, likely)
    }

    @RequiresApi(28)
    private inner class Session(private val adapter: BluetoothAdapter, private val events: HidEvents) : BluetoothHidDevice.Callback(), BluetoothProfile.ServiceListener {
        @Volatile private var hid: BluetoothHidDevice? = null
        @Volatile private var closed = false
        private val direct = Executor { it.run() }

        fun open(): Boolean = runCatching { adapter.getProfileProxy(context, this, BluetoothProfile.HID_DEVICE) }.getOrDefault(false)

        fun register(): Boolean {
            val sdp = BluetoothHidDeviceAppSdpSettings("Universal IR", "Remote, mouse and keyboard", "Universal IR", BluetoothHidDevice.SUBCLASS1_COMBO, HidReports.DESCRIPTOR)
            return runCatching { hid?.registerApp(sdp, null, null, direct, this) }.getOrNull() == true
        }

        fun connect(address: String): Boolean = runCatching { hid?.connect(adapter.getRemoteDevice(address)) }.getOrNull() == true
        fun disconnect(address: String) { runCatching { hid?.disconnect(adapter.getRemoteDevice(address)) } }
        fun send(address: String, report: Int, data: ByteArray): Boolean = runCatching { hid?.sendReport(adapter.getRemoteDevice(address), report, data) }.getOrNull() == true

        fun close() {
            closed = true
            val h = hid ?: return
            hid = null
            runCatching { h.unregisterApp() }
            runCatching { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, h) }
        }

        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (closed) { runCatching { adapter.closeProfileProxy(profile, proxy) }; return }
            hid = proxy as? BluetoothHidDevice
            events.service(hid != null)
        }

        override fun onServiceDisconnected(profile: Int) { hid = null; if (!closed) events.service(false) }
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) { if (!closed) events.registered(registered) }

        override fun onConnectionStateChanged(d: BluetoothDevice, state: Int) {
            if (closed) return
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> events.connection(hostOf(d), LinkState.CONNECTED)
                BluetoothProfile.STATE_CONNECTING -> events.connection(hostOf(d), LinkState.CONNECTING)
                BluetoothProfile.STATE_DISCONNECTED -> events.connection(hostOf(d), LinkState.DISCONNECTED)
            }
        }

        override fun onGetReport(d: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val size = when (id.toInt()) { HidReports.MOUSE -> 4; HidReports.KEYBOARD -> 8; HidReports.CONSUMER -> 2; else -> 0 }
            if (size == 0) hid?.reportError(d, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID) else hid?.replyReport(d, type, id, ByteArray(size))
        }

        override fun onSetReport(d: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) { hid?.reportError(d, BluetoothHidDevice.ERROR_RSP_SUCCESS) }
    }

    private companion object {
        val SOUND_ONLY = setOf(
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE, BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_MICROPHONE,
        )
    }
}
