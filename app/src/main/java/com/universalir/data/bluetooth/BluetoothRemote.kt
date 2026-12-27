package com.universalir.data.bluetooth

import android.Manifest
import android.content.Context
import android.os.Build
import com.universalir.data.wifi.TvKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Makes this phone a Bluetooth mouse, keyboard and media remote (Android's HID device profile, Android 9+). The TV or computer
 * pairs with the phone like with any Bluetooth mouse; nothing is installed on it. Android allows this only while the app is
 * in front, so the screen calls [start] and [stop]. Bluetooth calls can take long, so they all run on one thread of their own.
 */
@Singleton
class BluetoothRemote @Inject constructor(@ApplicationContext private val context: Context) {
    val permissions: List<String> = if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE) else emptyList()

    private val thread by lazy { Executors.newSingleThreadExecutor { Thread(it, "bluetooth-remote").apply { isDaemon = true } }.asCoroutineDispatcher() }
    private val prefs by lazy { context.getSharedPreferences("bluetooth_remote", Context.MODE_PRIVATE) }
    private val link by lazy {
        BtConnection(AndroidHidPort(context, permissions), CoroutineScope(SupervisorJob() + thread),
            lastHost = { prefs.getString(LAST, null) }, saveLastHost = { prefs.edit().putString(LAST, it).apply() })
    }
    private val sendLock = Mutex()

    val state get() = link.state
    fun start() { link.start() }
    fun stop() { link.stop() }
    fun connect(host: BtHost) { link.connect(host) }
    fun disconnect() { link.disconnect() }

    suspend fun press(key: TvKey): Boolean {
        val (id, usage) = HidReports.KEYS[key] ?: return false
        return tap(id, if (id == HidReports.KEYBOARD) HidReports.keyboard(0, usage) else HidReports.consumer(usage))
    }

    suspend fun move(dx: Int, dy: Int): Boolean = sendLock.withLock { withContext(thread) { HidReports.moves(dx, dy).all { link.send(HidReports.MOUSE, it) } } }
    suspend fun scroll(steps: Int): Boolean = sendLock.withLock { withContext(thread) { link.send(HidReports.MOUSE, HidReports.mouse(0, 0, 0, steps)) } }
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

    /** Press, a short hold, release. Finished even when the screen closes, so a key never stays down. */
    private suspend fun tap(id: Int, down: ByteArray): Boolean = sendLock.withLock {
        withContext(thread + NonCancellable) {
            val ok = link.send(id, down)
            delay(18)
            link.send(id, ByteArray(down.size))
            ok
        }
    }

    private companion object { const val LAST = "last_host" }
}
