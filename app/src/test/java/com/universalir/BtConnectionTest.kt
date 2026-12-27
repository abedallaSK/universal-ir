package com.universalir

import com.universalir.data.bluetooth.BtConnection
import com.universalir.data.bluetooth.BtHost
import com.universalir.data.bluetooth.BtPhase
import com.universalir.data.bluetooth.HidEvents
import com.universalir.data.bluetooth.HidPort
import com.universalir.data.bluetooth.LinkState
import com.universalir.data.bluetooth.PortStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Bluetooth remote's connection logic against a pretend phone, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class BtConnectionTest {
    private val tv = BtHost("TV", "Living room TV")
    private val pc = BtHost("PC", "Computer")
    private val buds = BtHost("BUDS", "Headphones", likely = false)

    /** Answers like Android: the service and the registration at once unless told otherwise; connections as [onConnect] says. */
    private class FakePort : HidPort {
        var state = PortStatus.OK
        var registers = true
        var paired = listOf<BtHost>()
        var onConnect: (FakePort, BtHost) -> Boolean = { p, h -> p.events!!.connection(h, LinkState.CONNECTED); true }
        var events: HidEvents? = null
        var opened = 0; var isOpen = false; var watching = false
        val connects = mutableListOf<String>(); val disconnects = mutableListOf<String>(); val sent = mutableListOf<String>()
        override fun status() = state
        override fun watch(events: HidEvents) { watching = true; this.events = events }
        override fun unwatch() { watching = false }
        override fun open(events: HidEvents): Boolean { opened++; isOpen = true; events.service(true); return true }
        override fun register(): Boolean { if (registers) events!!.registered(true); return registers }
        override fun hosts() = paired
        override fun connect(address: String): Boolean { connects += address; return onConnect(this, paired.first { it.address == address }) }
        override fun disconnect(address: String) { disconnects += address; events?.connection(BtHost(address, address), LinkState.DISCONNECTED) }
        override fun send(address: String, report: Int, data: ByteArray): Boolean { sent += address; return true }
        override fun close() { isOpen = false }
    }

    private var saved: String? = null
    private fun TestScope.link(port: FakePort) = BtConnection(port, backgroundScope, { saved }, { saved = it })
    private fun BtConnection.phase() = state.value.phase

    @Test fun pairedDeviceConnectsAndIsRemembered() = runTest {
        val port = FakePort().apply { paired = listOf(tv, pc) }
        val link = link(port)
        link.start(); runCurrent()
        assertEquals(BtPhase.READY, link.phase())
        assertFalse(link.send(1, ByteArray(4)))
        link.connect(tv); runCurrent()
        assertEquals(BtPhase.CONNECTED, link.phase()); assertEquals(tv, link.state.value.host); assertEquals("TV", saved)
        assertTrue(link.send(1, ByteArray(4)))
        // Another device: the first is let go.
        link.connect(pc); advanceTimeBy(1_000)
        assertEquals(pc, link.state.value.host); assertEquals(BtPhase.CONNECTED, link.phase()); assertTrue("TV" in port.disconnects)
        link.disconnect(); runCurrent()
        assertEquals(BtPhase.READY, link.phase())
    }

    @Test fun theLastDeviceIsTriedQuietly() = runTest {
        saved = "TV"
        val port = FakePort().apply { paired = listOf(tv); onConnect = { _, _ -> true } } // it is off: no answer
        val link = link(port)
        link.start(); advanceTimeBy(1_000)
        assertEquals(BtPhase.CONNECTING, link.phase())
        advanceTimeBy(13_000)
        assertEquals(BtPhase.READY, link.phase()); assertEquals(0, link.state.value.failures)
        // The same when the user asked for it is an error worth telling.
        link.connect(tv); advanceTimeBy(13_000)
        assertEquals(BtPhase.READY, link.phase()); assertEquals(1, link.state.value.failures)
    }

    @Test fun aRefusalIsTriedOnceMore() = runTest {
        var n = 0
        val port = FakePort().apply { paired = listOf(tv); onConnect = { p, h -> p.events!!.connection(h, if (n++ == 0) LinkState.DISCONNECTED else LinkState.CONNECTED); true } }
        val link = link(port)
        link.start(); runCurrent()
        link.connect(tv); advanceTimeBy(2_000)
        assertEquals(BtPhase.CONNECTED, link.phase()); assertEquals(2, n); assertEquals(0, link.state.value.failures)
    }

    @Test fun registrationThatNeverComesEndsAndCanBeRetried() = runTest {
        val port = FakePort().apply { registers = false }
        val link = link(port)
        link.start(); advanceTimeBy(20_000)
        assertEquals(BtPhase.FAILED, link.phase()); assertEquals(2, port.opened); assertFalse(port.isOpen)
        port.registers = true
        link.start(); runCurrent()
        assertEquals(BtPhase.READY, link.phase())
    }

    @Test fun switchingBluetoothOffAndOnRecovers() = runTest {
        val port = FakePort().apply { paired = listOf(tv) }
        val link = link(port)
        link.start(); runCurrent(); link.connect(tv); runCurrent()
        port.state = PortStatus.OFF; port.events!!.adapterChanged(); runCurrent()
        assertEquals(BtPhase.BLUETOOTH_OFF, link.phase()); assertFalse(link.send(1, ByteArray(4)))
        port.state = PortStatus.OK; port.events!!.adapterChanged(); advanceTimeBy(1_000)
        assertEquals(BtPhase.CONNECTED, link.phase()) // and back to the same TV
    }

    @Test fun aLostRegistrationIsMadeAgain() = runTest {
        val port = FakePort().apply { paired = listOf(tv) }
        val link = link(port)
        link.start(); runCurrent()
        port.events!!.registered(false); runCurrent()
        assertEquals(BtPhase.STARTING, link.phase())
        advanceTimeBy(1_000)
        assertEquals(BtPhase.READY, link.phase())
    }

    @Test fun aShortAbsenceKeepsTheConnection() = runTest {
        val port = FakePort().apply { paired = listOf(tv) }
        val link = link(port)
        link.start(); runCurrent(); link.connect(tv); runCurrent()
        link.stop(); advanceTimeBy(1_000); link.start(); advanceTimeBy(10_000)
        assertEquals(BtPhase.CONNECTED, link.phase()); assertEquals(1, port.opened)
        link.stop(); advanceTimeBy(3_000)
        assertFalse(port.isOpen); assertFalse(port.watching); assertTrue("TV" in port.disconnects)
    }

    @Test fun aNewlyPairedTvIsConnectedButHeadphonesAreNot() = runTest {
        val port = FakePort()
        val link = link(port)
        link.start(); runCurrent()
        port.paired = listOf(buds); port.events!!.paired(buds); advanceTimeBy(5_000)
        assertTrue(port.connects.isEmpty())
        port.paired = listOf(tv, buds); port.events!!.paired(tv); advanceTimeBy(3_000)
        assertEquals(tv, link.state.value.host); assertEquals(BtPhase.CONNECTED, link.phase())
    }

    @Test fun missingPermissionAndUnsupportedPhonesAreSaid() = runTest {
        val port = FakePort().apply { state = PortStatus.NEEDS_PERMISSION }
        val link = link(port)
        link.start(); runCurrent(); assertEquals(BtPhase.NEEDS_PERMISSION, link.phase())
        port.state = PortStatus.UNSUPPORTED
        link.start(); runCurrent(); assertEquals(BtPhase.UNSUPPORTED, link.phase())
    }
}
