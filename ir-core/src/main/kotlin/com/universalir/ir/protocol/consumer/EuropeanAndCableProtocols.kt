package com.universalir.ir.protocol.consumer

import com.universalir.ir.core.Bits
import com.universalir.ir.core.TimingBuilder

/*
 * Protocols of older European TVs, satellite and cable boxes, media-center remotes and others. Written from the published
 * IRP definitions (IrpTransmogrifier's IrpProtocols.xml); tools/ir_decode.py holds the same encoders in Python, which were
 * compared with the LIRC recordings of these remotes. Not in those recordings: Velleman, ScAtl6, Fujitsu56, Konka, CanalSat.
 * Durations are signed: marks positive, spaces negative; neighbours of the same kind join into one.
 */
private const val SPEC = "Timings from the published IRP definition."

private fun lsb(v: Long, n: Int) = Bits.lsbFirst(v, n)
private fun msb(v: Long, n: Int) = Bits.msbFirst(v, n)
private fun bit(v: Boolean) = listOf(v)

/** Pulse distance: the space tells the bit. */
private fun distance(bits: List<Boolean>, mark: Int, zero: Int, one: Int) = bits.flatMap { listOf(mark, -(if (it) one else zero)) }

/** Bi-phase: 1 = mark then space. */
private fun biphase(bits: List<Boolean>, unit: Int) = bits.flatMap { if (it) listOf(unit, -unit) else listOf(-unit, unit) }

private fun List<Int>.length() = sumOf { kotlin.math.abs(it) }

/** The frame [n] times with [gap] between. */
private fun List<Int>.times(gap: Int, n: Int = 2): List<Int> = (1 until n).flatMap { this + (-gap) } + this

/** The frame [n] times, each starting [period] after the one before. */
private fun List<Int>.every(period: Int, n: Int = 2) = times(period - length(), n)

private fun TimingBuilder.emit(parts: List<Int>) {
    beginFrame()
    val joined = ArrayList<Int>()
    for (x in parts) {
        if (joined.isNotEmpty() && (joined.last() > 0) == (x > 0)) joined[joined.lastIndex] += x
        else if (joined.isNotEmpty() || x > 0) joined += x
    }
    if (joined.last() < 0) joined.removeAt(joined.lastIndex)
    for (x in joined) if (x > 0) mark(x) else space(-x)
}

private fun protocol(id: String, name: String, frame: String, carrier: Int, aBits: Int, cBits: Int, signal: (a: Long, c: Long) -> List<Int>) =
    PulseProtocol(id, name, frame, SPEC, carrier, aBits, cBits) { a, c -> emit(signal(a, c)) }

/** Header 4/4 units, address, command, then both inverted. */
private fun invertedPair(id: String, name: String, carrier: Int, aBits: Int, unit: Int, gap: Int) =
    protocol(id, name, "$unit us unit, 4/4 header, $aBits-bit addr, 6-bit cmd, both inverted, LSB first", carrier, aBits, 6) { a, c ->
        val bits = lsb(a, aBits) + lsb(c, 6) + lsb(a xor ((1L shl aBits) - 1), aBits) + lsb(c xor 63, 6)
        (listOf(4 * unit, -4 * unit) + distance(bits, unit, unit, 3 * unit) + unit).times(gap)
    }

private fun recs80(id: String, name: String, mark: Int, zero: Int, one: Int, gap: Int) =
    protocol(id, name, "$mark us marks, $zero/$one spaces, start 1, toggle, 3-bit addr, 6-bit cmd, MSB first", 38_000, 3, 6) { a, c ->
        (distance(bit(true) + bit(false) + msb(a, 3) + msb(c, 6), mark, zero, one) + mark).times(gap)
    }

/** RC6 mode 6: other data lengths behind the same leader. */
private fun rc6Mode6(id: String, name: String, aBits: Int, data: (a: Long) -> List<Boolean>) =
    protocol(id, name, "RC6 leader, start 1, mode 110, trailer, data, 8-bit cmd, MSB first", 36_000, aBits, 8) { a, c ->
        listOf(2664, -888) + biphase(listOf(true, true, true, false), 444) + listOf(-888, 888) + biphase(data(a) + msb(c, 8), 444)
    }

/** Nokia / Freebox: two bits per space. */
private fun nokia(id: String, name: String, aBits: Int, data: (a: Long) -> List<Boolean>) =
    protocol(id, name, "417/278 header, 167 us marks, 278/444/611/778 spaces for two bits each", 36_000, aBits, 8) { a, c ->
        val spaces = (data(a) + msb(c, 8)).chunked(2).map { (hi, lo) -> -(if (hi) (if (lo) 778 else 611) else if (lo) 444 else 278) }
        (listOf(417, -278) + spaces.flatMap { listOf(167, it) } + 167).every(100_000)
    }

private fun directv(a: Long, c: Long): List<Int> {
    val q = listOf(c shr 6, (c shr 4) and 3, (c shr 2) and 3, c and 3)
    val check = (7 * q[0] + 5 * q[1] + 3 * q[2] + q[3]) and 15
    val value = (a shl 12) or (c shl 4) or check
    val body = listOf(-1200) + (14 downTo 0 step 2).flatMap { i ->
        val x = (value shr i) and 3
        listOf(if (x and 2 != 0L) 1200 else 600, if (x and 1 != 0L) -1200 else -600)
    } + 600
    return listOf(6000) + body + listOf(-30_000, 3000) + body
}

/** XMP-1 with OEM code 0x44: a 4-bit value per space, a checksum in each half; the second frame is the "still held" one. */
private fun xmp(a: Long, c: Long): List<Int> {
    val d = a and 0xFF
    val s = a shr 8
    fun nibbles(vararg v: Long) = v.flatMap { listOf(210, -(760 + 136 * it.toInt())) }
    fun frame(held: Long): List<Int> {
        val c1 = -(s + (s shr 4) + 15 + 4 + 4 + d + (d shr 4)) and 15
        val c2 = -(s + (s shr 4) + held + c + (c shr 4)) and 15
        return nibbles(s shr 4, c1, s and 15, 15, 4, 4, d shr 4, d and 15) + listOf(210, -13_800) +
            nibbles(s shr 4, c2, held, s and 15, c shr 4, c and 15, 0, 0) + 210
    }
    return frame(0) + (-80_400) + frame(8)
}

/** Address: number of command bits minus 5 (two bits), then the start bit. */
private fun zenith(a: Long, c: Long): List<Int> {
    val n = (a and 3).toInt() + 5
    val bits = bit(a and 4 != 0L) + msb(c and ((1L shl n) - 1), n).flatMap { listOf(it, !it) }
    return bits.flatMap { if (it) listOf(520, -520, 520, -4160) else listOf(520, -5200) }.times(90_000)
}

internal val europeanAndCableProtocols: List<ConsumerProtocol> = listOf(
    protocol("Dish", "Dish Network", "406/6090 header, 406 us marks, 2842/1624 spaces, 6-bit cmd, 5+5-bit addr, 4 frames", 57_600, 10, 6) { a, c ->
        val frame = distance(msb(c, 6) + lsb(a shr 5, 5) + lsb(a and 31, 5), 406, 2842, 1624) + listOf(406, -6090)
        listOf(406, -6090) + frame + frame + frame + frame
    },
    recs80("RECS80", "RECS-80", 158, 4898, 7426, 45_000),
    recs80("Velleman", "Velleman", 700, 5060, 7590, 55_000),
    protocol("Thomson", "Thomson", "500 us marks, 2000/4500 spaces, 4 addr bits, toggle, addr bit, 6-bit cmd, LSB first", 33_000, 5, 6) { a, c ->
        (distance(lsb(a and 15, 4) + bit(false) + bit(a and 16 != 0L) + lsb(c, 6), 500, 2000, 4500) + 500).every(80_000)
    },
    protocol("Proton", "Proton", "8000/4000, addr, 500/4000, cmd, LSB first", 38_500, 8, 8) { a, c ->
        (listOf(8000, -4000) + distance(lsb(a, 8), 500, 500, 1500) + listOf(500, -4000) + distance(lsb(c, 8), 500, 500, 1500) + 500).every(63_000)
    },
    invertedPair("PanasonicOld", "Panasonic (old)", 57_600, 5, 833, 44_000),
    invertedPair("Emerson", "Emerson", 36_700, 6, 872, 34_008),
    invertedPair("ScAtl6", "Scientific Atlanta", 57_600, 6, 846, 33_840),
    protocol("Fujitsu56", "Fujitsu 56-bit", "3456/1728, 20, 99, 0, 16-bit addr, cmd, LSB first", 37_000, 16, 8) { a, c ->
        val bits = lsb(20, 8) + lsb(99, 8) + lsb(0, 8) + lsb(a, 16) + lsb(c, 8)
        (listOf(3456, -1728) + distance(bits, 432, 432, 1296) + 432).times(47_520)
    },
    protocol("Zenith", "Zenith", "520 us marks; 0 = 5200 space, 1 = 520/520/4160; 5 to 8 command bits sent as pairs", 40_000, 3, 8, ::zenith),
    protocol("Akai", "Akai", "289 us marks, 751/1821 spaces, 3-bit addr, 7-bit cmd, LSB first, 3 frames", 38_000, 3, 7) { a, c ->
        (distance(lsb(a, 3) + lsb(c, 7), 289, 751, 1821) + 289).every(25_300, 3)
    },
    protocol("DirecTV", "DirecTV", "6000/1200, two bits per mark and space (600/1200), 4-bit addr, cmd, checksum, MSB first", 38_000, 4, 8, ::directv),
    rc6Mode6("MCE", "Media Center (RC6-6-32)", 15) { a -> msb(128, 8) + msb(a shr 7, 8) + bit(false) + msb(a and 127, 7) },
    rc6Mode6("RC6-6-20", "RC6-6-20 (Sky)", 12) { a -> msb(a and 255, 8) + msb(a shr 8, 4) },
    rc6Mode6("Replay", "Replay (RC6-6-24)", 16) { a -> msb(a and 255, 8) + msb(a shr 8, 8) },
    nokia("Nokia32", "Nokia 32-bit", 23) { a -> msb(a and 255, 8) + msb((a shr 8) and 255, 8) + bit(false) + msb(a shr 16, 7) },
    nokia("Nokia24", "Nokia 24-bit", 16) { a -> msb(a and 255, 8) + msb(a shr 8, 8) },
    nokia("Nokia12", "Nokia 12-bit", 4) { a -> msb(a, 4) },
    protocol("XMP", "XMP-1", "210 us marks, a 4-bit value per space (760 + 136n), two halves with checksums", 38_000, 16, 8, ::xmp),
    protocol("Blaupunkt", "Blaupunkt", "Bi-phase 512 us: wake-up frame, start 1, 6-bit cmd, 3-bit addr, end frame", 30_300, 3, 6) { a, c ->
        val wake = listOf(512, -2560) + biphase(List(10) { true }, 512) + (-22_528)
        wake + listOf(512, -2560) + biphase(bit(true) + lsb(c, 6) + lsb(a, 3), 512) + (-120_832) + wake
    },
    protocol("Konka", "Konka", "3000/3000, addr, cmd, 500 us marks, 1500/2500 spaces, MSB first", 38_000, 8, 8) { a, c ->
        (listOf(3000, -3000) + distance(msb(a, 8) + msb(c, 8), 500, 1500, 2500) + listOf(500, -4000, 500)).times(23_000)
    },
    protocol("Kathrein", "Kathrein", "8640/4320, 4-bit addr, ~addr, cmd, ~cmd, LSB first", 38_000, 4, 8) { a, c ->
        listOf(8640, -4320) + distance(lsb(a or ((a xor 15) shl 4) or (c shl 8) or ((c xor 0xFF) shl 16), 24), 540, 540, 1620) + 540
    },
    protocol("Samsung20", "Samsung 20-bit", "4512/4512, 6+6-bit addr, cmd, LSB first", 38_400, 12, 8) { a, c ->
        (listOf(4512, -4512) + distance(lsb(a or (c shl 12), 20), 564, 564, 1692) + 564).every(100_000)
    },
    protocol("Dgtec", "Dgtec", "8960/4480, addr, cmd, ~cmd, LSB first", 38_000, 8, 8) { a, c ->
        listOf(8960, -4480) + distance(lsb(a or (c shl 8) or ((c xor 0xFF) shl 16), 24), 560, 560, 1680) + 560
    },
    protocol("CanalSat", "CanalSat", "Bi-phase 250 us, 7+6-bit addr, held bit, 7-bit cmd, MSB first", 55_500, 13, 7) { a, c ->
        fun frame(held: Boolean) = listOf(250, -250) + biphase(msb(a and 127, 7) + msb(a shr 7, 6) + bit(held) + bit(false) + msb(c, 7), 250)
        frame(false) + (-89_000) + frame(true)
    },
)
