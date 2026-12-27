package com.universalir.feature.bluetooth

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.universalir.R
import com.universalir.core.ui.AppCard
import com.universalir.core.ui.AppIcons
import com.universalir.core.ui.AppScaffold
import com.universalir.core.ui.LocalAppSettings
import com.universalir.core.ui.MousePad
import com.universalir.core.ui.PointerStream
import com.universalir.core.ui.SectionHeader
import com.universalir.core.ui.StatusPanel
import com.universalir.core.ui.VolumeKeyHandler
import com.universalir.core.ui.readableWidth
import com.universalir.data.bluetooth.BluetoothRemote
import com.universalir.data.bluetooth.BtHost
import com.universalir.data.bluetooth.BtPhase
import com.universalir.data.bluetooth.HidReports
import com.universalir.data.wifi.TvKey
import com.universalir.feature.wifi.TvRemote
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BluetoothRemoteViewModel @Inject constructor(private val remote: BluetoothRemote) : ViewModel() {
    val state = remote.state
    val permissions get() = remote.permissions
    /** Characters of the last text that a keyboard can't send. */
    val notTyped = MutableStateFlow("")
    private val pointer = PointerStream(viewModelScope) { dx, dy, scroll -> if (scroll != 0) remote.scroll(scroll) else remote.move(dx, dy) }

    fun start() = remote.start()
    fun stop() = remote.stop()
    fun connect(h: BtHost) = remote.connect(h)
    fun disconnect() = remote.disconnect()
    fun press(k: TvKey) { viewModelScope.launch { remote.press(k) } }
    fun move(dx: Float, dy: Float) = pointer.move(dx, dy)
    fun scroll(dy: Float) = pointer.scroll(dy)
    fun click(right: Boolean) { viewModelScope.launch { remote.click(right) } }
    fun type(text: String) { viewModelScope.launch { notTyped.value = remote.type(text).joinToString(" ") } }
}

/** The phone as a Bluetooth mouse, keyboard and remote: permission → Bluetooth on → choose or pair a device → remote. */
@Composable
fun BluetoothRemoteScreen(onBack: () -> Unit, vm: BluetoothRemoteViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val notTyped by vm.notTyped.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Android lets only the app in front be a Bluetooth device.
    LifecycleStartEffect(Unit) { vm.start(); onStopOrDispose { vm.stop() } }
    val context = LocalContext.current
    var asked by remember { mutableLongStateOf(0L) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        vm.start()
        // Refused at once, without a question: it was refused for good, and only the app's page in the system settings can change that.
        val activity = context as? Activity
        if (activity != null && SystemClock.elapsedRealtime() - asked < 500 && granted.any { (p, ok) -> !ok && !activity.shouldShowRequestPermissionRationale(p) })
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
    }
    val askSystem = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.start() }

    val failed = stringResource(R.string.bt_failed)
    var seen by remember { mutableStateOf(state.failures) }
    LaunchedEffect(state.failures) { if (state.failures > seen) { seen = state.failures; snackbar.showSnackbar(failed) } else seen = state.failures }
    val notTypedText = stringResource(R.string.bt_not_typed, notTyped)
    LaunchedEffect(notTyped) { if (notTyped.isNotBlank()) { snackbar.showSnackbar(notTypedText); vm.notTyped.value = "" } }

    val connected = state.phase == BtPhase.CONNECTED
    VolumeKeyHandler(connected && LocalAppSettings.current.volumeKeys) { up, _ -> vm.press(if (up) TvKey.VOL_UP else TvKey.VOL_DOWN) }

    AppScaffold(stringResource(R.string.nav_bluetooth), onBack = onBack, snackbar = snackbar, actions = {
        if (connected || state.phase == BtPhase.CONNECTING) TextButton(onClick = vm::disconnect) { Text(stringResource(if (connected) R.string.bt_disconnect else R.string.action_cancel)) }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).readableWidth(560.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            when (state.phase) {
                BtPhase.UNSUPPORTED -> StatusPanel(AppIcons.Mouse, stringResource(R.string.bt_unsupported_title), stringResource(R.string.bt_unsupported_body),
                    actionLabel = stringResource(R.string.action_back), onAction = onBack)
                BtPhase.NEEDS_PERMISSION -> StatusPanel(AppIcons.Mouse, stringResource(R.string.bt_permission_title), stringResource(R.string.bt_permission_body),
                    actionLabel = stringResource(R.string.bt_allow), onAction = { asked = SystemClock.elapsedRealtime(); askPermission.launch(vm.permissions.toTypedArray()) })
                BtPhase.BLUETOOTH_OFF -> StatusPanel(AppIcons.Mouse, stringResource(R.string.bt_off_title), stringResource(R.string.add_bluetooth_body),
                    actionLabel = stringResource(R.string.bt_turn_on), onAction = { runCatching { askSystem.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } })
                BtPhase.STARTING -> CircularProgressIndicator(Modifier.padding(48.dp))
                BtPhase.FAILED -> StatusPanel(AppIcons.Mouse, stringResource(R.string.bt_start_failed_title), stringResource(R.string.bt_start_failed_body),
                    actionLabel = stringResource(R.string.bt_retry), onAction = vm::start)
                BtPhase.READY, BtPhase.CONNECTING -> Devices(state.hosts, connecting = state.host?.takeIf { state.phase == BtPhase.CONNECTING }, onConnect = vm::connect, onVisible = {
                    runCatching { askSystem.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 180)) }
                })
                BtPhase.CONNECTED -> {
                    Text(stringResource(R.string.bt_connected, state.host?.name.orEmpty()), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Spacer(Modifier.height(16.dp))
                    TvRemote(HidReports.KEYS.keys, emptySet(), vm::press, launch = {},
                        mouse = { MousePad(vm::move, { vm.click(false) }, vm::scroll, onRightClick = { vm.click(true) }) }, onType = vm::type)
                }
            }
        }
    }
}

@Composable
private fun Devices(hosts: List<BtHost>, connecting: BtHost?, onConnect: (BtHost) -> Unit, onVisible: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bt_pair_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.bt_pair_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onVisible, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(stringResource(R.string.bt_visible)) }
    }
    if (hosts.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    SectionHeader(stringResource(R.string.bt_paired))
    hosts.forEach { h ->
        AppCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { onConnect(h) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = MaterialTheme.typography.titleSmall)
                    if (h.address == connecting?.address) Text(stringResource(R.string.bt_connecting), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                if (h.address == connecting?.address) { Spacer(Modifier.width(12.dp)); CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
            }
        }
    }
}
