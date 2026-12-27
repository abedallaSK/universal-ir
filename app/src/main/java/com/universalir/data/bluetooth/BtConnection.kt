package com.universalir.data.bluetooth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class BtPhase {
    /** Android older than 9, no Bluetooth, or the phone maker removed the feature. */
    UNSUPPORTED,
    NEEDS_PERMISSION, BLUETOOTH_OFF, STARTING,
    /** Android didn't let the app become a Bluetooth remote this time (another app is one, or Bluetooth is restarting). */
    FAILED,
    READY, CONNECTING, CONNECTED,
}

/** [likely] = a TV, box, computer, phone or tablet; false for headphones, watches and other things that can't be controlled. */
data class BtHost(val address: String, val name: String, val likely: Boolean = true)

data class BtState(
    val phase: BtPhase = BtPhase.STARTING,
    val hosts: List<BtHost> = emptyList(),
    val host: BtHost? = null,
    /** Goes up each time a connection the user asked for failed. */
    val failures: Int = 0,
)

enum class PortStatus { UNSUPPORTED, NEEDS_PERMISSION, OFF, OK }

/** What Android's Bluetooth does for the remote. Every call may take a while, so [BtConnection] makes them on its own thread. */
interface HidPort {
    fun status(): PortStatus
    /** Starts listening for Bluetooth being switched and devices being paired. */
    fun watch(events: HidEvents)
    fun unwatch()
    /** Asks for the HID service; [HidEvents.service] follows. False when the phone doesn't have it. */
    fun open(events: HidEvents): Boolean
    /** Registers as mouse, keyboard and remote; [HidEvents.registered] follows. False when refused at once. */
    fun register(): Boolean
    fun hosts(): List<BtHost>
    /** False when refused at once, else [HidEvents.connection] follows. */
    fun connect(address: String): Boolean
    fun disconnect(address: String)
    fun send(address: String, report: Int, data: ByteArray): Boolean
    fun close()
}

enum class LinkState { CONNECTED, CONNECTING, DISCONNECTED }

interface HidEvents {
    fun service(available: Boolean)
    fun registered(ok: Boolean)
    fun connection(host: BtHost, state: LinkState)
    fun paired(host: BtHost)
    fun adapterChanged()
}

/**
 * The connection logic of the Bluetooth remote, without Android: start → register → connect, with time limits and retries,
 * so no step can wait forever. Everything runs in [scope], which must be single-threaded.
 */
class BtConnection(
    private val port: HidPort,
    private val scope: CoroutineScope,
    private val lastHost: () -> String?,
    private val saveLastHost: (String) -> Unit,
) : HidEvents {
    private val _state = MutableStateFlow(BtState())
    val state = _state.asStateFlow()

    private var active = false
    private var opened = false
    private var ready = false
    private var connected: BtHost? = null
    private var attempt: Pair<BtHost, CompletableDeferred<Boolean>>? = null
    private var starting: Job? = null
    private var connecting: Job? = null
    private var stopping: Job? = null

    /** The remote's screen is in front. Also called again after a permission or a system dialog. */
    fun start() = run { begin() }

    /**
     * The screen left the front. A rotation, a system dialog or a quick look at another app must not drop the connection, so
     * it is given up after a moment.
     */
    fun stop() = run {
        stopping?.cancel()
        stopping = scope.launch { delay(STOP_AFTER_MS); active = false; port.unwatch(); shutdown(); _state.value = BtState() }
    }

    fun connect(host: BtHost) = run { connectTo(host, byUser = true) }

    fun disconnect() = run {
        connecting?.cancel(); attempt = null
        val h = connected ?: _state.value.host
        if (h != null) port.disconnect(h.address)
        connected = null
        set(if (ready) BtPhase.READY else BtPhase.STARTING)
    }

    fun send(report: Int, data: ByteArray): Boolean = connected?.let { port.send(it.address, report, data) } == true

    private fun run(block: suspend () -> Unit) { scope.launch { block() } }

    private fun begin() {
        stopping?.cancel()
        if (!active) { active = true; port.watch(this) }
        when (port.status()) {
            PortStatus.UNSUPPORTED -> { shutdown(); set(BtPhase.UNSUPPORTED) }
            PortStatus.NEEDS_PERMISSION -> { shutdown(); set(BtPhase.NEEDS_PERMISSION) }
            PortStatus.OFF -> { shutdown(); set(BtPhase.BLUETOOTH_OFF) }
            PortStatus.OK -> when {
                ready -> refresh()
                starting?.isActive == true -> Unit
                else -> open()
            }
        }
    }

    /** Asks for the service and registers; a second try helps right after Bluetooth was switched on. */
    private fun open() {
        set(BtPhase.STARTING)
        starting = scope.launch {
            repeat(2) {
                port.close()
                opened = port.open(this@BtConnection)
                if (!opened) return@launch set(BtPhase.UNSUPPORTED)
                delay(REGISTER_LIMIT_MS) // registered() ends this
            }
            shutdown(); set(BtPhase.FAILED)
        }
    }

    override fun service(available: Boolean) = run {
        if (!opened) return@run
        if (available) port.register() // a refusal is retried by open()
        else { lost(); if (active) open() }
    }

    override fun registered(ok: Boolean) = run {
        if (!opened) return@run
        if (!ok) {
            // Android also reports "not registered" before the first registration; only losing one matters.
            if (ready) { lost(); if (active) { delay(RETRY_MS); if (active && !ready) open() } }
            return@run
        }
        if (ready) return@run
        ready = true
        starting?.cancel()
        set(BtPhase.READY)
        refresh()
        // Go straight back to the device used last time. It may simply be off, so a failure here is not reported.
        val last = lastHost()
        _state.value.hosts.firstOrNull { it.address == last }?.let { h -> delay(SETTLE_MS); if (ready && connected == null && attempt == null) connectTo(h, byUser = false) }
    }

    override fun connection(host: BtHost, state: LinkState) = run {
        if (!opened) return@run
        when (state) {
            LinkState.CONNECTED -> {
                connected = host
                saveLastHost(host.address)
                val mine = attempt?.takeIf { it.first.address == host.address }?.second
                if (mine == null) { connecting?.cancel(); attempt = null }
                _state.update { it.copy(phase = BtPhase.CONNECTED, host = host) }
                mine?.complete(true)
                refresh()
            }
            LinkState.CONNECTING -> if (connected == null) _state.update { it.copy(phase = BtPhase.CONNECTING, host = host) }
            LinkState.DISCONNECTED -> {
                val mine = attempt?.takeIf { it.first.address == host.address }?.second
                if (connected?.address == host.address) connected = null
                if (mine != null) mine.complete(false) else if (connected == null && attempt == null && ready) set(BtPhase.READY)
            }
        }
    }

    /** Just paired on the TV or the phone. Many TVs wait for the remote to connect. */
    override fun paired(host: BtHost) = run {
        refresh()
        if (!host.likely) return@run
        delay(AFTER_PAIRING_MS)
        if (ready && connected == null && attempt == null) connectTo(host, byUser = false)
    }

    override fun adapterChanged() = run { if (active) begin() }

    private fun connectTo(host: BtHost, byUser: Boolean) {
        if (!ready || connected?.address == host.address) return
        connecting?.cancel()
        connecting = scope.launch {
            connected?.let { old -> port.disconnect(old.address); connected = null; delay(SETTLE_MS) } // one device at a time
            _state.update { it.copy(phase = BtPhase.CONNECTING, host = host) }
            repeat(2) { n ->
                val answer = CompletableDeferred<Boolean>()
                attempt = host to answer
                val ok = if (port.connect(host.address)) withTimeoutOrNull(CONNECT_LIMIT_MS) { answer.await() } else false
                attempt = null
                if (ok == true) return@launch
                if (ok == null) { port.disconnect(host.address); return@launch gaveUp(byUser) } // no answer at all: it is off or away
                if (n == 0) delay(RETRY_MS)
            }
            gaveUp(byUser)
        }
    }

    private fun gaveUp(byUser: Boolean) {
        if (connected != null) return
        set(BtPhase.READY)
        if (byUser) _state.update { it.copy(failures = it.failures + 1) }
    }

    /** The registration is gone, and with it the connection. */
    private fun lost() {
        connecting?.cancel(); attempt = null; connected = null; ready = false
        set(BtPhase.STARTING)
    }

    private fun shutdown() {
        starting?.cancel(); connecting?.cancel()
        attempt = null; ready = false
        if (opened) { connected?.let { port.disconnect(it.address) }; port.close() }
        connected = null; opened = false
    }

    private fun refresh() { val list = port.hosts(); _state.update { it.copy(hosts = list) } }

    private fun set(p: BtPhase) = _state.update { it.copy(phase = p, host = if (p == BtPhase.CONNECTED || p == BtPhase.CONNECTING) it.host else null) }

    companion object {
        const val STOP_AFTER_MS = 2_500L
        const val REGISTER_LIMIT_MS = 4_000L
        const val CONNECT_LIMIT_MS = 12_000L
        const val RETRY_MS = 900L
        const val SETTLE_MS = 400L
        const val AFTER_PAIRING_MS = 2_000L
    }
}
