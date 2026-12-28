package com.universalir.feature.devicebrowser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.universalir.R
import com.universalir.core.ui.pressBounce
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.lazy.itemsIndexed
import com.universalir.core.theme.LocalStatusColors
import com.universalir.core.ui.AppScaffold
import com.universalir.core.ui.LtrText
import com.universalir.core.ui.Pill
import com.universalir.core.ui.SectionHeader
import com.universalir.core.ui.StatusPanel
import com.universalir.core.ui.VerificationBadge
import com.universalir.core.ui.categoryIcon
import com.universalir.core.ui.categoryName
import com.universalir.core.ui.verificationDescription
import com.universalir.data.local.BrandEntity
import com.universalir.data.local.RoomEntity
import com.universalir.data.repository.CodeRepository
import com.universalir.data.repository.DeviceRepository
import com.universalir.data.repository.SettingsRepository
import com.universalir.domain.model.CodeSetSummary
import com.universalir.domain.model.DeviceSettings
import com.universalir.domain.usecase.CodeTester
import com.universalir.domain.usecase.PrepareResult
import com.universalir.domain.usecase.PreparedTest
import com.universalir.domain.usecase.SendOutcome
import com.universalir.core.ui.describeOutcome
import kotlinx.coroutines.flow.update
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.universalir.domain.model.categoryOf
import com.universalir.ir.protocol.DeviceCategory
import com.universalir.ir.protocol.ProtocolRegistry
import com.universalir.ir.protocol.VerificationLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

const val ANY_BRAND = "__any__"

// ------------------------------------------------------------------ Page 5: Add device

@Composable
fun AddDeviceScreen(onCategory: (DeviceCategory) -> Unit, onCustom: () -> Unit, onImport: () -> Unit, onWifi: () -> Unit, onBack: () -> Unit) {
    AppScaffold(stringResource(R.string.add_title), onBack = onBack) { padding ->
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(DeviceCategory.entries.toList()) { cat ->
                AddTile(com.universalir.core.ui.lookOf(cat, null), stringResource(categoryName(cat))) { onCategory(cat) }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { SectionHeader(stringResource(R.string.set_more), Modifier.padding(top = 8.dp)) }
            item { AddTile(com.universalir.core.ui.DeviceLook(com.universalir.core.ui.AppIcons.Wifi, com.universalir.core.ui.deviceGradients[5], "wifi", 5), stringResource(R.string.nav_wifi), onWifi) }
            item { AddTile(com.universalir.core.ui.DeviceLook(Icons.Filled.Dashboard, com.universalir.core.ui.deviceGradients[1], "custom", 1), stringResource(R.string.add_custom), onCustom) }
            item { AddTile(com.universalir.core.ui.DeviceLook(Icons.Filled.FileOpen, com.universalir.core.ui.deviceGradients[7], "import", 7), stringResource(R.string.add_import), onImport) }
        }
    }
}

@Composable
private fun AddTile(look: com.universalir.core.ui.DeviceLook, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.pressBounce(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 22.dp, horizontal = 12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            com.universalir.core.ui.DeviceAvatar(look, size = 60.dp)
            Spacer(Modifier.height(12.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

// ------------------------------------------------------------------ Page 6: Brand selection

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BrandSelectionViewModel @Inject constructor(
    handle: SavedStateHandle,
    codes: CodeRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val category: DeviceCategory = categoryOf(handle["category"])
    val query = MutableStateFlow("")
    val brands = query.flatMapLatest { codes.searchBrands(it, category) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val recent = combine(settings.settings.map { it.recentBrands }, codes.getBrands(category)) { ids, all ->
        ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun remember(brandId: String) = viewModelScope.launch { if (brandId != ANY_BRAND) settings.addRecentBrand(brandId) }
}

@Composable
fun BrandSelectionScreen(
    onBrand: (category: String, brandId: String) -> Unit, onBack: () -> Unit, onAutoSearch: ((String) -> Unit)? = null,
    vm: BrandSelectionViewModel = hiltViewModel(),
) {
    val brands by vm.brands.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val pick: (String) -> Unit = { id -> vm.remember(id); onBrand(vm.category.name, id) }

    AppScaffold(stringResource(R.string.brand_title, stringResource(categoryName(vm.category))), onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                OutlinedTextField(
                    query, { vm.query.value = it }, Modifier.fillMaxWidth().padding(16.dp), singleLine = true,
                    placeholder = { Text(stringResource(R.string.brand_search_hint)) },
                )
            }
            if (query.isBlank() && onAutoSearch != null && vm.category != DeviceCategory.AIR_CONDITIONER) item {
                AutoSearchCard(Modifier.padding(horizontal = 16.dp)) { onAutoSearch(vm.category.name) }
            }
            if (query.isBlank()) {
                val popular = brands.orEmpty().filter { it.popular }
                if (recent.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.brand_recent)) }
                    item { ChipRow(recent, pick) }
                }
                if (popular.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.brand_popular)) }
                    item { ChipRow(popular, pick) }
                }
                item { SectionHeader(stringResource(R.string.brand_all)) }
            }
            val list = brands
            if (list != null && list.isEmpty()) {
                item {
                    StatusPanel(Icons.Filled.SearchOff, stringResource(R.string.state_no_codes_title), stringResource(R.string.brand_none_body),
                        actionLabel = stringResource(R.string.brand_unknown), onAction = { pick(ANY_BRAND) })
                }
            }
            items(list.orEmpty(), key = { it.id }) { b ->
                Surface(onClick = { pick(b.id) }, color = MaterialTheme.colorScheme.background) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(b.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (b.popular) Pill(stringResource(R.string.brand_popular_tag), MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    OutlinedButton(onClick = { pick(ANY_BRAND) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.brand_unknown))
                    }
                    Text(stringResource(R.string.brand_unknown_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun ChipRow(brands: List<BrandEntity>, onPick: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(brands, key = { it.id }) { b -> AssistChip(onClick = { onPick(b.id) }, label = { Text(b.name) }) }
    }
}

// ------------------------------------------------------------------ Page 7: Model selection

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ModelSelectionViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val codes: CodeRepository,
    private val devices: DeviceRepository,
    private val tester: CodeTester,
) : ViewModel() {
    val category: DeviceCategory = categoryOf(handle["category"])
    val brandId: String = handle["brandId"] ?: ANY_BRAND
    val brandName = MutableStateFlow("")
    val query = MutableStateFlow("")
    val selectedModel = MutableStateFlow<String?>(null)
    val protocolFilter = MutableStateFlow<String?>(null)
    val rooms = devices.rooms().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val brandArg get() = brandId.takeIf { it != ANY_BRAND }

    val models = query.flatMapLatest { q ->
        if (brandArg != null) codes.getModels(brandArg!!, category, q) else codes.searchDevices(q.ifBlank { "" }, category)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val codeSets = combine(selectedModel, protocolFilter) { m, p -> m to p }
        .flatMapLatest { (m, p) -> codes.getCodeSets(m, brandArg, category, p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch { brandName.value = brandArg?.let { codes.brand(it)?.name } ?: "" }
    }

    fun save(summary: CodeSetSummary, name: String, roomId: Long?, onSaved: (Long) -> Unit) = viewModelScope.launch {
        // A successful trial seeds the AC remote with the state that was just sent.
        val tested = trial.value?.takeIf { it.summary.codeSetId == summary.codeSetId }?.test?.acState
        val settings = DeviceSettings(acState = tested, lastSentAcState = tested)
        val id = devices.addDevice(name, category, summary.brandName, summary.modelId, summary.codeSetId, roomId, settings)
        trial.value = null
        onSaved(id)
    }

    // ---------------------------------------------------------------- Test before adding

    val trial = MutableStateFlow<TrialState?>(null)

    /** Opens the trial for [summary] and sends its test command once (the user pressed Test). */
    fun startTrial(summary: CodeSetSummary) = viewModelScope.launch {
        trial.value = TrialState(summary)
        when (val r = tester.prepare(summary.codeSetId)) {
            is PrepareResult.Error -> trial.update { it?.copy(error = r.reason) }
            is PrepareResult.Ready -> {
                trial.update { it?.copy(test = r.test) }
                sendTrial()
            }
        }
    }

    fun sendTrial() = viewModelScope.launch {
        val t = trial.value?.test ?: return@launch
        if (trial.value?.sending == true) return@launch
        trial.update { it?.copy(sending = true) }
        val outcome = tester.send(t)
        trial.update { s ->
            if (outcome == null) s?.copy(sending = false)
            else s?.copy(sending = false, outcome = outcome, awaitingAnswer = outcome is SendOutcome.Success)
        }
    }

    fun pickTrialKey(command: String) {
        trial.update { s -> s?.copy(test = s.test?.copy(command = command), awaitingAnswer = false, outcome = null) }
    }

    fun turnAcOffAfterTrial() = viewModelScope.launch { trial.value?.test?.let { tester.turnAcOff(it) } }

    /** Records the answer. "No" moves to the next code set in the list but does not send it yet. */
    fun answerTrial(worked: Boolean, onWorked: (CodeSetSummary) -> Unit) = viewModelScope.launch {
        val s = trial.value ?: return@launch
        if (s.outcome is SendOutcome.Success) {
            codes.recordVerificationResult(s.summary.codeSetId, s.summary.modelId, s.test?.label ?: "test", if (worked) "WORKED" else "NO_RESPONSE")
        }
        if (worked) {
            trial.update { it?.copy(awaitingAnswer = false) }
            onWorked(s.summary)
            return@launch
        }
        val list = codeSets.value.orEmpty().distinctBy { it.codeSetId }
        val next = list.getOrNull(list.indexOfFirst { it.codeSetId == s.summary.codeSetId } + 1)
        if (next == null) {
            trial.update { it?.copy(awaitingAnswer = false, noMore = true) }
            return@launch
        }
        trial.value = TrialState(next)
        when (val r = tester.prepare(next.codeSetId)) {
            is PrepareResult.Error -> trial.update { it?.copy(error = r.reason) }
            is PrepareResult.Ready -> trial.update { it?.copy(test = r.test) }
        }
    }

    fun closeTrial() { trial.value = null }
}

data class TrialState(
    val summary: CodeSetSummary,
    val test: PreparedTest? = null,
    val error: String? = null,
    val sending: Boolean = false,
    val outcome: SendOutcome? = null,
    val awaitingAnswer: Boolean = false,
    val noMore: Boolean = false,
)

@Composable
fun ModelSelectionScreen(
    onSaved: (Long) -> Unit,
    onWizard: (category: String, brandId: String, modelId: String?) -> Unit,
    onAutoSearch: (category: String, brandId: String?) -> Unit = { _, _ -> },
    onCodeSet: (String) -> Unit,
    onBack: () -> Unit,
    vm: ModelSelectionViewModel = hiltViewModel(),
) {
    val models by vm.models.collectAsStateWithLifecycle()
    val codeSets by vm.codeSets.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val selected by vm.selectedModel.collectAsStateWithLifecycle()
    val protocol by vm.protocolFilter.collectAsStateWithLifecycle()
    val brandName by vm.brandName.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<CodeSetSummary?>(null) }
    var warned by remember { mutableStateOf(false) }
    val trial by vm.trial.collectAsStateWithLifecycle()

    val title = if (vm.brandId == ANY_BRAND) stringResource(R.string.model_title_any) else stringResource(R.string.model_title, brandName)
    AppScaffold(title, onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {
            val manyModels = (models?.size ?: 0) > 1
            if (manyModels || query.isNotBlank() || (codeSets?.size ?: 0) > 5) item {
                OutlinedTextField(
                    query, { vm.query.value = it; vm.selectedModel.value = null }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    singleLine = true, shape = MaterialTheme.shapes.extraLarge, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.model_search_hint), maxLines = 1) },
                )
            }
            item {
                val auto = vm.category != DeviceCategory.AIR_CONDITIONER
                HelpChoices(
                    brandName,
                    onWizard = { onWizard(vm.category.name, vm.brandId, selected) },
                    onAutoBrand = if (auto && brandName.isNotBlank()) ({ onAutoSearch(vm.category.name, vm.brandId) }) else null,
                    onAutoAll = if (auto) ({ onAutoSearch(vm.category.name, null) }) else null,
                )
            }
            if (manyModels) item { SectionHeader(stringResource(R.string.model_models)) }
            if (manyModels) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected == null, { vm.selectedModel.value = null }, label = { Text(stringResource(R.string.model_all)) }) }
                    items(models.orEmpty().take(24), key = { it.modelId }) { m ->
                        FilterChip(selected == m.modelId, { vm.selectedModel.value = if (selected == m.modelId) null else m.modelId },
                            label = { LtrText(if (vm.brandId == ANY_BRAND) "${m.brandName} ${m.modelNumber}" else m.modelNumber, maxLines = 1) })
                    }
                }
            }
            item {
                val acProtocols = ProtocolRegistry.acProtocols.map { it.info.id }
                if (vm.category == DeviceCategory.AIR_CONDITIONER) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(acProtocols + "smartir_table") { p ->
                            FilterChip(protocol == p, { vm.protocolFilter.value = if (protocol == p) null else p }, label = { LtrText(p, maxLines = 1) })
                        }
                    }
                }
            }
            val sets = codeSets
            val recommended = sets.orEmpty().filter { it.codeSetId.startsWith("fullremote-") }
            val others = sets.orEmpty().filterNot { it.codeSetId.startsWith("fullremote-") }
            if (recommended.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.codes_recommended)) }
                items(recommended, key = { "r" + it.codeSetId + it.modelId }) { s ->
                    CodeSetCard(s, onClick = { pending = s; warned = false }, onInfo = { onCodeSet(s.codeSetId) }, onTest = { vm.startTrial(s) },
                        showBrand = vm.brandId == ANY_BRAND, recommended = true)
                }
            }
            if (others.isNotEmpty()) item {
                SectionHeader(if (recommended.isEmpty()) stringResource(R.string.model_code_sets) else stringResource(R.string.codes_more, others.size))
            }
            if (sets != null && sets.isEmpty()) {
                item {
                    StatusPanel(Icons.Filled.SearchOff, stringResource(R.string.state_no_codes_title), stringResource(R.string.state_no_codes_body),
                        actionLabel = stringResource(R.string.add_import), onAction = onBack)
                }
            }
            itemsIndexed(others, key = { _, it -> it.codeSetId + it.modelId }) { i, s ->
                CodeSetCard(s, onClick = { pending = s; warned = false }, onInfo = { onCodeSet(s.codeSetId) }, onTest = { vm.startTrial(s) },
                    index = i + 1, showBrand = vm.brandId == ANY_BRAND)
            }
        }
    }

    trial?.let { t ->
        if (pending == null) {
            val list = codeSets.orEmpty().distinctBy { it.codeSetId }
            TrialDialog(
                t, position = list.indexOfFirst { it.codeSetId == t.summary.codeSetId } + 1, total = list.size,
                isAc = vm.category == DeviceCategory.AIR_CONDITIONER,
                onSend = { vm.sendTrial() },
                // The user just confirmed it works on their device, so no unverified warning.
                onYes = { vm.answerTrial(true) { worked -> pending = worked; warned = true } },
                onNo = { vm.answerTrial(false) {} },
                onPickKey = vm::pickTrialKey,
                onTurnOff = { vm.turnAcOffAfterTrial() },
                onClose = vm::closeTrial,
            )
        }
    }

    pending?.let { s ->
        val needsWarning = false
        if (needsWarning) {
            UnverifiedWarning(s, onContinue = { warned = true }, onDismiss = { pending = null })
        } else {
            SaveDeviceDialog(
                category = vm.category,
                defaultName = listOf(s.brandName, stringResource(com.universalir.core.ui.deviceWord(vm.category))).joinToString(" "),
                rooms = rooms,
                onSave = { name, room -> vm.save(s, name, room, onSaved); pending = null },
                onDismiss = { pending = null },
            )
        }
    }
}

@Composable
fun CodeSetCard(
    s: CodeSetSummary, onClick: () -> Unit, onInfo: () -> Unit, onTest: (() -> Unit)? = null, index: Int? = null, showBrand: Boolean = false,
    recommended: Boolean = false,
) {
    // With a Test action, tapping the card tests it (the common first step); "Use" saves it.
    Surface(onClick = onTest ?: onClick, shape = RoundedCornerShape(20.dp),
        color = if (recommended) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (recommended) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        BoxWithConstraints {
            val inline = maxWidth >= 340.dp && onTest != null
            val model = s.remoteModel?.takeIf { it.isNotBlank() } ?: s.modelNumber
            val details = listOfNotNull(
                if (recommended) stringResource(R.string.codes_recommended) else null,
                s.commandCount.takeIf { it > 0 }?.let { stringResource(R.string.codeset_keys, it) },
                s.protocolId.takeIf { it.isNotBlank() && it != "raw" && it != "smartir_table" && it != "mixed" },
            ).joinToString(" · ")
            Column(Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The badge doubles as the details button (the "i" took room from the name).
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(onClickLabel = stringResource(R.string.action_details), onClick = onInfo), contentAlignment = Alignment.Center) {
                        if (recommended) Icon(com.universalir.core.ui.AppIcons.Star, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        else if (index != null) Text("$index", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        else Icon(com.universalir.core.ui.AppIcons.Remote, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (showBrand) "${s.brandName} $model" else model, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (recommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (inline) {
                        Spacer(Modifier.width(6.dp))
                        FilledTonalIconButton(onClick = onTest!!, Modifier.size(40.dp)) {
                            Icon(com.universalir.core.ui.AppIcons.Power, stringResource(R.string.trial_test), Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Button(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(40.dp)) {
                            Text(stringResource(R.string.trial_use_short), maxLines = 1)
                        }
                    } else if (onTest == null) {
                        IconButton(onClick = onInfo) { Icon(Icons.Outlined.Info, stringResource(R.string.action_details), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                if (!inline && onTest != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTest, Modifier.weight(1f).height(40.dp)) {
                            Icon(com.universalir.core.ui.AppIcons.Power, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.trial_test), maxLines = 1)
                        }
                        Button(onClick = onClick, Modifier.weight(1f).height(40.dp)) { Text(stringResource(R.string.trial_use), maxLines = 1) }
                    }
                }
            }
        }
    }
}

/** Test-before-adding: send one safe command, then the user says whether the device reacted. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TrialDialog(
    t: TrialState, position: Int, total: Int, isAc: Boolean,
    onSend: () -> Unit, onYes: () -> Unit, onNo: () -> Unit, onTurnOff: () -> Unit, onClose: () -> Unit,
    onPickKey: (String) -> Unit = {},
) {
    com.universalir.core.ui.AppBottomSheet(onDismissRequest = onClose,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.trial_title), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.summary.brandName, style = MaterialTheme.typography.titleSmall)
                    LtrText(t.summary.modelNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (total > 0 && position > 0) LtrText("$position / $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (total > 1 && position > 0) androidx.compose.material3.LinearProgressIndicator(progress = { position.toFloat() / total },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            Spacer(Modifier.height(20.dp))
            val test = t.test
            val cs = test?.set as? com.universalir.domain.model.LoadedCodeSet.CommandSet
            val labelOf: (String) -> String = { n -> cs?.codes?.commands?.firstOrNull { it.name == n }?.label ?: n }
            TestPanel(
                keyLabel = test?.let { it.command?.let(labelOf) ?: it.label },
                keys = cs?.let { testKeyChoices(it.commandNames, labelOf) }.orEmpty(), selectedKey = test?.command, onPickKey = onPickKey,
                canSend = test != null, sending = t.sending, awaiting = t.awaitingAnswer, outcome = t.outcome,
                onSend = onSend, onYes = onYes, onNo = onNo,
                yesLabel = stringResource(R.string.test_yes), noLabel = stringResource(R.string.test_no_next),
            )
            t.error?.let { Text(stringResource(R.string.wizard_load_error, it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp)) }
            if (t.noMore) Text(stringResource(R.string.trial_none_left), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 12.dp))
            if (isAc && t.awaitingAnswer && test?.acState != null) TextButton(onClick = onTurnOff, Modifier.fillMaxWidth()) { Text(stringResource(R.string.wizard_turn_off)) }
            if (!t.awaitingAnswer && !t.noMore) TextButton(onClick = onNo, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.trial_skip_next)) }
        }
    }
}

@Composable
fun UnverifiedWarning(s: CodeSetSummary, onContinue: () -> Unit, onDismiss: () -> Unit) {
    com.universalir.core.ui.AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Warning, null, tint = LocalStatusColors.current.warning) },
        title = { Text(stringResource(R.string.unverified_title)) },
        text = {
            Column {
                Text(stringResource(R.string.unverified_body))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(verificationDescription(s.verification)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.unverified_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Last step of adding a device: name it, pick a room (one tap), save. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SaveDeviceDialog(
    defaultName: String, rooms: List<RoomEntity>, onSave: (String, Long?) -> Unit, onDismiss: () -> Unit,
    category: DeviceCategory? = null,
) {
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var room by rememberSaveable { mutableStateOf<Long?>(null) }
    com.universalir.core.ui.AppBottomSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                category?.let { com.universalir.core.ui.DeviceAvatar(com.universalir.core.ui.lookOf(it, null), size = 52.dp); Spacer(Modifier.width(14.dp)) }
                Column {
                    Text(stringResource(R.string.save_device_title), style = MaterialTheme.typography.titleLarge)
                    category?.let { Text(stringResource(categoryName(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (rooms.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.field_room), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(room == null, { room = null }, label = { Text(stringResource(R.string.rooms_none)) })
                    rooms.forEach { r -> FilterChip(room == r.id, { room = r.id }, label = { Text(r.name) }) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { onSave(name.trim(), room) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                Icon(com.universalir.core.ui.AppIcons.Ok, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** "Don't know which code? Auto search": sends Power with every code of the category until the device reacts. */
@Composable
private fun AutoSearchCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(com.universalir.core.ui.AppIcons.Power, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.auto_cta_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(stringResource(R.string.auto_cta_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

/** "Not sure which code?": step by step, or automatically through this brand's codes or every brand's. One per line, so long names fit. */
@Composable
private fun HelpChoices(brandName: String, onWizard: () -> Unit, onAutoBrand: (() -> Unit)?, onAutoAll: (() -> Unit)?) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.codes_not_sure), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            HelpButton(Icons.Filled.AutoFixHigh, stringResource(R.string.codes_wizard), onWizard)
            if (onAutoBrand != null) HelpButton(com.universalir.core.ui.AppIcons.Power, stringResource(R.string.auto_this_brand, brandName), onAutoBrand)
            if (onAutoAll != null) HelpButton(com.universalir.core.ui.AppIcons.Power, stringResource(R.string.auto_all_brands), onAutoAll)
        }
    }
}

@Composable
private fun HelpButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text)
    }
}
