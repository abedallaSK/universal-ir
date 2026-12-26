package com.universalir.ir

import com.universalir.ir.protocol.EncodeResult
import com.universalir.ir.protocol.ProtocolRegistry
import com.universalir.ir.protocol.ac.AcState
import com.universalir.ir.protocol.ac.SwingMode
import com.universalir.ir.protocol.ac.VanePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcVaneTest {
    private fun bytes(id: String, s: AcState): List<Int> =
        (ProtocolRegistry.ac(id)!!.encodeCompleteState(s, null) as EncodeResult.Success).payloads.single().split(' ').map { it.toInt(16) }

    private val on = AcState(power = true)

    @Test
    fun greeSendsBladePositionsTwoToSix() {
        VanePosition.entries.forEachIndexed { i, v ->
            val b = bytes("gree64", on.copy(verticalSwing = SwingMode.POSITION, vane = v))
            assertEquals(2 + i, b[4]); assertEquals(0, b[0] and 0x40)
        }
        assertEquals(1, bytes("gree64", on.copy(verticalSwing = SwingMode.AUTO))[4])
        assertEquals(0, bytes("gree64", on)[4])
    }

    @Test
    fun electraSendsBladePositionsOneToFive() {
        VanePosition.entries.forEachIndexed { i, v -> assertEquals(1 + i, bytes("electra_ac104", on.copy(verticalSwing = SwingMode.POSITION, vane = v))[1] and 7) }
        assertEquals(0, bytes("electra_ac104", on.copy(verticalSwing = SwingMode.AUTO))[1] and 7)
        assertEquals(7, bytes("electra_ac104", on)[1] and 7)
    }

    @Test
    fun aPositionWithoutABladeValueOrOnAnotherProtocolIsRefused() {
        assertTrue(ProtocolRegistry.ac("gree64")!!.encodeCompleteState(on.copy(verticalSwing = SwingMode.POSITION), null) is EncodeResult.Failure)
        assertTrue(ProtocolRegistry.ac("tadiran64")!!.encodeCompleteState(on.copy(verticalSwing = SwingMode.POSITION, vane = VanePosition.LOW), null) is EncodeResult.Failure)
    }

    @Test
    fun coolixBladeStepIsSentOnce() {
        val p = ProtocolRegistry.ac("coolix24")!!
        val step = (p.encodeExtra("vane_step", on) as EncodeResult.Success).transmission.messages.single().pattern
        val swing = (p.encodeExtra("swing_toggle", on) as EncodeResult.Success).transmission.messages.single().pattern
        assertEquals(1, step.frameStarts.size); assertEquals(2, swing.frameStarts.size)
    }
}
