package com.universalir

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.universalir.app.navigation.AppNavHost
import com.universalir.core.theme.UniversalIrTheme
import com.universalir.core.theme.isDark
import com.universalir.core.ui.AppMotion
import com.universalir.core.ui.LocalAppSettings
import com.universalir.core.ui.leave
import com.universalir.feature.onboarding.StartupGate
import com.universalir.data.repository.SettingsRepository
import com.universalir.data.repository.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/** AppCompatActivity so per-app language (Arabic/Hebrew/English) works below API 33 too. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    /** Device to open once the app reaches home; set by widgets and shortcuts via [EXTRA_DEVICE_ID]. */
    private val openDevice = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        // The splash stays until the app knows what to show, then its icon grows and fades into the first screen.
        val launchedAt = android.os.SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { StartupGate.hold && android.os.SystemClock.uptimeMillis() - launchedAt < 1_500 }
        splash.setOnExitAnimationListener { it.leave() }
        super.onCreate(savedInstanceState)
        // Read the stored theme before the first frame so window, splash and system bars match the
        // app theme instead of the system one (a DataStore read is a few ms; it runs once per launch).
        val initial = runBlocking { settingsRepository.settings.first() }
        applyNightMode(initial.theme)
        readDeviceExtra(intent)
        AppMotion.level = initial.motion
        setContent(parent = AppMotion.recomposer(this)) {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = initial)
            val dark = settings.theme.isDark()
            androidx.compose.runtime.SideEffect { AppMotion.level = settings.motion }
            DisposableEffect(settings.theme, dark) {
                applyNightMode(settings.theme)
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                // No grey "contrast" strip behind the system navigation bar: the app's own background shows there.
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    window.isNavigationBarContrastEnforced = false
                    window.isStatusBarContrastEnforced = false
                }
                onDispose {}
            }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                UniversalIrTheme(themeMode = settings.theme, buttonSize = settings.buttonSize, accent = settings.accent, pureBlack = settings.pureBlack, customAccent = settings.customAccent, glass = settings.glass,
                    textScale = settings.textScale, boldText = settings.boldText, highContrast = settings.highContrast) {
                    val pending by openDevice.collectAsStateWithLifecycle()
                    // One themed surface under every screen: sets the default text colour (onBackground),
                    // so screens without their own Scaffold/Surface never fall back to black text in dark mode.
                    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                        com.universalir.core.ui.ProvideHinge { AppNavHost(openDevice = pending, onDeviceOpened = { openDevice.value = null }) }
                    }
                }
            }
        }
    }

    // Phone volume buttons -> the open remote's Volume +/- (when a remote screen registered a handler).
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val up = when (keyCode) { android.view.KeyEvent.KEYCODE_VOLUME_UP -> true; android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> false; else -> null }
        val h = com.universalir.core.ui.VolumeKeys.handler
        if (up != null && h != null && h(up, event.repeatCount > 0)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val vol = keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        if (vol && com.universalir.core.ui.VolumeKeys.handler != null) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readDeviceExtra(intent)
    }

    private fun readDeviceExtra(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_DEVICE_ID, -1L) ?: -1L
        if (id > 0) openDevice.value = id
        intent?.removeExtra(EXTRA_DEVICE_ID)
    }

    companion object {
        const val EXTRA_DEVICE_ID = "com.universalir.extra.DEVICE_ID"
    }

    private fun applyNightMode(theme: ThemeMode) {
        val mode = when (theme) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }
}
