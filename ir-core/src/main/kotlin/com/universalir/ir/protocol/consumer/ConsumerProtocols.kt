package com.universalir.ir.protocol.consumer

import com.universalir.ir.core.Bits
import com.universalir.ir.core.IrPattern
import com.universalir.ir.core.IrTransmission
import com.universalir.ir.core.TimingBuilder
import com.universalir.ir.protocol.DeviceCategory
import com.universalir.ir.protocol.EncodeResult
import com.universalir.ir.protocol.IrProtocol
import com.universalir.ir.protocol.ProtocolInfo
import com.universalir.ir.protocol.SourceRef
import com.universalir.ir.protocol.VerificationLevel

/**
 * Discrete-command protocols used by TVs, set-top boxes, audio gear, projectors and fans.
 * Address/command semantics follow the Flipper Zero `.ir` "parsed" convention so imported files
 * map 1:1; IRDB's (device, subdevice, function) is converted in the IRDB importer.
 */
interface ConsumerProtocol : IrProtocol {
    val addressBits: Int
    val commandBits: Int
    fun encode(address: Long, command: Long): EncodeResult

    fun checkRange(address: Long, command: Long): List<String> {
        val issues = mutableListOf<String>()
        if (address < 0 || address >= (1L shl addressBits)) issues += "Address 0x${address.toString(16)} exceeds $addressBits bits."
        if (command < 0 || command >= (1L shl commandBits)) issues += "Command 0x${command.toString(16)} exceeds $commandBits bits."
        return issues
    }
}

private val consumerCategories = setOf(
    DeviceCategory.TELEVISION, DeviceCategory.TV_BOX, DeviceCategory.AUDIO,
    DeviceCategory.PROJECTOR, DeviceCategory.FAN, DeviceCategory.LIGHT, DeviceCategory.MEDIA_PLAYER, DeviceCategory.HEATER, DeviceCategory.OTHER,
)

private val arduinoIrRemote = SourceRef("Arduino-IRremote", "https://github.com/Arduino-IRremote/Arduino-IRremote", "MIT", "Protocol timing reference")
private val irEsp = SourceRef("IRremoteESP8266", "https://github.com/crankyoldgit/IRremoteESP8266", "LGPL-2.1", "Protocol timing reference")

private fun consumerInfo(id: String, name: String, carrier: Int, frame: String, evidence: String) = ProtocolInfo(
    id = id, displayName = name, deviceCategories = consumerCategories, carrierHz = carrier,
    frameDescription = frame, completeState = false, sources = listOf(arduinoIrRemote, irEsp),
    verification = VerificationLevel.WAVEFORM_VALIDATED, evidence = listOf(evidence),
)

private fun success(pattern: IrPattern, payload: String, summary: String) =
    EncodeResult.Success(IrTransmission.single(pattern, summary), listOf(payload), summary)

/** NEC family: 9000/4500 header, 560 us marks, LSB first, 32 data bits. */
abstract class NecLike(
    final override val addressBits: Int,
    final override val commandBits: Int,
    private val hdrMark: Int,
    private val hdrSpace: Int,
) : ConsumerProtocol {
    protected abstract fun dataBits(address: Long, command: Long): Long

    override fun encode(address: Long, command: Long): EncodeResult {
        val issues = checkRange(address, command)
        if (issues.isNotEmpty()) return EncodeResult.Failure(issues)
        val data = dataBits(address, command)
        val b = TimingBuilder().beginFrame().mark(hdrMark).space(hdrSpace)
        b.pulseDistanceBits(Bits.lsbFirst(data, 32), 560, 1690, 560)
        b.mark(560)
        return success(b.build(38_000), "%08X".format(data), "${info.id} a=0x${address.toString(16)} c=0x${command.toString(16)}")
    }
}

/** NEC: 8-bit address and command, each followed by its inverse. */
object NecProtocol : NecLike(8, 8, 9000, 4500) {
    override val info = consumerInfo("NEC", "NEC", 38_000, "9000/4500, addr, ~addr, cmd, ~cmd, LSB first", "Matches NEC reference timings (Arduino-IRremote / IRremoteESP8266 sendNEC).")
    override fun dataBits(address: Long, command: Long) =
        address or ((address xor 0xFF) shl 8) or (command shl 16) or ((command xor 0xFF) shl 24)
}

/** NEC extended: 16-bit address; 16-bit command carried verbatim (Flipper stores cmd and ~cmd). */
object NecExtProtocol : NecLike(16, 16, 9000, 4500) {
    override val info = consumerInfo("NECext", "NEC extended", 38_000, "9000/4500, 16-bit address, 16-bit command, LSB first", "Same timings as NEC.")
    override fun dataBits(address: Long, command: Long) = address or (command shl 16)
}

/** Samsung32: 4500/4500 header, address sent twice, command and its inverse. */
object Samsung32Protocol : NecLike(8, 8, 4500, 4500) {
    override val info = consumerInfo("Samsung32", "Samsung 32-bit", 38_000, "4500/4500, addr, addr, cmd, ~cmd, LSB first", "Matches IRremoteESP8266 sendSAMSUNG timing.")
    override fun dataBits(address: Long, command: Long) =
        address or (address shl 8) or (command shl 16) or ((command xor 0xFF) shl 24)
}

/** Sony SIRC 12/15/20: 40 kHz, 2400/600 header, LSB first, frame repeated 3× every 45 ms. */
class SircProtocol(private val variant: Int) : ConsumerProtocol {
    override val addressBits = when (variant) { 12 -> 5; 15 -> 8; else -> 13 }
    override val commandBits = 7
    override val info = consumerInfo(
        if (variant == 12) "SIRC" else "SIRC$variant", "Sony SIRC $variant-bit", 40_000,
        "2400/600 header, 1 = 1200 mark, 0 = 600 mark, 600 space, 7-bit command then address, 3 frames / 45 ms",
        "Matches Sony SIRC reference timings.",
    )

    override fun encode(address: Long, command: Long): EncodeResult {
        val issues = checkRange(address, command)
        if (issues.isNotEmpty()) return EncodeResult.Failure(issues)
        val b = TimingBuilder()
        repeat(3) { r ->
            b.beginFrame()
            var frameUs = 0
            fun mark(us: Int) { b.mark(us); frameUs += us }
            fun space(us: Int) { b.space(us); frameUs += us }
            mark(2400); space(600)
            val bits = Bits.lsbFirst(command, 7) + Bits.lsbFirst(address, addressBits)
            bits.forEachIndexed { i, bit ->
                mark(if (bit) 1200 else 600)
                if (i < bits.lastIndex) space(600)
            }
            if (r < 2) space(45_000 - frameUs)
        }
        return success(b.build(40_000), "cmd=%02X addr=%X".format(command, address), "${info.id} a=0x${address.toString(16)} c=0x${command.toString(16)}")
    }
}

/** Philips RC5 / RC5X: 36 kHz, Manchester, 889 us half bits, 1 = space→mark. */
class Rc5Protocol(private val extended: Boolean) : ConsumerProtocol {
    override val addressBits = 5
    override val commandBits = if (extended) 7 else 6
    override val info = consumerInfo(
        if (extended) "RC5X" else "RC5", if (extended) "Philips RC5X" else "Philips RC5", 36_000,
        "2 start bits, toggle, 5 address, 6 command bits, Manchester 889 us", "Matches RC5 reference timings.",
    )

    override fun encode(address: Long, command: Long): EncodeResult {
        val issues = checkRange(address, command)
        if (issues.isNotEmpty()) return EncodeResult.Failure(issues)
        // RC5X always clears the field (second start) bit. Flipper files store RC5X commands without it (0..63), IRDB as 64..127.
        val field = if (extended) 0 else 1
        val bits = listOf(true, field == 1, false) + Bits.msbFirst(address, 5) + Bits.msbFirst(command and 0x3F, 6)
        val b = TimingBuilder().beginFrame()
        for (bit in bits) if (bit) b.space(889).mark(889) else b.mark(889).space(889)
        return success(b.build(36_000), bits.joinToString("") { if (it) "1" else "0" }, "${info.id} a=$address c=$command")
    }
}

/** Philips RC6 mode 0: 36 kHz, 444 us unit, leader 2666/889, 1 = mark→space. */
object Rc6Protocol : ConsumerProtocol {
    override val addressBits = 8
    override val commandBits = 8
    override val info = consumerInfo("RC6", "Philips RC6 mode 0", 36_000, "Leader 2666/889, start 1, mode 000, double-width toggle, 8 address, 8 command", "Matches RC6 reference timings.")

    override fun encode(address: Long, command: Long): EncodeResult {
        val issues = checkRange(address, command)
        if (issues.isNotEmpty()) return EncodeResult.Failure(issues)
        val b = TimingBuilder().beginFrame().mark(2666).space(889)
        fun bit(v: Boolean, unit: Int) { if (v) b.mark(unit).space(unit) else b.space(unit).mark(unit) }
        bit(true, 444)
        repeat(3) { bit(false, 444) }
        bit(false, 889)
        (Bits.msbFirst(address, 8) + Bits.msbFirst(command, 8)).forEach { bit(it, 444) }
        return success(b.build(36_000), "a=%02X c=%02X".format(address, command), "RC6 a=$address c=$command")
    }
}

/** One pulse-distance frame: optional header, bits, closing mark. */
private fun TimingBuilder.pdFrame(header: Pair<Int, Int>?, bits: List<Boolean>, mark: Int, zero: Int, one: Int): TimingBuilder {
    beginFrame()
    if (header != null) mark(header.first).space(header.second)
    pulseDistanceBits(bits, mark, one, zero)
    return mark(mark)
}

/** A discrete-command protocol whose whole waveform is written by [write] after the range check. */
class PulseProtocol(
    id: String, name: String, frame: String, evidence: String,
    private val carrierHz: Int,
    override val addressBits: Int,
    override val commandBits: Int,
    private val write: TimingBuilder.(address: Long, command: Long) -> Unit,
) : ConsumerProtocol {
    override val info = consumerInfo(id, name, carrierHz, frame, evidence)

    override fun encode(address: Long, command: Long): EncodeResult {
        val issues = checkRange(address, command)
        if (issues.isNotEmpty()) return EncodeResult.Failure(issues)
        val b = TimingBuilder()
        b.write(address, command)
        return success(b.build(carrierHz), "a=%X c=%X".format(address, command), "${info.id} a=0x${address.toString(16)} c=0x${command.toString(16)}")
    }
}

private const val IRP = "Timings from the published IRP notation (IrpTransmogrifier protocol list)."

/** NEC with 13-bit address (used by Aiwa and others): 42 data bits. */
val Nec42Protocol = PulseProtocol("NEC42", "NEC 42-bit (Aiwa)", "9000/4500, 13-bit addr, ~addr, cmd, ~cmd, LSB first", IRP, 38_000, 13, 8) { a, c ->
    pdFrame(9000 to 4500, Bits.lsbFirst(a or ((a xor 0x1FFF) shl 13) or (c shl 26) or ((c xor 0xFF) shl 34), 42), 560, 560, 1690)
}

/** Samsung header with two different address bytes (NECx with a subdevice). */
val SamsungExtProtocol = PulseProtocol("SamsungExt", "Samsung 32-bit, 16-bit address (NECx)", "4500/4500, 16-bit addr, cmd, ~cmd, LSB first", IRP, 38_000, 16, 8) { a, c ->
    pdFrame(4500 to 4500, Bits.lsbFirst(a or (c shl 16) or ((c xor 0xFF) shl 24), 32), 560, 560, 1690)
}

/** Samsung36 (Blu-ray players, soundbars): 16 bits, a 4.5 ms space, then 4 address bits, command and its inverse. */
val Samsung36Protocol = PulseProtocol("Samsung36", "Samsung 36-bit", "4500/4500, 16 addr bits, 560/4500, 4 addr bits, cmd, ~cmd, LSB first", IRP, 38_000, 20, 8) { a, c ->
    pdFrame(4500 to 4500, Bits.lsbFirst(a and 0xFFFF, 16), 560, 560, 1690).space(4500)
    pulseDistanceBits(Bits.lsbFirst((a shr 16) or (c shl 4) or ((c xor 0xFF) shl 12), 20), 560, 1690, 560)
    mark(560)
}

/** Kaseikyo (Panasonic, Denon, JVC, Sharp, Mitsubishi…): 48 bits with a vendor id, parity and checksum. */
object Kaseikyo {
    /** Six frame bytes for a Flipper-style address (id 2 bits, vendor 16, genre1 4, genre2 4) and 10-bit command. */
    fun bytes(address: Long, command: Long): List<Long> {
        val v1 = (address shr 8) and 0xFF
        val v2 = (address shr 16) and 0xFF
        val x = v1 xor v2
        val b2 = ((x xor (x shr 4)) and 0xF) or (((address shr 4) and 0xF) shl 4)
        val b3 = (address and 0xF) or ((command and 0xF) shl 4)
        val b4 = (((address shr 24) and 3) shl 6) or (command shr 4)
        return listOf(v1, v2, b2, b3, b4, b2 xor b3 xor b4)
    }

    /** The inverse of [bytes] for a frame given as vendor bytes and three data bytes; null when its parity nibble differs. */
    fun fromBytes(v1: Long, v2: Long, b2: Long, b3: Long, b4: Long): Pair<Long, Long>? {
        if (listOf(v1, v2, b2, b3, b4).any { it !in 0..255 }) return null
        val address = (v1 shl 8) or (v2 shl 16) or ((b2 shr 4) shl 4) or (b3 and 0xF) or ((b4 shr 6) shl 24)
        val command = (b3 shr 4) or ((b4 and 0x3F) shl 4)
        return (address to command).takeIf { bytes(address, command)[2] == b2 }
    }
}

val KaseikyoProtocol = PulseProtocol("Kaseikyo", "Kaseikyo (Panasonic)", "3456/1728, 48 bits LSB first: vendor, parity, address, command, checksum", IRP, 37_000, 26, 10) { a, c ->
    pdFrame(3456 to 1728, Kaseikyo.bytes(a, c).flatMap { Bits.lsbFirst(it, 8) }, 432, 432, 1296)
}

/** JVC: header once, then address and command repeated without a header. */
val JvcProtocol = PulseProtocol("JVC", "JVC", "8432/4216, addr, cmd, LSB first; repeated once without header", IRP, 38_000, 8, 8) { a, c ->
    val bits = Bits.lsbFirst(a or (c shl 8), 16)
    pdFrame(8432 to 4216, bits, 527, 527, 1581)
    // First frame starts 59.08 ms before the second.
    space(59_080 - (8432 + 4216 + 17 * 527 + bits.sumOf { bit -> (if (bit) 1581 else 527).toInt() }))
    pdFrame(null, bits, 527, 527, 1581)
}

val PioneerProtocol = PulseProtocol("Pioneer", "Pioneer", "8500/4225, addr, ~addr, cmd, ~cmd, LSB first, sent twice", IRP, 40_000, 8, 8) { a, c ->
    val bits = Bits.lsbFirst(a or ((a xor 0xFF) shl 8) or (c shl 16) or ((c xor 0xFF) shl 24), 32)
    pdFrame(8500 to 4225, bits, 500, 500, 1500).space(26_000)
    pdFrame(8500 to 4225, bits, 500, 500, 1500)
}

/** Sharp and Denon: 15 bits without a header, then the same address with the rest inverted. */
private fun sharpLike(id: String, name: String, trailer: Long) =
    PulseProtocol(id, name, "264 us marks, 792/1848 spaces, 5-bit addr, 8-bit cmd, 2-bit trailer; inverted frame follows", IRP, 38_000, 5, 8) { a, c ->
        val plain = Bits.lsbFirst(a or (c shl 5) or (trailer shl 13), 15)
        val inverted = Bits.lsbFirst(a or ((c xor 0xFF) shl 5) or ((trailer xor 3) shl 13), 15)
        pdFrame(null, plain, 264, 792, 1848).space(43_560)
        pdFrame(null, inverted, 264, 792, 1848).space(43_560)
        pdFrame(null, plain, 264, 792, 1848)
    }

val SharpProtocol = sharpLike("Sharp", "Sharp 15-bit", 1)
val DenonProtocol = sharpLike("Denon", "Denon 15-bit", 0)

val MitsubishiProtocol = PulseProtocol("Mitsubishi", "Mitsubishi 16-bit", "300 us marks, 900/2100 spaces, addr, cmd, LSB first, sent twice", IRP, 33_000, 8, 8) { a, c ->
    val bits = Bits.lsbFirst(a or (c shl 8), 16)
    pdFrame(null, bits, 300, 900, 2100).space(24_000)
    pdFrame(null, bits, 300, 900, 2100)
}

/** RCA: values are stored in the order the bits are sent (as Flipper does). */
private fun rca(id: String, name: String, carrier: Int) =
    PulseProtocol(id, name, "3680/3680, 4-bit addr, cmd, ~addr, ~cmd, sent twice", IRP, carrier, 4, 8) { a, c ->
        val bits = Bits.lsbFirst(a or (c shl 4) or ((a xor 0xF) shl 12) or ((c xor 0xFF) shl 16), 24)
        pdFrame(3680 to 3680, bits, 460, 920, 1840).space(7_360)
        pdFrame(3680 to 3680, bits, 460, 920, 1840)
    }

val RcaProtocol = rca("RCA", "RCA", 58_000)
val Rca38Protocol = rca("RCA38", "RCA (38 kHz)", 38_700)

/** 12-bit fan / cooler / heater remotes: pulse width, MSB first, three frames. */
val SymphonyProtocol = PulseProtocol("Symphony", "12-bit fan / heater", "1 = 1250/420, 0 = 420/1250, 12 bits MSB first, 3 frames", "Timings from public captures of these remotes.", 38_000, 4, 8) { a, c ->
    val bits = Bits.msbFirst((a shl 8) or c, 12)
    repeat(3) { r ->
        beginFrame()
        for (bit in bits) if (bit) mark(1250).space(420) else mark(420).space(1250)
        if (r < 2) space(7_000)
    }
}

/** General Instrument / Motorola cable boxes. */
val GiCableProtocol = PulseProtocol("GICable", "G.I. Cable (Motorola boxes)", "8820/4410, cmd, 4-bit addr, 4-bit checksum, LSB first", IRP, 38_700, 4, 8) { a, c ->
    val check = -(a + (c and 0xF) + (c shr 4)) and 0xF
    pdFrame(8820 to 4410, Bits.lsbFirst(c or (a shl 8) or (check shl 12), 16), 490, 2205, 4410)
    space(41_160).beginFrame().mark(8820).space(2205).mark(490)
}

/** Bose speakers and soundbars: 8-bit command and its inverse, no address (0). */
val BoseProtocol = PulseProtocol("Bose", "Bose", "1000/1500, cmd, ~cmd, MSB first, sent twice", IRP, 38_000, 1, 8) { _, c ->
    val bits = Bits.msbFirst(c, 8) + Bits.msbFirst(c xor 0xFF, 8)
    pdFrame(1000 to 1500, bits, 500, 500, 1500).space(50_000)
    pdFrame(1000 to 1500, bits, 500, 500, 1500)
}

object ConsumerProtocols {
    val all: List<ConsumerProtocol> = listOf(
        NecProtocol, NecExtProtocol, Samsung32Protocol,
        SircProtocol(12), SircProtocol(15), SircProtocol(20),
        Rc5Protocol(false), Rc5Protocol(true), Rc6Protocol,
        Nec42Protocol, SamsungExtProtocol, Samsung36Protocol, KaseikyoProtocol, JvcProtocol, PioneerProtocol,
        SharpProtocol, DenonProtocol, MitsubishiProtocol, RcaProtocol, Rca38Protocol, SymphonyProtocol, GiCableProtocol, BoseProtocol,
    ) + europeanAndCableProtocols

    fun byId(id: String): ConsumerProtocol? = all.firstOrNull { it.info.id.equals(id, ignoreCase = true) }
}
