package com.universalir.ir

import com.universalir.ir.core.PatternValidator
import com.universalir.ir.format.IrdbCsvImporter
import com.universalir.ir.protocol.EncodeResult
import com.universalir.ir.protocol.consumer.ConsumerProtocols
import com.universalir.ir.protocol.consumer.Kaseikyo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreConsumerProtocolsTest {
    private fun pattern(id: String, address: Long, command: Long) =
        (ConsumerProtocols.byId(id)!!.encode(address, command) as EncodeResult.Success).transmission.messages.single().pattern

    /** LSB-first value of [count] pulse-distance bits whose first mark is at [start]. */
    private fun bits(t: IntArray, start: Int, count: Int, threshold: Int): Long =
        (0 until count).sumOf { i -> if (t[start + 2 * i + 1] > threshold) 1L shl i else 0L }

    @Test
    fun panasonicTvPowerMatchesTheKnownFrame() {
        // Panasonic TV power, published as 40 04 01 00 BC BD (MSB first) = 02 20 80 00 3D BD (LSB first).
        assertEquals(listOf(0x02L, 0x20L, 0x80L, 0x00L, 0x3DL, 0xBDL), Kaseikyo.bytes(0x200280, 0x3D0))
        assertEquals(Triple("Kaseikyo", 0x200280L, 0x3D0L), IrdbCsvImporter.mapIrdb("Panasonic", 128, 0, 61))
        val p = pattern("Kaseikyo", 0x200280, 0x3D0)
        val t = p.timings()
        assertEquals(37_000, p.carrierHz); assertEquals(99, t.size)
        assertEquals(3456, t[0]); assertEquals(1728, t[1])
        assertEquals(0xBD3D00802002L, bits(t, 2, 48, 800))
    }

    @Test
    fun kaseikyoRejectsAWrongParityNibble() {
        assertNull(Kaseikyo.fromBytes(2, 32, 0x81, 0, 61))
        assertNull(IrdbCsvImporter.mapIrdb("Panasonic", 129, 0, 61))
    }

    @Test
    fun jvcRepeatsWithoutHeaderAfterAFixedPeriod() {
        val t = pattern("JVC", 0x03, 0x17).timings()
        assertEquals(35 + 1 + 33, t.size)
        assertEquals(0x1703L, bits(t, 2, 16, 1000))
        assertEquals(0x1703L, bits(t, 36, 16, 1000))
        assertEquals(59_080, t.take(36).sum())
    }

    @Test
    fun sharpAndDenonSendAnInvertedSecondFrame() {
        for ((id, trailer) in listOf("Sharp" to 1L, "Denon" to 0L)) {
            val t = pattern(id, 0x01, 0x16).timings()
            assertEquals(95, t.size)
            assertEquals(0x01L or (0x16L shl 5) or (trailer shl 13), bits(t, 0, 15, 1300))
            assertEquals(0x01L or (0xE9L shl 5) or ((trailer xor 3) shl 13), bits(t, 32, 15, 1300))
        }
    }

    @Test
    fun samsung36HasTheMiddleSpace() {
        val t = pattern("Samsung36", 0xE0400, 0x1E).timings()
        assertEquals(2 + 33 + 1 + 41, t.size)
        assertEquals(4500, t[35])
        assertEquals(0x0400L, bits(t, 2, 16, 1000))
        assertEquals(0xEL or (0x1EL shl 4) or (0xE1L shl 12), bits(t, 36, 20, 1000))
    }

    @Test
    fun giCableChecksumMakesTheNibblesSumToZero() {
        for (command in 0L..255L) {
            val v = bits(pattern("GICable", 5, command).timings(), 2, 16, 3000)
            assertEquals(0L, (0..3).sumOf { (v shr (4 * it)) and 0xF } and 0xF)
        }
    }

    @Test
    fun irdbNamesMapToTheNewProtocols() {
        assertEquals(Triple("RCA", 0xFL, 0x54L), IrdbCsvImporter.mapIrdb("RCA", 15, -1, 0x2A))
        assertEquals(Triple("SamsungExt", 0x0E07L, 2L), IrdbCsvImporter.mapIrdb("NECx2", 7, 14, 2))
        assertEquals(Triple("NEC42", 0x0801L, 9L), IrdbCsvImporter.mapIrdb("Aiwa", 1, 8, 9))
        assertEquals(Triple("Pioneer", 165L, 28L), IrdbCsvImporter.mapIrdb("Pioneer", 165, -1, 28))
        assertNull(IrdbCsvImporter.mapIrdb("Pioneer", 165, 1, 28))
    }

    @Test
    fun rc5xClearsTheFieldBitForBothWaysOfStoringTheCommand() {
        // Flipper stores 0x10 for the signal IRDB calls 80; RC5 0x10 is a different signal.
        assertEquals(pattern("RC5X", 19, 80), pattern("RC5X", 19, 0x10))
        assertTrue(pattern("RC5", 19, 0x10) != pattern("RC5X", 19, 0x10))
    }

    /** The Kotlin encoders must equal the Python ones, which were compared with recordings of real remotes. */
    @Test
    fun encodersMatchTheReferenceVectors() {
        val seen = HashSet<String>()
        javaClass.getResourceAsStream("/protocol-vectors.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            val (id, a, c, carrier, timings) = line.split(" ")
            val p = pattern(id, a.toLong(), c.toLong())
            assertEquals(line.take(40), carrier.toInt(), p.carrierHz)
            assertEquals(line.take(40), timings, p.timings().joinToString(","))
            seen += id
        }
        assertEquals(25, seen.size)
    }

    @Test
    fun irdbNamesMapToTheEuropeanAndCableProtocols() {
        fun map(p: String, d: Long, s: Long, f: Long) = IrdbCsvImporter.mapIrdb(p, d, s, f)
        assertEquals(Triple("Dish", 64L, 5L), map("Dish_Network", 0, 2, 5))
        assertEquals(Triple("Thomson", 2L, 9L), map("Thomson", 2, -1, 9))
        assertEquals(Triple("MCE", 4L or (15L shl 7), 26L), map("MCE", 4, 15, 26))
        assertEquals(Triple("Symphony", 13L, 32L), map("F12", 3, 1, 4))
        assertEquals(Triple("NECext", 0x3085L, 0xF001L), map("Tivo unit=0", 133, 48, 1))
        assertEquals(Triple("Zenith", 4L, 10L), map("Zenith", 5, 1, 10))
        assertNull(map("Zenith", 5, 1, 40)); assertNull(map("Unknown", 1, 1, 1))
    }

    @Test
    fun everyProtocolEncodesItsWholeRangeWithinAndroidLimits() {
        for (p in ConsumerProtocols.all) {
            val maxA = (1L shl p.addressBits) - 1
            val maxC = (1L shl p.commandBits) - 1
            for ((a, c) in listOf(0L to 0L, maxA to maxC, 0L to maxC, maxA to 0L)) {
                val r = p.encode(a, c) as EncodeResult.Success
                assertTrue(p.info.id, PatternValidator.validate(r.transmission.messages.single().pattern).isEmpty())
            }
            assertTrue(p.info.id, p.encode(maxA + 1, 0) is EncodeResult.Failure)
            assertTrue(p.info.id, p.encode(0, maxC + 1) is EncodeResult.Failure)
        }
    }
}
