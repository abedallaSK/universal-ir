package com.universalir

import com.universalir.data.bluetooth.HidReports
import com.universalir.data.wifi.Enigma2Controller
import com.universalir.data.wifi.KodiController
import com.universalir.data.wifi.PanasonicController
import com.universalir.data.wifi.PhilipsController
import com.universalir.data.wifi.SonyController
import com.universalir.data.wifi.Ssdp
import com.universalir.data.wifi.SsdpResponse
import com.universalir.data.wifi.TvKey
import com.universalir.data.wifi.WifiProtocol
import com.universalir.data.wifi.WifiResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class MoreRemotesTest {
    /** Walks the descriptor's items: collections must close and each report must have the size the app sends. */
    @Test fun hidDescriptorMatchesTheReports() {
        val d = HidReports.DESCRIPTOR
        var i = 0; var depth = 0; var id = 0; var size = 0; var count = 0
        val bits = HashMap<Int, Int>()
        while (i < d.size) {
            val b = d[i].toInt() and 0xFF
            val n = (b and 3).let { if (it == 3) 4 else it }
            var v = 0
            for (k in 0 until n) v = v or ((d[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            when (b and 0xFC) {
                0xA0 -> depth++
                0xC0 -> depth--
                0x84 -> id = v
                0x74 -> size = v
                0x94 -> count = v
                0x80 -> bits.merge(id, size * count, Int::plus)
            }
            i += 1 + n
        }
        assertEquals(d.size, i); assertEquals(0, depth)
        assertEquals(mapOf(1 to HidReports.mouse(0, 0, 0).size * 8, 2 to HidReports.keyboard(0, 0).size * 8, 3 to HidReports.consumer(0).size * 8), bits)
    }

    @Test fun longMovesAreSplitWithoutLosingDistance() {
        for ((x, y) in listOf(0 to 0, 5 to -3, 300 to -90, -1000 to 999)) {
            val r = HidReports.moves(x, y)
            assertEquals(x, r.sumOf { it[1].toInt() }); assertEquals(y, r.sumOf { it[2].toInt() })
        }
    }

    @Test fun usKeyboardCharacters() {
        assertEquals(0 to 0x04, HidReports.charKey('a')); assertEquals(2 to 0x1D, HidReports.charKey('Z'))
        assertEquals(0 to 0x27, HidReports.charKey('0')); assertEquals(0 to 0x26, HidReports.charKey('9'))
        assertEquals(2 to 0x1F, HidReports.charKey('@')); assertEquals(0 to 0x37, HidReports.charKey('.'))
        assertEquals(2 to 0x38, HidReports.charKey('?')); assertEquals(0 to 0x38, HidReports.charKey('/'))
        assertEquals(2 to 0x33, HidReports.charKey(':')); assertEquals(2 to 0x34, HidReports.charKey('"'))
        assertNull(HidReports.charKey('ش'))
        assertArrayEquals(byteArrayOf(0x23, 0x02), HidReports.consumer(0x223))
    }

    @Test fun ssdpFindsTheNewTvs() {
        fun of(st: String, server: String = "") = Ssdp.classify(SsdpResponse(mapOf("st" to st, "server" to server)), null).second
        assertEquals(WifiProtocol.PANASONIC, of("urn:panasonic-com:service:p00NetworkControl:1"))
        assertEquals(WifiProtocol.SONY, of("urn:schemas-sony-com:service:ScalarWebAPI:1"))
        assertEquals(WifiProtocol.LG_WEBOS, of("urn:lge-com:service:webos-second-screen:1"))
        assertEquals(WifiProtocol.NONE, of("upnp:rootdevice", "Linux UPnP/1.0"))
    }

    @Test fun sonyCodesComeFromTheTv() {
        val body = """{"result":[{"bundled":true,"type":"RM-J1100"},[{"name":"PowerOff","value":"AAAAAQAAAAEAAAAvAw=="},{"name":"Up","value":"AAAAAQAAAAEAAAB0Aw=="}]],"id":1}"""
        assertEquals("AAAAAQAAAAEAAAB0Aw==", SonyController.parseCodes(body)["Up"])
        assertTrue(SonyController.parseCodes("""{"error":[403,"Forbidden"],"id":1}""").isEmpty())
    }

    @Test fun kodiRequest() {
        val (m, p) = KodiController.METHODS.getValue(TvKey.VOL_UP)
        assertEquals("""{"jsonrpc":"2.0","method":"Application.SetVolume","params":{"volume":"increment"},"id":7}""", KodiController.request(7, m, p))
    }

    /** Talks to a small local HTTP server, so the real request line, headers and body are checked. */
    @Test fun httpKeysReachTheDevice() = runBlocking {
        val seen = ArrayList<String>()
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { s ->
                        val r = s.getInputStream().bufferedReader()
                        val head = generateSequence { r.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                        val n = head.firstOrNull { it.startsWith("Content-Length", true) }?.substringAfter(':')?.trim()?.toInt() ?: 0
                        val body = CharArray(n).also { var k = 0; while (k < n) k += r.read(it, k, n - k) }
                        synchronized(seen) { seen += head.first() + "|" + String(body) }
                        s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    }
                }
            }
            val c = Enigma2Controller("127.0.0.1", server.localPort)
            assertTrue(c.connect() is WifiResult.Ok)
            assertTrue(c.press(TvKey.OK) is WifiResult.Ok)
            assertTrue(c.press(TvKey.NUM_0) is WifiResult.Ok)
            assertTrue(c.press(TvKey.HOME) is WifiResult.Err)
        }
        assertEquals(listOf("GET /web/about HTTP/1.1|", "GET /web/remotecontrol?command=352 HTTP/1.1|", "GET /web/remotecontrol?command=11 HTTP/1.1|"), seen)
        assertTrue(PanasonicController.body(PanasonicController.KEYS.getValue(TvKey.VOL_UP)).contains("<X_KeyEvent>NRC_VOLUP-ONOFF</X_KeyEvent>"))
        assertEquals("Digit7", PhilipsController.KEYS[TvKey.NUM_7])
    }
}
