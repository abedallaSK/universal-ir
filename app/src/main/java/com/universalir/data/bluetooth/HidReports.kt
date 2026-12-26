package com.universalir.data.bluetooth

import com.universalir.data.wifi.TvKey

/** The Bluetooth HID device this phone pretends to be: mouse + keyboard + media keys. Pure data, tested on the JVM. */
object HidReports {
    const val MOUSE = 1
    const val KEYBOARD = 2
    const val CONSUMER = 3

    private fun hex(s: String) = s.split(' ', '\n').filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    /** USB HID report descriptor for the three reports. */
    val DESCRIPTOR: ByteArray = hex(
        // Mouse: 3 buttons, X, Y, wheel (signed bytes)
        "05 01 09 02 A1 01 85 01 09 01 A1 00 05 09 19 01 29 03 15 00 25 01 95 03 75 01 81 02 95 01 75 05 81 03 " +
            "05 01 09 30 09 31 09 38 15 81 25 7F 75 08 95 03 81 06 C0 C0 " +
            // Keyboard: modifiers, reserved, 6 keys; LED output
            "05 01 09 06 A1 01 85 02 05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02 95 01 75 08 81 03 " +
            "95 05 75 01 05 08 19 01 29 05 91 02 95 01 75 03 91 03 95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00 C0 " +
            // Consumer control: one 16-bit usage
            "05 0C 09 01 A1 01 85 03 15 00 26 FF 03 19 00 2A FF 03 75 10 95 01 81 00 C0",
    )

    fun mouse(buttons: Int, dx: Int, dy: Int, wheel: Int = 0) =
        byteArrayOf(buttons.toByte(), dx.coerceIn(-127, 127).toByte(), dy.coerceIn(-127, 127).toByte(), wheel.coerceIn(-127, 127).toByte())

    /** A long move as several reports, each within one signed byte. */
    fun moves(dx: Int, dy: Int): List<ByteArray> {
        val n = maxOf(1, (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) + 126) / 127)
        return (0 until n).map { i -> mouse(0, dx * (i + 1) / n - dx * i / n, dy * (i + 1) / n - dy * i / n) }
    }

    fun keyboard(modifiers: Int, usage: Int) = byteArrayOf(modifiers.toByte(), 0, usage.toByte(), 0, 0, 0, 0, 0)
    fun consumer(usage: Int) = byteArrayOf((usage and 0xFF).toByte(), (usage shr 8).toByte())

    /** Remote key → (report id, usage). Arrows and OK are keyboard keys, which TVs, boxes and computers all understand. */
    val KEYS: Map<TvKey, Pair<Int, Int>> = mapOf(
        TvKey.UP to (KEYBOARD to 0x52), TvKey.DOWN to (KEYBOARD to 0x51), TvKey.LEFT to (KEYBOARD to 0x50), TvKey.RIGHT to (KEYBOARD to 0x4F), TvKey.OK to (KEYBOARD to 0x28),
        TvKey.POWER to (CONSUMER to 0x30), TvKey.MENU to (CONSUMER to 0x40), TvKey.HOME to (CONSUMER to 0x223), TvKey.BACK to (CONSUMER to 0x224),
        TvKey.VOL_UP to (CONSUMER to 0xE9), TvKey.VOL_DOWN to (CONSUMER to 0xEA), TvKey.MUTE to (CONSUMER to 0xE2), TvKey.CH_UP to (CONSUMER to 0x9C), TvKey.CH_DOWN to (CONSUMER to 0x9D),
        TvKey.PLAY_PAUSE to (CONSUMER to 0xCD), TvKey.NEXT to (CONSUMER to 0xB5), TvKey.PREVIOUS to (CONSUMER to 0xB6), TvKey.REWIND to (CONSUMER to 0xB4), TvKey.FAST_FORWARD to (CONSUMER to 0xB3),
    )

    private const val SHIFT = 0x02
    private const val SYMBOLS = "-=[]\\#;'`,./"
    private const val SHIFTED = "_+{}|~:\"~<>?"
    private const val SHIFTED_DIGITS = ")!@#$%^&*("

    /** (modifiers, usage) of a character on a US keyboard, or null when it has none: a keyboard sends keys, not letters. */
    fun charKey(c: Char): Pair<Int, Int>? = when (c) {
        in 'a'..'z' -> 0 to 0x04 + (c - 'a')
        in 'A'..'Z' -> SHIFT to 0x04 + (c - 'A')
        '0' -> 0 to 0x27
        in '1'..'9' -> 0 to 0x1E + (c - '1')
        '\n' -> 0 to 0x28
        ' ' -> 0 to 0x2C
        '~' -> SHIFT to 0x35
        else -> SHIFTED_DIGITS.indexOf(c).takeIf { it >= 0 }?.let { SHIFT to if (it == 0) 0x27 else 0x1D + it }
            ?: SYMBOLS.indexOf(c).takeIf { it >= 0 }?.let { 0 to 0x2D + it }
            ?: SHIFTED.indexOf(c).takeIf { it >= 0 }?.let { SHIFT to 0x2D + it }
    }
}
