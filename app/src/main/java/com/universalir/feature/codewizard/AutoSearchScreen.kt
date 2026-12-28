package com.universalir.feature.codewizard

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.universalir.R
import com.universalir.core.theme.LocalStatusColors
import com.universalir.core.ui.AppIcons
import com.universalir.core.ui.AppScaffold
import com.universalir.core.ui.LtrText
import com.universalir.core.ui.categoryName
import com.universalir.data.repository.CodeRepository
import com.universalir.data.repository.DeviceRepository
import com.universalir.domain.model.CodeSetSummary
import com.universalir.domain.model.DeviceSettings
import com.universalir.domain.model.LoadedCodeSet
import com.universalir.domain.model.categoryOf
import com.universalir.domain.usecase.CodeTester
import com.universalir.domain.usecase.PrepareResult
import com.universalir.domain.usecase.PreparedTest
import com.universalir.feature.devicebrowser.SaveDeviceDialog
import com.universalir.ir.protocol.DeviceCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One code that was sent during the search, kept so the user can step back to it. */
data class SentCode(val summary: CodeSetSummary, val test: PreparedTest)

data class AutoSearchState(
    val loading: Boolean = true,
    val total: Int = 0,
    val index: Int = 0,
    val sent: Int = 0,
    val running: Boolean = false,
    val started: Boolean = false,
    val current: CodeSetSummary? = null,
    /** The last codes sent, newest first: after "It reacted!" the right one is among these. */
    val recent: List<SentCode> = emptyList(),
    val finished: Boolean = false,
)

/**
 * Auto search, like on a physical universal remote: sends the power (test) code of every code set of a category (or of one brand in it),
 * one after another, until the user says the device reacted. Sets whose test signal was already sent are skipped.
 */
@HiltViewModel
class AutoSearchViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val codes: CodeRepository,
    private val devices: DeviceRepository,
    private val tester: CodeTester,
) : ViewModel() {
    val category: DeviceCategory = categoryOf(handle["category"])
    private val brandId: String? = handle["brandId"]
    /** The brand searched in; null = all brands. */
    val brandName = MutableStateFlow<String?>(null)
    private val _state = MutableStateFlow(AutoSearchState())
    val state = _state.asStateFlow()
    val rooms = devices.rooms()
    private var candidates: List<CodeSetSummary> = emptyList()
    private val sentSignals = mutableSetOf<String>()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            brandName.value = brandId?.let { codes.brand(it)?.name }
            candidates = codes.getCodeSets(null, brandId, category).first().distinctBy { it.codeSetId }
            _state.value = AutoSearchState(loading = false, total = candidates.size, finished = candidates.isEmpty())
        }
    }

    fun start() {
        if (job?.isActive == true) return
        _state.update { it.copy(running = true, started = true, finished = false) }
        job = viewModelScope.launch {
            while (_state.value.index < candidates.size) {
                val c = candidates[_state.value.index]
                _state.update { it.copy(current = c) }
                val test = (tester.prepare(c.codeSetId) as? PrepareResult.Ready)?.test
                if (test != null && sentSignals.add(signature(test))) {
                    tester.send(test)
                    _state.update { s -> s.copy(sent = s.sent + 1, recent = (listOf(SentCode(c, test)) + s.recent).take(RECENT)) }
                    delay(STEP_MS)
                }
                _state.update { it.copy(index = it.index + 1) }
            }
            _state.update { it.copy(running = false, finished = true) }
        }
    }

    /** The device reacted: stop and offer the last few codes. */
    fun stop() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    fun resend(code: SentCode) = viewModelScope.launch { tester.send(code.test) }

    fun restart() {
        stop()
        sentSignals.clear()
        _state.update { AutoSearchState(loading = false, total = candidates.size) }
    }

    fun save(code: SentCode, name: String, roomId: Long?, onSaved: (Long) -> Unit) = viewModelScope.launch {
        val ac = code.test.acState
        val settings = DeviceSettings(acState = ac, lastSentAcState = ac)
        onSaved(devices.addDevice(name, category, code.summary.brandName, code.summary.modelId, code.summary.codeSetId, roomId, settings))
    }

    /** Identity of the test signal, so sets sharing the same power code are tried only once. */
    private fun signature(t: PreparedTest): String {
        t.acState?.let { return t.set.id }
        val set = t.set as? LoadedCodeSet.CommandSet ?: return t.set.id
        val cmd = set.codes.commands.firstOrNull { it.name == t.command } ?: return t.set.id
        return if (cmd.protocol != null) "${cmd.protocol}:${cmd.address}:${cmd.command}" else "raw:${cmd.timings?.hashCode()}"
    }

    override fun onCleared() { job?.cancel() }

    companion object {
        const val STEP_MS = 1700L
        const val RECENT = 3
    }
}

@Composable
fun AutoSearchScreen(onSaved: (Long) -> Unit, onBack: () -> Unit, onAllBrands: (category: String) -> Unit, vm: AutoSearchViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val brand by vm.brandName.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle(emptyList())
    var saving by remember { mutableStateOf<SentCode?>(null) }
    val view = LocalView.current
    // Keep the screen on while codes are being sent.
    DisposableEffect(s.running) {
        view.keepScreenOn = s.running
        onDispose { view.keepScreenOn = false }
    }
    AppScaffold(stringResource(R.string.auto_title), onBack = { vm.stop(); onBack() }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                s.loading -> Unit
                !s.started -> Intro(vm.category, brand, s.total, vm::start)
                s.running -> Running(s, vm::stop)
                else -> Pick(s, onResend = vm::resend, onUse = { saving = it }, onResume = vm::start, onRestart = vm::restart,
                    onAllBrands = if (brand != null) ({ vm.stop(); onAllBrands(vm.category.name) }) else null)
            }
        }
    }
    saving?.let { code ->
        val name = listOf(code.summary.brandName, stringResource(com.universalir.core.ui.deviceWord(vm.category))).joinToString(" ")
        SaveDeviceDialog(name, rooms, onSave = { n, r -> saving = null; vm.save(code, n, r, onSaved) }, onDismiss = { saving = null }, category = vm.category)
    }
}

@Composable
private fun Intro(category: DeviceCategory, brand: String?, total: Int, onStart: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(112.dp)) {
        Icon(AppIcons.Power, null, Modifier.padding(30.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
    Spacer(Modifier.height(20.dp))
    Text(stringResource(R.string.auto_intro_title, listOfNotNull(brand, stringResource(categoryName(category))).joinToString(" ")), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.auto_intro_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    LtrText(stringResource(R.string.auto_codes, total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(28.dp))
    Button(onClick = onStart, enabled = total > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(R.string.auto_start), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Running(s: AutoSearchState, onReacted: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    LtrText(stringResource(R.string.auto_progress, s.index + 1, s.total), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(10.dp))
    LinearProgressIndicator(progress = { (s.index + 1f) / s.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    s.current?.let { c ->
        Text(c.brandName, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        LtrText(c.modelNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
    Spacer(Modifier.height(24.dp))
    Text(stringResource(R.string.auto_watch), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))
    Button(onClick = onReacted, modifier = Modifier.fillMaxWidth().height(96.dp), shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LocalStatusColors.current.success, contentColor = Color.White)) {
        Icon(AppIcons.Ok, null, Modifier.size(28.dp)); Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.auto_reacted), style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun Pick(s: AutoSearchState, onResend: (SentCode) -> Unit, onUse: (SentCode) -> Unit, onResume: () -> Unit, onRestart: () -> Unit, onAllBrands: (() -> Unit)?) {
    if (s.recent.isNotEmpty()) {
        Text(stringResource(R.string.auto_pick_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.auto_pick_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        s.recent.forEach { code ->
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(code.summary.brandName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        LtrText(code.summary.modelNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    FilledTonalButton(onClick = { onResend(code) }) { Icon(AppIcons.Power, stringResource(R.string.auto_send_again), Modifier.size(18.dp)) }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = { onUse(code) }) { Text(stringResource(R.string.trial_use)) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    if (s.finished) Text(stringResource(R.string.auto_done), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 12.dp))
    // Nothing in this brand worked: many brands sell sets made by others.
    if (s.finished && onAllBrands != null) Button(onClick = onAllBrands, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).heightIn(min = 52.dp)) { Text(stringResource(R.string.auto_try_all)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (!s.finished) OutlinedButton(onClick = onResume, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.auto_resume)) }
        OutlinedButton(onClick = onRestart, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.auto_restart)) }
    }
}
