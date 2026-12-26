package com.universalir.app.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.universalir.core.ui.pageEnter
import com.universalir.core.ui.pageExit
import com.universalir.feature.about.AboutScreen
import com.universalir.feature.acremote.AcRemoteScreen
import com.universalir.feature.codeexplorer.CodeExplorerScreen
import com.universalir.feature.codeexplorer.CodeSetDetailScreen
import com.universalir.feature.codewizard.CodeWizardScreen
import com.universalir.feature.customremote.CustomRemoteDesignerScreen
import com.universalir.feature.database.DatabaseScreen
import com.universalir.feature.devicebrowser.AddDeviceScreen
import com.universalir.feature.devicebrowser.BrandSelectionScreen
import com.universalir.feature.devicebrowser.ModelSelectionScreen
import com.universalir.feature.devices.SavedDevicesScreen
import com.universalir.feature.diagnostics.HardwareDiagnosticsScreen
import com.universalir.feature.diagnostics.ProtocolDiagnosticsScreen
import com.universalir.feature.favorites.FavoritesScreen
import com.universalir.feature.home.HomeScreen
import com.universalir.feature.onboarding.OnboardingScreen
import com.universalir.feature.onboarding.StartupScreen
import com.universalir.feature.remote.CommandRemoteScreen
import com.universalir.feature.remote.LayoutEditorScreen
import com.universalir.feature.remote.RemoteRouterScreen
import com.universalir.feature.rooms.RoomDetailScreen
import com.universalir.feature.rooms.RoomsScreen
import com.universalir.feature.settings.SettingsScreen
import com.universalir.feature.wifi.WifiDiscoveryScreen
import com.universalir.feature.wifi.WifiRemoteScreen

object Routes {
    const val STARTUP = "startup"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val HARDWARE = "hardware"
    const val ADD = "add"
    const val BRANDS = "brands/{category}"
    const val MODELS = "models/{category}/{brandId}"
    const val WIZARD = "wizard/{category}/{brandId}?modelId={modelId}"
    const val AUTO_SEARCH = "autosearch/{category}"
    const val REMOTE = "remote/{deviceId}"
    const val AC_REMOTE = "ac/{deviceId}"
    const val CMD_REMOTE = "cmd/{deviceId}"
    const val DEVICES = "devices"
    const val ROOMS = "rooms"
    const val LAYOUT = "layout/{deviceId}"
    const val ROOM = "room/{roomId}"
    const val FAVORITES = "favorites"
    const val DESIGNER = "designer?deviceId={deviceId}"
    const val EXPLORER = "explorer"
    const val CODESET = "codeset/{codeSetId}"
    const val PROTOCOLS = "protocols?protocolId={protocolId}"
    const val DATABASE = "database"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val WIFI = "wifi"
    const val BLUETOOTH = "bluetooth"
    const val WIFI_REMOTE = "wifi/{wifiId}"

    fun brands(category: String) = "brands/$category"
    fun models(category: String, brandId: String) = "models/$category/${Uri.encode(brandId)}"
    fun wizard(category: String, brandId: String, modelId: String? = null) =
        "wizard/$category/${Uri.encode(brandId)}" + (modelId?.let { "?modelId=${Uri.encode(it)}" } ?: "")
    fun autoSearch(category: String) = "autosearch/$category"
    fun remote(deviceId: Long) = "remote/$deviceId"
    fun room(roomId: Long) = "room/$roomId"
    fun layout(deviceId: Long) = "layout/$deviceId"
    fun wifiRemote(id: String) = "wifi/${Uri.encode(id)}"
    fun acRemote(deviceId: Long) = "ac/$deviceId"
    fun cmdRemote(deviceId: Long) = "cmd/$deviceId"
    fun designer(deviceId: Long? = null) = "designer" + (deviceId?.let { "?deviceId=$it" } ?: "")
    fun codeSet(id: String) = "codeset/${Uri.encode(id)}"
    fun protocols(protocolId: String? = null) = "protocols" + (protocolId?.let { "?protocolId=${Uri.encode(it)}" } ?: "")
}

/**
 * Navigation from one screen. Taps on a screen that is already leaving (a second tap on Back or on a row while the pages
 * animate) are ignored; otherwise two quick Back taps emptied the back stack and left the app on a blank page.
 */
class ScreenNav(private val controller: NavController, private val entry: NavBackStackEntry) {
    private val active get() = controller.currentBackStackEntry?.id == entry.id

    fun navigate(route: String, options: NavOptionsBuilder.() -> Unit = {}) {
        if (active) controller.navigate(route) { launchSingleTop = true; options() }
    }

    /** For the screens below: `nav` navigates, `back` is the Back action. */
    val nav: ScreenNav get() = this
    val back: () -> Unit = { if (active && controller.previousBackStackEntry != null) controller.popBackStack() }
}

private fun NavGraphBuilder.screen(controller: NavController, route: String, arguments: List<NamedNavArgument> = emptyList(), content: @Composable ScreenNav.() -> Unit) =
    composable(route, arguments) { entry -> remember(controller, entry) { ScreenNav(controller, entry) }.content() }

private val passThrough = setOf(Routes.STARTUP, Routes.REMOTE)

@Composable
fun AppNavHost(controller: NavHostController = rememberNavController(), openDevice: Long? = null, onDeviceOpened: () -> Unit = {}) {
    // Widget/shortcut launches: wait until startup has landed on home, then open the device remote on top of it.
    val entry by controller.currentBackStackEntryAsState()
    LaunchedEffect(openDevice, entry?.destination?.route) {
        val route = entry?.destination?.route
        if (openDevice != null && route != null && route != Routes.STARTUP && route != Routes.ONBOARDING) {
            controller.navigate(Routes.remote(openDevice)) { launchSingleTop = true }
            onDeviceOpened()
        }
    }
    NavHost(
        navController = controller,
        startDestination = Routes.STARTUP,
        // Startup and the remote router only pass through to the next screen, so leaving them just fades.
        enterTransition = { if (initialState.destination.route in passThrough) fadeIn() else pageEnter(forward = true) },
        exitTransition = { if (initialState.destination.route in passThrough) fadeOut() else pageExit(forward = true) },
        popEnterTransition = { pageEnter(forward = false) },
        popExitTransition = { pageExit(forward = false) },
    ) {
        screen(controller, Routes.STARTUP) {
            StartupScreen(onReady = { onboarding ->
                nav.navigate(if (onboarding) Routes.ONBOARDING else Routes.HOME) { popUpTo(Routes.STARTUP) { inclusive = true } }
            })
        }
        screen(controller, Routes.ONBOARDING) {
            OnboardingScreen(onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } } })
        }
        screen(controller, Routes.HOME) { HomeScreen(nav) }
        screen(controller, Routes.HARDWARE) { HardwareDiagnosticsScreen(onBack = back) }
        screen(controller, Routes.ADD) {
            AddDeviceScreen(
                onCategory = { nav.navigate(Routes.brands(it.name)) },
                onCustom = { nav.navigate(Routes.designer()) },
                onImport = { nav.navigate(Routes.DATABASE) },
                onWifi = { nav.navigate(Routes.WIFI) },
                onBack = back,
            )
        }
        screen(controller, Routes.BRANDS, listOf(navArgument("category") { type = NavType.StringType })) {
            BrandSelectionScreen(
                onBrand = { cat, brandId -> nav.navigate(Routes.models(cat, brandId)) },
                onAutoSearch = { nav.navigate(Routes.autoSearch(it)) },
                onBack = back,
            )
        }
        screen(controller, Routes.MODELS, listOf(navArgument("category") { type = NavType.StringType }, navArgument("brandId") { type = NavType.StringType })) {
            ModelSelectionScreen(
                onSaved = { id -> nav.navigate(Routes.remote(id)) { popUpTo(Routes.HOME) } },
                onWizard = { cat, brand, model -> nav.navigate(Routes.wizard(cat, brand, model)) },
                onAutoSearch = { nav.navigate(Routes.autoSearch(it)) },
                onCodeSet = { nav.navigate(Routes.codeSet(it)) },
                onBack = back,
            )
        }
        screen(controller,
            Routes.WIZARD,
            listOf(
                navArgument("category") { type = NavType.StringType },
                navArgument("brandId") { type = NavType.StringType },
                navArgument("modelId") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) {
            CodeWizardScreen(onSaved = { id -> nav.navigate(Routes.remote(id)) { popUpTo(Routes.HOME) } }, onBack = back)
        }
        screen(controller, Routes.AUTO_SEARCH, listOf(navArgument("category") { type = NavType.StringType })) {
            com.universalir.feature.codewizard.AutoSearchScreen(onSaved = { id -> nav.navigate(Routes.remote(id)) { popUpTo(Routes.HOME) } }, onBack = back)
        }
        screen(controller, Routes.REMOTE, listOf(navArgument("deviceId") { type = NavType.LongType })) {
            RemoteRouterScreen(
                onAc = { id -> nav.navigate(Routes.acRemote(id)) { popUpTo(Routes.REMOTE) { inclusive = true } } },
                onCommands = { id -> nav.navigate(Routes.cmdRemote(id)) { popUpTo(Routes.REMOTE) { inclusive = true } } },
                onBack = back,
            )
        }
        screen(controller, Routes.AC_REMOTE, listOf(navArgument("deviceId") { type = NavType.LongType })) {
            AcRemoteScreen(onBack = back, onDiagnostics = { nav.navigate(Routes.protocols(it)) })
        }
        screen(controller, Routes.CMD_REMOTE, listOf(navArgument("deviceId") { type = NavType.LongType })) {
            CommandRemoteScreen(onBack = back, onDesigner = { nav.navigate(Routes.designer(it)) }, onDiagnostics = { nav.navigate(Routes.protocols()) },
                onEditLayout = { nav.navigate(Routes.layout(it)) })
        }
        screen(controller, Routes.DEVICES) { SavedDevicesScreen(onOpen = { nav.navigate(Routes.remote(it)) }, onAdd = { nav.navigate(Routes.ADD) }, onBack = back) }
        screen(controller, Routes.ROOMS) { RoomsScreen(onOpenRoom = { nav.navigate(Routes.room(it)) }, onBack = back) }
        screen(controller, Routes.ROOM, listOf(navArgument("roomId") { type = NavType.LongType })) {
            RoomDetailScreen(onOpenDevice = { nav.navigate(Routes.remote(it)) }, onBack = back)
        }
        screen(controller, Routes.FAVORITES) { FavoritesScreen(onOpenDevice = { nav.navigate(Routes.remote(it)) }, onBack = back) }
        screen(controller, Routes.DESIGNER, listOf(navArgument("deviceId") { type = NavType.LongType; defaultValue = -1L })) {
            CustomRemoteDesignerScreen(onDone = { id -> nav.navigate(Routes.remote(id)) { popUpTo(Routes.HOME) } }, onBack = back)
        }
        screen(controller, Routes.EXPLORER) { CodeExplorerScreen(onCodeSet = { nav.navigate(Routes.codeSet(it)) }, onBack = back) }
        screen(controller, Routes.CODESET, listOf(navArgument("codeSetId") { type = NavType.StringType })) {
            CodeSetDetailScreen(onBack = back, onProtocol = { nav.navigate(Routes.protocols(it)) })
        }
        screen(controller, Routes.PROTOCOLS, listOf(navArgument("protocolId") { type = NavType.StringType; nullable = true; defaultValue = null })) {
            ProtocolDiagnosticsScreen(onBack = back)
        }
        screen(controller, Routes.DATABASE) { DatabaseScreen(onBack = back) }
        screen(controller, Routes.SETTINGS) {
            SettingsScreen(
                onBack = back,
                onDiagnostics = { nav.navigate(Routes.HARDWARE) },
                onDatabase = { nav.navigate(Routes.DATABASE) },
                onAbout = { nav.navigate(Routes.ABOUT) },
                onProtocols = { nav.navigate(Routes.protocols()) },
                onExplorer = { nav.navigate(Routes.EXPLORER) },
                onOnboarding = { nav.navigate(Routes.ONBOARDING) },
                onBluetooth = { nav.navigate(Routes.BLUETOOTH) },
            )
        }
        screen(controller, Routes.ABOUT) { AboutScreen(onBack = back) }
        screen(controller, Routes.LAYOUT, listOf(navArgument("deviceId") { type = NavType.LongType })) { LayoutEditorScreen(onBack = back) }
        screen(controller, Routes.BLUETOOTH) { com.universalir.feature.bluetooth.BluetoothRemoteScreen(onBack = back) }
        screen(controller, Routes.WIFI) { WifiDiscoveryScreen(onBack = back, onOpen = { nav.navigate(Routes.wifiRemote(it)) }) }
        screen(controller, Routes.WIFI_REMOTE, listOf(navArgument("wifiId") { type = NavType.StringType })) { WifiRemoteScreen(onBack = back) }
    }
}
