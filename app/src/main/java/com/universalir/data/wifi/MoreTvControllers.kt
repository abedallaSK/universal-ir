package com.universalir.data.wifi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicInteger

/** TVs and boxes whose remote is one HTTP request per key. [send] returns the HTTP status. */
abstract class HttpKeyController<K>(private val keys: Map<TvKey, K>) : TvController {
    override val supported: Set<TvKey> get() = keys.keys

    protected abstract suspend fun send(code: K): Int

    override suspend fun press(key: TvKey): WifiResult<Unit> {
        val code = keys[key] ?: return WifiResult.Err(WifiError.UNSUPPORTED)
        return check(wifiCatching { send(code) })
    }

    protected fun check(r: WifiResult<Int>): WifiResult<Unit> = when (r) {
        is WifiResult.Err -> r
        is WifiResult.Ok -> when (r.value) {
            in 200..299 -> WifiResult.Ok(Unit)
            401, 403 -> WifiResult.Err(WifiError.DENIED, "HTTP ${r.value}")
            else -> WifiResult.Err(WifiError.PROTOCOL, "HTTP ${r.value}")
        }
    }

    override fun close() = Unit
}

private val DIGITS = TvKey.digits.withIndex()

// ------------------------------------------------------------------ Philips

/** Philips jointSPACE (2011+, not the Android models): JSON over HTTP 1925. The API version is found on connect. */
class PhilipsController(private val ip: String) : HttpKeyController<String>(KEYS) {
    @Volatile private var version = 6

    override suspend fun connect(onPairing: () -> Unit): WifiResult<Unit> {
        var last: WifiResult<Unit> = WifiResult.Err(WifiError.UNREACHABLE)
        for (v in listOf(6, 5, 1)) {
            last = check(wifiCatching { LanHttp.request("http://$ip:1925/$v/system", timeoutMs = 3000).first })
            if (last is WifiResult.Ok) { version = v; return last }
            if ((last as WifiResult.Err).error != WifiError.PROTOCOL) return last
        }
        return last
    }

    override suspend fun send(code: String): Int = LanHttp.request("http://$ip:1925/$version/input/key", method = "POST",
        body = buildJsonObject { put("key", code) }.toString(), headers = mapOf("Content-Type" to "application/json")).first

    companion object {
        val KEYS = mapOf(
            TvKey.POWER to "Standby", TvKey.UP to "CursorUp", TvKey.DOWN to "CursorDown", TvKey.LEFT to "CursorLeft", TvKey.RIGHT to "CursorRight",
            TvKey.OK to "Confirm", TvKey.BACK to "Back", TvKey.HOME to "Home", TvKey.MENU to "Options", TvKey.INPUT to "Source", TvKey.SETTINGS to "Adjust",
            TvKey.VOL_UP to "VolumeUp", TvKey.VOL_DOWN to "VolumeDown", TvKey.MUTE to "Mute", TvKey.CH_UP to "ChannelStepUp", TvKey.CH_DOWN to "ChannelStepDown",
            TvKey.PLAY_PAUSE to "PlayPause", TvKey.REWIND to "Rewind", TvKey.FAST_FORWARD to "FastForward", TvKey.NEXT to "Next", TvKey.PREVIOUS to "Previous",
            TvKey.INFO to "Info", TvKey.CAPTIONS to "Subtitle", TvKey.RED to "RedColour", TvKey.GREEN to "GreenColour", TvKey.YELLOW to "YellowColour", TvKey.BLUE to "BlueColour",
        ) + DIGITS.associate { (i, k) -> k to "Digit$i" }
    }
}

// ------------------------------------------------------------------ Panasonic

/** Panasonic Viera: SOAP over HTTP 55000. Sets from about 2019 on want an encrypted session and answer with an error. */
class PanasonicController(private val ip: String) : HttpKeyController<String>(KEYS) {
    override suspend fun connect(onPairing: () -> Unit): WifiResult<Unit> =
        check(wifiCatching { LanHttp.request("http://$ip:55000/nrc/ddd.xml", timeoutMs = 4000).first })

    override suspend fun send(code: String): Int = LanHttp.request("http://$ip:55000/nrc/control_0", method = "POST", body = body(code),
        headers = mapOf("Content-Type" to "text/xml; charset=\"utf-8\"", "SOAPACTION" to "\"urn:$URN#X_SendKey\"")).first

    companion object {
        private const val URN = "panasonic-com:service:p00NetworkControl:1"
        fun body(code: String) = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" """ +
            """s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:X_SendKey xmlns:u="urn:$URN"><X_KeyEvent>$code</X_KeyEvent></u:X_SendKey></s:Body></s:Envelope>"""
        val KEYS = (mapOf(
            TvKey.POWER to "POWER", TvKey.UP to "UP", TvKey.DOWN to "DOWN", TvKey.LEFT to "LEFT", TvKey.RIGHT to "RIGHT", TvKey.OK to "ENTER",
            TvKey.BACK to "RETURN", TvKey.HOME to "HOME", TvKey.MENU to "SUBMENU", TvKey.SETTINGS to "MENU", TvKey.INPUT to "CHG_INPUT",
            TvKey.VOL_UP to "VOLUP", TvKey.VOL_DOWN to "VOLDOWN", TvKey.MUTE to "MUTE", TvKey.CH_UP to "CH_UP", TvKey.CH_DOWN to "CH_DOWN",
            TvKey.PLAY to "PLAY", TvKey.PAUSE to "PAUSE", TvKey.REWIND to "REW", TvKey.FAST_FORWARD to "FF", TvKey.NEXT to "SKIP_NEXT", TvKey.PREVIOUS to "SKIP_PREV",
            TvKey.INFO to "INFO", TvKey.CAPTIONS to "STTL", TvKey.GUIDE to "EPG", TvKey.RED to "RED", TvKey.GREEN to "GREEN", TvKey.YELLOW to "YELLOW", TvKey.BLUE to "BLUE",
        ) + DIGITS.associate { (i, k) -> k to "D$i" }).mapValues { "NRC_${it.value}-ONOFF" }
    }
}

// ------------------------------------------------------------------ Enigma2 receivers

/** Enigma2 satellite receivers (Dreambox, VU+, Zgemma…) through OpenWebif. Codes are Linux input key codes. */
class Enigma2Controller(private val ip: String, private val port: Int = 80) : HttpKeyController<Int>(KEYS) {
    override suspend fun connect(onPairing: () -> Unit): WifiResult<Unit> =
        check(wifiCatching { LanHttp.request("http://$ip:$port/web/about", timeoutMs = 4000).first })

    override suspend fun send(code: Int): Int = LanHttp.request("http://$ip:$port/web/remotecontrol?command=$code").first

    companion object {
        val KEYS = mapOf(
            TvKey.POWER to 116, TvKey.UP to 103, TvKey.DOWN to 108, TvKey.LEFT to 105, TvKey.RIGHT to 106, TvKey.OK to 352, TvKey.BACK to 174, TvKey.MENU to 139,
            TvKey.VOL_UP to 115, TvKey.VOL_DOWN to 114, TvKey.MUTE to 113, TvKey.CH_UP to 402, TvKey.CH_DOWN to 403,
            TvKey.PLAY to 207, TvKey.PAUSE to 119, TvKey.REWIND to 168, TvKey.FAST_FORWARD to 208, TvKey.INFO to 358, TvKey.GUIDE to 365, TvKey.CAPTIONS to 370,
            TvKey.RED to 398, TvKey.GREEN to 399, TvKey.YELLOW to 400, TvKey.BLUE to 401,
        ) + DIGITS.associate { (i, k) -> k to if (i == 0) 11 else i + 1 }
    }
}

// ------------------------------------------------------------------ Sony

/**
 * Sony Bravia with a pre-shared key (Settings › Network › Home network › IP control on the TV). Key codes are read from the
 * TV itself, so every model gets its own. Android-based Sony TVs are better served by [AndroidTvController].
 */
class SonyController(private val ip: String, private val psk: String?) : TvController {
    @Volatile private var codes: Map<String, String> = emptyMap()
    override val supported: Set<TvKey> = NAMES.keys

    override suspend fun connect(onPairing: () -> Unit): WifiResult<Unit> {
        if (psk.isNullOrBlank()) return WifiResult.Err(WifiError.NOT_PAIRED)
        val r = wifiCatching {
            LanHttp.request("http://$ip/sony/system", method = "POST", body = """{"method":"getRemoteControllerInfo","params":[],"id":1,"version":"1.0"}""",
                headers = mapOf("Content-Type" to "application/json", "X-Auth-PSK" to psk))
        }
        if (r is WifiResult.Err) return r
        val (status, body) = (r as WifiResult.Ok).value
        if (status == 401 || status == 403) return WifiResult.Err(WifiError.AUTH)
        codes = parseCodes(body)
        return if (codes.isNotEmpty()) WifiResult.Ok(Unit) else WifiResult.Err(WifiError.PROTOCOL, "HTTP $status")
    }

    override suspend fun press(key: TvKey): WifiResult<Unit> {
        if (codes.isEmpty()) connect().let { if (it is WifiResult.Err) return it }
        val code = NAMES[key]?.firstNotNullOfOrNull { codes[it] } ?: return WifiResult.Err(WifiError.UNSUPPORTED)
        val r = wifiCatching {
            LanHttp.request("http://$ip/sony/IRCC", method = "POST", body = body(code),
                headers = mapOf("Content-Type" to "text/xml; charset=UTF-8", "SOAPACTION" to "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"", "X-Auth-PSK" to psk.orEmpty())).first
        }
        return when {
            r is WifiResult.Err -> r
            (r as WifiResult.Ok).value in 200..299 -> WifiResult.Ok(Unit)
            r.value == 401 || r.value == 403 -> WifiResult.Err(WifiError.AUTH)
            else -> WifiResult.Err(WifiError.PROTOCOL, "HTTP ${r.value}")
        }
    }

    override fun close() = Unit

    companion object {
        /** `{"result":[{…},[{"name":"PowerOff","value":"AAAA…"},…]]}` */
        fun parseCodes(body: String): Map<String, String> = runCatching {
            val result = (Json.parseToJsonElement(body) as JsonObject)["result"] as JsonArray
            result.filterIsInstance<JsonArray>().flatten().filterIsInstance<JsonObject>().mapNotNull { o ->
                val name = (o["name"] as? JsonPrimitive)?.content; val value = (o["value"] as? JsonPrimitive)?.content
                if (name != null && value != null) name to value else null
            }.toMap()
        }.getOrDefault(emptyMap())

        fun body(code: String) = """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" """ +
            """s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>$code</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>"""

        val NAMES: Map<TvKey, List<String>> = mapOf(
            TvKey.POWER to listOf("TvPower", "PowerOff"), TvKey.UP to listOf("Up"), TvKey.DOWN to listOf("Down"), TvKey.LEFT to listOf("Left"), TvKey.RIGHT to listOf("Right"),
            TvKey.OK to listOf("Confirm", "DpadCenter"), TvKey.BACK to listOf("Return"), TvKey.HOME to listOf("Home"), TvKey.MENU to listOf("Options", "ActionMenu"), TvKey.INPUT to listOf("Input"),
            TvKey.VOL_UP to listOf("VolumeUp"), TvKey.VOL_DOWN to listOf("VolumeDown"), TvKey.MUTE to listOf("Mute"), TvKey.CH_UP to listOf("ChannelUp"), TvKey.CH_DOWN to listOf("ChannelDown"),
            TvKey.PLAY to listOf("Play"), TvKey.PAUSE to listOf("Pause"), TvKey.REWIND to listOf("Rewind"), TvKey.FAST_FORWARD to listOf("Forward"), TvKey.NEXT to listOf("Next"), TvKey.PREVIOUS to listOf("Prev"),
            TvKey.INFO to listOf("Display"), TvKey.CAPTIONS to listOf("SubTitle", "ClosedCaption"), TvKey.GUIDE to listOf("GGuide", "EPG"),
            TvKey.RED to listOf("Red"), TvKey.GREEN to listOf("Green"), TvKey.YELLOW to listOf("Yellow"), TvKey.BLUE to listOf("Blue"),
        ) + DIGITS.associate { (i, k) -> k to listOf("Num$i") }
    }
}

// ------------------------------------------------------------------ Kodi

/** Kodi JSON-RPC over WebSocket 9090 ("Allow remote control from applications on other systems" must be on). */
class KodiController(private val ip: String, private val port: Int = 9090) : TvController {
    private val mutex = Mutex()
    private var session: WsSession? = null
    private val ids = AtomicInteger(1)
    override val supported: Set<TvKey> = METHODS.keys
    override val canType get() = true

    override suspend fun connect(onPairing: () -> Unit): WifiResult<Unit> = mutex.withLock { openLocked() }

    private suspend fun openLocked(): WifiResult<Unit> {
        if (session?.isOpen == true) return WifiResult.Ok(Unit)
        return try {
            session = WsSession.connect(LanHttp.tvClient, "ws://$ip:$port/jsonrpc", 6000); WifiResult.Ok(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { WifiResult.Err(errorOf(e), e.message) }
    }

    private suspend fun call(method: String, params: JsonObject): WifiResult<Unit> = mutex.withLock {
        repeat(2) {
            openLocked().let { r -> if (r is WifiResult.Err) return@withLock r }
            // Replies and notifications aren't needed; drop them so they don't pile up.
            while (session?.incoming?.tryReceive()?.isSuccess == true) Unit
            if (session?.send(request(ids.getAndIncrement(), method, params)) == true) return@withLock WifiResult.Ok(Unit)
            session?.close(); session = null
        }
        WifiResult.Err(WifiError.UNREACHABLE)
    }

    override suspend fun press(key: TvKey): WifiResult<Unit> {
        val (method, params) = METHODS[key] ?: return WifiResult.Err(WifiError.UNSUPPORTED)
        return call(method, params)
    }

    override suspend fun type(text: String) = call("Input.SendText", buildJsonObject { put("text", text); put("done", true) })

    override fun close() { session?.close(); session = null }

    companion object {
        fun request(id: Int, method: String, params: JsonObject) = buildJsonObject { put("jsonrpc", "2.0"); put("method", method); put("params", params); put("id", id) }.toString()
        private fun plain(m: String) = m to JsonObject(emptyMap())
        private fun action(a: String) = "Input.ExecuteAction" to buildJsonObject { put("action", a) }
        val METHODS = mapOf(
            TvKey.POWER to action("shutdownmenu"), TvKey.UP to plain("Input.Up"), TvKey.DOWN to plain("Input.Down"), TvKey.LEFT to plain("Input.Left"), TvKey.RIGHT to plain("Input.Right"),
            TvKey.OK to plain("Input.Select"), TvKey.BACK to plain("Input.Back"), TvKey.HOME to plain("Input.Home"), TvKey.MENU to plain("Input.ContextMenu"), TvKey.INFO to plain("Input.Info"),
            TvKey.VOL_UP to ("Application.SetVolume" to buildJsonObject { put("volume", "increment") }), TvKey.VOL_DOWN to ("Application.SetVolume" to buildJsonObject { put("volume", "decrement") }),
            TvKey.MUTE to ("Application.SetMute" to buildJsonObject { put("mute", "toggle") }),
            TvKey.PLAY_PAUSE to action("playpause"), TvKey.REWIND to action("stepback"), TvKey.FAST_FORWARD to action("stepforward"), TvKey.NEXT to action("skipnext"), TvKey.PREVIOUS to action("skipprevious"),
            TvKey.CAPTIONS to action("showsubtitles"),
        )
    }
}
