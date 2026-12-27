package com.universalir

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalir.core.ui.AppMotion
import com.universalir.data.repository.ConnectionMode
import com.universalir.domain.model.DeviceSettings
import com.universalir.domain.model.TileSize
import com.universalir.data.wifi.SavedWifiDevice
import com.universalir.data.wifi.WifiDeviceKind
import com.universalir.data.wifi.WifiDeviceStore
import com.universalir.data.wifi.WifiProtocol
import com.universalir.widget.widgetDeps
import com.universalir.ir.protocol.DeviceCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Runs the real activity on the JVM: start, settings, search, AC remote and quick Back taps, in phone and unfolded sizes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppScreensTest {
    init { AppMotion.ownClock = false }

    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<UniversalIrApp>()
    private fun str(id: Int) = app.getString(id)

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun await(text: String) = runCatching { rule.waitUntil(60_000) { seen(text) } }.getOrElse { throw AssertionError("\"$text\" not shown. On screen: ${onScreen()}", it) }

    private fun onScreen() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        .map { n -> n.config[SemanticsProperties.Text].joinToString(" ") }
    private fun tap(text: String) { await(text); rule.onAllNodesWithText(text, substring = true).onFirst().performClick(); rule.waitForIdle() }

    private fun shot(scenario: ActivityScenario<MainActivity>, name: String) {
        rule.waitForIdle()
        scenario.onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun launch(textScale: Int = 100, contrast: Boolean = false, test: (ActivityScenario<MainActivity>) -> Unit) {
        val deps = app.widgetDeps()
        runBlocking {
            deps.settings().setOnboardingDone(true)
            // Each test starts with an empty database, but the settings store outlives it.
            deps.settings().setCatalogSeedVersion(0)
            deps.settings().setConnectionMode(ConnectionMode.BOTH) // the JVM has no infrared emitter
            deps.settings().setTextScale(textScale)
            deps.settings().setHighContrast(contrast)
        }
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            await(str(R.string.empty_devices_title))
            runBlocking {
                deps.devices().addDevice("Samsung Air conditioner", DeviceCategory.AIR_CONDITIONER, "Samsung", null, "smartir-climate-1400", settings = DeviceSettings(tileSize = TileSize.WIDE))
                deps.devices().addDevice("Samsung Television", DeviceCategory.TELEVISION, "Samsung", null, "smartir-climate-1400")
            }
            await("Samsung Air conditioner")
            test(s)
        }
    }

    private fun walk(scenario: ActivityScenario<MainActivity>, prefix: String) {
        shot(scenario, "$prefix-home")
        rule.onAllNodesWithContentDescription(str(R.string.action_more)).onFirst().performClick()
        tap(str(R.string.nav_settings))
        await(str(R.string.set_search))
        shot(scenario, "$prefix-settings")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("font")
        tap(str(R.string.set_text_size))
        await(str(R.string.set_text_preview))
        shot(scenario, "$prefix-access")
    }

    private fun back(scenario: ActivityScenario<MainActivity>) = scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun phone() = launch { s ->
        walk(s, "phone")
        // Page, search, settings.
        repeat(3) { back(s); rule.waitForIdle() }
        await("Samsung Air conditioner")
        rule.onAllNodesWithText("Samsung Air conditioner").onFirst().performClick()
        val dial = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        rule.waitUntil(120_000) { rule.onAllNodes(dial).fetchSemanticsNodes().isNotEmpty() }
        shot(s, "phone-ac")
        fun temperature() = rule.onAllNodes(dial).fetchSemanticsNodes().first().config[SemanticsProperties.ProgressBarRangeInfo].let(ProgressBarRangeInfo::current)
        val before = temperature()
        rule.onAllNodes(dial).onFirst().performSemanticsAction(SemanticsActions.SetProgress) { it(before + 1) }
        rule.waitUntil(10_000) { temperature() == before + 1 }

        // The arrow pressed twice before the page change ends: home must stay.
        rule.mainClock.autoAdvance = false
        val arrow = rule.onAllNodesWithContentDescription(str(R.string.action_back)).onFirst()
        arrow.performSemanticsAction(SemanticsActions.OnClick)
        runCatching { arrow.performSemanticsAction(SemanticsActions.OnClick) }
        rule.mainClock.autoAdvance = true
        await("Samsung Air conditioner")
        assertTrue(seen(str(R.string.app_name)))
    }

    /** The Wi-Fi remote opens without its TV (nothing listens on this address), and the Bluetooth page without Bluetooth. */
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun wifiMouseAndBluetooth() {
        launch { s ->
            runBlocking { WifiDeviceStore(app).putAll(listOf(SavedWifiDevice("lg-test", "Living room LG", WifiDeviceKind.TV_LG, WifiProtocol.LG_WEBOS, "127.0.0.1"))) }
            tap("Living room LG")
            tap(str(R.string.btn_mouse))
            rule.waitUntil(30_000) { rule.onAllNodesWithContentDescription(str(R.string.mouse_pad)).fetchSemanticsNodes().isNotEmpty() }
            shot(s, "lg-mouse")
            back(s); rule.waitForIdle()
            rule.onAllNodesWithContentDescription(str(R.string.action_more)).onFirst().performClick()
            tap(str(R.string.nav_bluetooth))
            shot(s, "lg-bluetooth")
            back(s)
            await("Living room LG")
        }
        runBlocking { WifiDeviceStore(app).remove("lg-test") }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun largeText() = launch(textScale = 180, contrast = true) { s -> walk(s, "large") }

    @Test @Config(qualifiers = "ar-ldrtl-w400dp-h860dp-night-xhdpi")
    fun arabicDark() = launch { s -> shot(s, "arabic-home") }

    @Test @Config(qualifiers = "w840dp-h900dp-mdpi")
    fun unfolded() = launch { s ->
        walk(s, "unfolded")
        repeat(2) { back(s); rule.waitForIdle() }
        rule.onAllNodes(hasText("Samsung Air conditioner")).onFirst().performClick()
        rule.waitUntil(120_000) { rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).fetchSemanticsNodes().isNotEmpty() }
        shot(s, "unfolded-ac")
    }

    private fun profile(name: String, act: () -> Unit) {
        val main = android.os.Looper.getMainLooper().thread
        val leaf = HashMap<String, Int>(); val own = HashMap<String, Int>(); var n = 0
        var go = true
        val t = kotlin.concurrent.thread {
            while (go) {
                val st = main.stackTrace
                if (st.isNotEmpty()) {
                    n++
                    st.map { it.className.substringBefore('$') + "." + it.methodName }.filter { it.startsWith("com.universalir") && "Test" !in it }.distinct().forEach { leaf.merge(it, 1, Int::plus) }
                    st.firstOrNull { it.className.startsWith("com.universalir") }?.let { own.merge(it.className.substringBefore('$') + "." + it.methodName + ":" + it.lineNumber, 1, Int::plus) }
                }
                Thread.sleep(1)
            }
        }
        val t0 = System.nanoTime(); act(); go = false; t.join()
        println("PROFILE $name ms=${(System.nanoTime() - t0) / 1_000_000} samples=$n")
        leaf.entries.sortedByDescending { it.value }.take(25).forEach { println("PROFILE   incl ${it.value} ${it.key}") }
        own.entries.sortedByDescending { it.value }.take(14).forEach { println("PROFILE   own ${it.value} ${it.key}") }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun profileOpenAndLeave() = launch { s ->
        val deps = app.widgetDeps()
        runBlocking {
            deps.devices().addDevice("Ztv", DeviceCategory.TELEVISION, "Samsung", null, "fullremote-samsung-tv")
            repeat(8) { deps.devices().addDevice("Dev $it", DeviceCategory.TELEVISION, "LG", null, "fullremote-lg-tv") }
        }
        await("Ztv")
        repeat(6) { round ->
            for ((dev, kind) in listOf("Ztv" to "tv", "Samsung Air conditioner" to "ac")) {
                val open = { rule.onAllNodesWithText(dev).onFirst().performClick(); rule.waitForIdle()
                    rule.waitUntil(60_000) { rule.onAllNodesWithContentDescription(str(R.string.action_back)).fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(150); rule.waitForIdle() }
                val leave = { back(s); rule.waitForIdle(); await("Ztv") }
                if (round < 5) { open(); leave() } else { profile("open-$kind", open); profile("leave-$kind", leave) }
            }
        }
    }
}
