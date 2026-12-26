package com.universalir.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import com.universalir.data.wifi.TvKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

enum class BtPhase {
    /** Android older than 9, no Bluetooth, or the phone maker removed the feature. */
    UNSUPPORTED,
    NEEDS_PERMISSION, BLUETOOTH_OFF, STARTING, READY, CONNECTING, CONNECTED,
}

data class BtHost(val address: String, val name: String)

data class BtState(val phase: BtPhase = BtPhase.STARTING, val hosts: List<BtHost> = emptyList(), val host: BtHost? = null)

/**
 * Makes this phone a Bluetooth mouse, keyboard and media remote (Android's HID device profile, Android 9+). The TV or computer
 * pairs with the phone like with any Bluetooth mouse; nothing is installed on it. Android allows this only while the app is
 * in front, so the screen calls [start] and [stop].
 */
@Singleton
@SuppressLint("MissingPermission") // every entry point goes through start(), which checks
class BluetoothRemote @Inject constructor(@ApplicationContext private val context: Context) {
    private val _state = MutableStateFlow(BtState())
    val state = _state.asStateFlow()
    private val adapter: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val sendLock = Mutex()
    private var session: Any? = null // Session; typed loosely so Android 8 never loads the class
    private val prefs = context.getSharedPreferences("bluetooth_remote", Context.MODE_PRIVATE)

    val permissions: List<String> = if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE) else emptyList()

    fun start() {
        val a = adapter
        when {
            Build.VERSION.SDK_INT < 28 || a == null -> return set(BtPhase.UNSUPPORTED)
            permissions.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } -> return set(BtPhase.NEEDS_PERMISSION)
            !a.isEnabled -> { stop(); return set(BtPhase.BLUETOOTH_OFF) }
            session != null -> return refreshHosts()
            else -> { set(BtPhase.STARTING); session = Session(a).also { if (!it.open()) { session = null; set(BtPhase.UNSUPPORTED) } } }
        }
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= 28) (session as? Session)?.close()
        session = null
        _state.value = BtState()
    }

    fun connect(host: BtHost) {
        if (Build.VERSION.SDK_INT >= 28) (session as? Session)?.connect(host)
    }

    fun disconnect() {
        if (Build.VERSION.SDK_INT >= 28) (session as? Session)?.disconnect()
    }

    /** Devices the phone is already paired with. */
    fun refreshHosts() {
        val list = runCatching { adapter?.bondedDevices.orEmpty().map(::hostOf).sortedBy { it.name.lowercase() } }.getOrDefault(emptyList())
        _state.update { it.copy(hosts = list) }
    }

    suspend fun press(key: TvKey): Boolean {
        val (id, usage) = HidReports.KEYS[key] ?: return false
        return tap(id, if (id == HidReports.KEYBOARD) HidReports.keyboard(0, usage) else HidReports.consumer(usage))
    }

    suspend fun move(dx: Int, dy: Int): Boolean = sendLock.withLock { HidReports.moves(dx, dy).all { send(HidReports.MOUSE, it) } }
    suspend fun scroll(steps: Int): Boolean = sendLock.withLock { send(HidReports.MOUSE, HidReports.mouse(0, 0, 0, steps)) }
    suspend fun click(right: Boolean = false): Boolean = tap(HidReports.MOUSE, HidReports.mouse(if (right) 2 else 1, 0, 0))

    /** Types [text]; returns the characters a keyboard can't send (letters outside the US layout). */
    suspend fun type(text: String): Set<Char> {
        val skipped = linkedSetOf<Char>()
        for (c in text) {
            val (mod, usage) = HidReports.charKey(c) ?: run { skipped += c; null } ?: continue
            if (!tap(HidReports.KEYBOARD, HidReports.keyboard(mod, usage))) break
        }
        return skipped
    }

    /** Press, a short hold, release. The release is always sent, so a key never stays down. */
    private suspend fun tap(id: Int, down: ByteArray): Boolean = sendLock.withLock {
        val ok = send(id, down)
        try { delay(18) } finally { send(id, ByteArray(down.size)) }
        ok
    }

    private fun send(id: Int, data: ByteArray): Boolean = Build.VERSION.SDK_INT >= 28 && (session as? Session)?.send(id, data) == true

    private fun set(p: BtPhase) = _state.update { it.copy(phase = p, host = if (p == BtPhase.CONNECTED || p == BtPhase.CONNECTING) it.host else null) }
    private fun hostOf(d: BluetoothDevice) = BtHost(d.address, runCatching { d.name }.getOrNull() ?: d.address)

    @RequiresApi(28)
    private inner class Session(private val adapter: BluetoothAdapter) : BluetoothHidDevice.Callback(), BluetoothProfile.ServiceListener {
        private var hid: BluetoothHidDevice? = null
        private var device: BluetoothDevice? = null
        private var closed = false
        private val direct = Executor { it.run() }

        fun open(): Boolean = runCatching { adapter.getProfileProxy(context, this, BluetoothProfile.HID_DEVICE) }.getOrDefault(false)

        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val h = proxy as? BluetoothHidDevice ?: return
            if (closed) { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy); return }
            hid = h
            val sdp = BluetoothHidDeviceAppSdpSettings("Universal IR", "Remote, mouse and keyboard", "Universal IR", BluetoothHidDevice.SUBCLASS1_COMBO, HidReports.DESCRIPTOR)
            if (!runCatching { h.registerApp(sdp, null, null, direct, this) }.getOrDefault(false)) set(BtPhase.UNSUPPORTED)
        }

        override fun onServiceDisconnected(profile: Int) { hid = null; if (!closed) set(BtPhase.STARTING) }

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            if (closed) return
            if (!registered) return set(BtPhase.STARTING)
            set(BtPhase.READY)
            refreshHosts()
            // Go straight back to the device used last time.
            val last = prefs.getString(LAST, null)
            _state.value.hosts.firstOrNull { it.address == last }?.let(::connect)
        }

        override fun onConnectionStateChanged(d: BluetoothDevice, state: Int) {
            if (closed) return
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    device = d
                    prefs.edit().putString(LAST, d.address).apply()
                    _state.update { it.copy(phase = BtPhase.CONNECTED, host = hostOf(d)) }
                    refreshHosts()
                }
                BluetoothProfile.STATE_CONNECTING -> _state.update { it.copy(phase = BtPhase.CONNECTING, host = hostOf(d)) }
                BluetoothProfile.STATE_DISCONNECTED -> if (device == null || device == d) { device = null; set(BtPhase.READY) }
            }
        }

        override fun onGetReport(d: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val size = when (id.toInt()) { HidReports.MOUSE -> 4; HidReports.KEYBOARD -> 8; HidReports.CONSUMER -> 2; else -> 0 }
            if (size == 0) hid?.reportError(d, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID) else hid?.replyReport(d, type, id, ByteArray(size))
        }

        override fun onSetReport(d: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) { hid?.reportError(d, BluetoothHidDevice.ERROR_RSP_SUCCESS) }

        fun connect(host: BtHost) {
            val d = runCatching { adapter.getRemoteDevice(host.address) }.getOrNull() ?: return
            _state.update { it.copy(phase = BtPhase.CONNECTING, host = host) }
            if (!runCatching { hid?.connect(d) }.getOrNull().let { it == true }) set(BtPhase.READY)
        }

        fun disconnect() { device?.let { d -> runCatching { hid?.disconnect(d) } } ?: set(BtPhase.READY) }

        fun send(id: Int, data: ByteArray): Boolean {
            val d = device ?: return false
            return runCatching { hid?.sendReport(d, id, data) }.getOrNull() == true
        }

        fun close() {
            closed = true
            val h = hid ?: return
            runCatching { device?.let(h::disconnect) }
            runCatching { h.unregisterApp() }
            runCatching { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, h) }
            hid = null; device = null
        }
    }

    private companion object { const val LAST = "last_host" }
}
