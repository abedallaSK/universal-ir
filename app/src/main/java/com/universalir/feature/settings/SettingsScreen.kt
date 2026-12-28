package com.universalir.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.universalir.core.ui.TwoPane
import com.universalir.core.ui.textGrowth
import com.universalir.data.repository.MotionLevel
import com.universalir.data.repository.TEXT_SCALE
import com.universalir.domain.model.TextNormalizer
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.LinearProgressIndicator
import com.universalir.BuildConfig
import com.universalir.R
import com.universalir.core.ui.pressBounce
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.BlurOn
import com.universalir.core.theme.LocalStatusColors
import com.universalir.core.ui.AppIcons
import com.universalir.core.ui.AppScaffold
import com.universalir.core.ui.pageChange
import com.universalir.core.ui.readableWidth
import com.universalir.data.repository.AppSettings
import com.universalir.data.repository.ButtonSize
import com.universalir.data.repository.RemoteLayout
import com.universalir.data.repository.SettingsRepository
import com.universalir.data.repository.TemperatureUnit
import com.universalir.data.repository.ThemeMode
import com.universalir.data.catalog.CodeUpdateResult
import com.universalir.data.catalog.CodeUpdater
import com.universalir.data.repository.UpdateChecker
import com.universalir.data.repository.AppUpdateResult
import com.universalir.feature.acremote.modeIcon
import com.universalir.feature.acremote.modeName
import com.universalir.feature.onboarding.AppMark
import com.universalir.ir.protocol.ac.AcMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** null = not checked yet; "checking" is modelled by [SettingsViewModel.checking]. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val updates: UpdateChecker,
    private val codeUpdater: CodeUpdater,
    transmitter: com.universalir.core.ir.IrTransmitter,
) : ViewModel() {
    /** Checked once: whether this phone has a usable IR emitter. */
    val hasEmitter = MutableStateFlow(transmitter.knownStatus is com.universalir.core.ir.HardwareStatus.Available)
    init { viewModelScope.launch { hasEmitter.value = transmitter.checkHardwareSupport() is com.universalir.core.ir.HardwareStatus.Available } }
    fun connection(m: com.universalir.data.repository.ConnectionMode) = viewModelScope.launch { repo.setConnectionMode(m) }
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings(onboardingDone = true))
    val checking = MutableStateFlow(false)
    val update = MutableStateFlow<AppUpdateResult?>(null)

    fun theme(t: ThemeMode) = viewModelScope.launch { repo.setTheme(t) }
    fun accent(a: com.universalir.data.repository.AccentTheme) = viewModelScope.launch { repo.setAccent(a) }
    fun pureBlack(v: Boolean) = viewModelScope.launch { repo.setPureBlack(v) }
    fun glass(v: Boolean) = viewModelScope.launch { repo.setGlass(v) }
    fun customAccent(argb: Long) = viewModelScope.launch { repo.setCustomAccent(argb) }
    fun irRepeat(v: Int) = viewModelScope.launch { repo.setIrRepeat(v) }
    fun style(v: com.universalir.domain.model.RemoteStyle) = viewModelScope.launch { repo.setRemoteStyle(v) }
    fun haptics(v: Boolean) = viewModelScope.launch { repo.setHaptics(v) }
    fun volumeKeys(v: Boolean) = viewModelScope.launch { repo.setVolumeKeys(v) }
    fun sound(v: Boolean) = viewModelScope.launch { repo.setSound(v) }
    fun size(v: ButtonSize) = viewModelScope.launch { repo.setButtonSize(v) }
    fun motion(v: MotionLevel) = viewModelScope.launch { repo.setMotion(v) }
    fun textScale(v: Int) = viewModelScope.launch { repo.setTextScale(v) }
    fun boldText(v: Boolean) = viewModelScope.launch { repo.setBoldText(v) }
    fun highContrast(v: Boolean) = viewModelScope.launch { repo.setHighContrast(v) }
    fun layout(v: RemoteLayout) = viewModelScope.launch { repo.setRemoteLayout(v) }
    fun unit(v: TemperatureUnit) = viewModelScope.launch { repo.setTemperatureUnit(v) }
    fun defaultAc(temp: Int, mode: AcMode) = viewModelScope.launch { repo.setDefaultAc(temp.coerceIn(16, 32), mode) }

    fun checkUpdates() = viewModelScope.launch {
        checking.value = true
        update.value = updates.check()
        checking.value = false
    }

    /** Share of the new code files downloaded so far; null when no code update is running. */
    val codeProgress = MutableStateFlow<Float?>(null)
    val codeUpdate = MutableStateFlow<CodeUpdateResult?>(null)

    /** Number of remotes and version of the codes in the app. */
    val codesInstalled = MutableStateFlow<Pair<Int, Int>?>(null)
    init { viewModelScope.launch { codesInstalled.value = runCatching { codeUpdater.installed() }.getOrNull() } }

    fun updateCodes() {
        if (codeProgress.value != null) return
        codeProgress.value = 0f
        viewModelScope.launch {
            codeUpdate.value = codeUpdater.update { codeProgress.value = it }
            codesInstalled.value = runCatching { codeUpdater.installed() }.getOrNull()
            codeProgress.value = null
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit, onDiagnostics: () -> Unit, onDatabase: () -> Unit, onAbout: () -> Unit,
    onProtocols: () -> Unit, onOnboarding: () -> Unit, onExplorer: () -> Unit, onBluetooth: () -> Unit, vm: SettingsViewModel = hiltViewModel(),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val codeProgress by vm.codeProgress.collectAsStateWithLifecycle()
    val codesInstalled by vm.codesInstalled.collectAsStateWithLifecycle()
    val codeUpdate by vm.codeUpdate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    val currentLang = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').ifBlank { "system" }
        .let { when (it) { "iw" -> "he"; "id" -> "in"; else -> it } }
    var privacyOpen by remember { mutableStateOf(false) }
    var stylePicker by remember { mutableStateOf(false) }
    var colorPicker by remember { mutableStateOf(false) }
    var languagePicker by remember { mutableStateOf(false) }
    if (colorPicker) ColorPickerSheet(s.customAccent, onSave = vm::customAccent, onDismiss = { colorPicker = false })
    if (languagePicker) LanguageSheet(onDismiss = { languagePicker = false })
    if (stylePicker) com.universalir.feature.remote.RemoteStyleSheet(s.remoteStyle, onPick = { st, _ -> vm.style(st); stylePicker = false }, onDismiss = { stylePicker = false })

    // Settings is a short list of categories; each opens its own page (Back returns to the list).
    var openPage by rememberSaveable { mutableStateOf<String?>(null) }
    val pages = settingsPages()
    val categoriesScroll = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    // Wide and dual screens keep the list beside the open page.
    var wide by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = query.isNotEmpty() || (openPage != null && !wide)) { if (openPage != null && !wide) openPage = null else query = "" }
    val shownPage = openPage ?: if (wide) pages.first().key else null
    val hits = searchSettings(query)
    val open: (SettingEntry) -> Unit = { e ->
        when (e.target) {
            "onboarding" -> onOnboarding()
            "hardware" -> onDiagnostics()
            "bluetooth" -> onBluetooth()
            "database" -> onDatabase()
            "explorer" -> onExplorer()
            "protocols" -> onProtocols()
            "about" -> onAbout()
            "github" -> openUrl(UpdateChecker.REPO_URL)
            "update" -> { query = ""; vm.checkUpdates() }
            "codes" -> { query = ""; vm.updateCodes() }
            else -> openPage = e.target
        }
    }
    val pane: @Composable (String?) -> Unit = { page ->
        LazyColumn(Modifier.fillMaxSize().readableWidth(720.dp), state = if (page == null) categoriesScroll else rememberLazyListState(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (page == null) item(key = "search") { SearchField(query) { query = it } }
            if (page == null && query.isNotBlank()) item(key = "hits") {
                if (hits.isEmpty()) Text(stringResource(R.string.set_search_none), Modifier.fillMaxWidth().padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                    Column {
                        hits.forEachIndexed { i, (e, name, place) ->
                            if (i > 0) Divider()
                            LinkLine(e.icon, name, place) { open(e) }
                        }
                    }
                }
            }
            val list = page == null && query.isBlank()
            // App card: version + update check
            if (list) item {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppMark(56.dp, animated = false)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                                Text(stringResource(R.string.about_version, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.animateContentSize()) { UpdateRow(checking, update, onCheck = vm::checkUpdates, onDownload = openUrl) }
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.animateContentSize()) { CodesRow(codeProgress, codeUpdate, codesInstalled, onUpdate = vm::updateCodes) }
                    }
                }
            }
            if (list) item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                    Column {
                        pages.forEachIndexed { i, p ->
                            if (i > 0) Divider()
                            LinkLine(p.icon, stringResource(p.title), p.summary(s, currentLang), selected = wide && shownPage == p.key) { openPage = p.key }
                        }
                    }
                }
            }
            // Appearance
            if (page == "theme") item {
                Group(stringResource(R.string.set_appearance), Icons.Filled.Palette) {
                    ThemePreview()
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ThemeCard(ThemeMode.LIGHT, R.string.set_light, s.theme, Modifier.weight(1f)) { vm.theme(it) }
                        ThemeCard(ThemeMode.DARK, R.string.set_dark, s.theme, Modifier.weight(1f)) { vm.theme(it) }
                        ThemeCard(ThemeMode.SYSTEM, R.string.set_system, s.theme, Modifier.weight(1f)) { vm.theme(it) }
                    }
                    Divider()
                    AccentPicker(s.accent, s.customAccent, onPick = vm::accent, onCustom = { colorPicker = true })
                    Divider()
                    SwitchLine(Icons.Filled.BlurOn, stringResource(R.string.set_glass), s.glass, vm::glass, stringResource(R.string.set_glass_desc))
                    if (!s.glass) {
                        Divider()
                        SwitchLine(Icons.Filled.DarkMode, stringResource(R.string.set_pure_black), s.pureBlack, vm::pureBlack)
                    }
                }
            }
            if (page == "buttons") item {
                Group(stringResource(R.string.set_buttons), AppIcons.Remote) {
                    LinkLine(Icons.Filled.Palette, stringResource(R.string.style_title), stringResource(com.universalir.feature.remote.remoteStyleName(s.remoteStyle))) { stylePicker = true }
                    Divider()
                    Segmented(stringResource(R.string.set_button_size), buttonSizes, s.buttonSize) { vm.size(it) }
                    Divider()
                    Segmented(stringResource(R.string.set_layout), listOf(RemoteLayout.COMPACT to R.string.set_compact, RemoteLayout.EXPANDED to R.string.set_expanded),
                        s.remoteLayout) { vm.layout(it) }
                    Divider()
                    SwitchLine(AppIcons.VolumeUp, stringResource(R.string.set_volume_keys), s.volumeKeys, vm::volumeKeys, stringResource(R.string.set_volume_keys_desc))
                }
            }
            // Text size, contrast, motion and button size in one place
            if (page == "access") item {
                Group(stringResource(R.string.set_access), Icons.Filled.Accessibility) {
                    TextSizeRow(s.textScale, vm::textScale)
                    Divider()
                    SwitchLine(Icons.Filled.FormatBold, stringResource(R.string.set_bold), s.boldText, vm::boldText)
                    Divider()
                    SwitchLine(Icons.Filled.Contrast, stringResource(R.string.set_contrast), s.highContrast, vm::highContrast, stringResource(R.string.set_contrast_desc))
                    Divider()
                    Segmented(stringResource(R.string.set_button_size), buttonSizes, s.buttonSize) { vm.size(it) }
                    Divider()
                    Segmented(stringResource(R.string.set_motion), listOf(MotionLevel.FULL to R.string.set_motion_full, MotionLevel.REDUCED to R.string.set_motion_reduced,
                        MotionLevel.OFF to R.string.set_motion_off), s.motion) { vm.motion(it) }
                    Divider()
                    SwitchLine(Icons.Filled.Vibration, stringResource(R.string.set_haptics), s.haptics, vm::haptics)
                    Divider()
                    SwitchLine(Icons.Filled.VolumeUp, stringResource(R.string.set_sound), s.sound, vm::sound)
                }
            }
            // Language
            if (page == "language") item {
                Group(stringResource(R.string.set_language), Icons.Filled.Language) {
                    val tag = currentAppLanguage()
                    val name = appLanguages.firstOrNull { it.first == tag }?.let { stringResource(it.second) } ?: stringResource(R.string.set_system)
                    LinkLine(Icons.Filled.Language, name, stringResource(R.string.lang_change), onClick = { languagePicker = true })
                }
            }
            // Feedback
            if (page == "feedback") item {
                Group(stringResource(R.string.set_feedback), Icons.Filled.TouchApp) {
                    SwitchLine(Icons.Filled.Vibration, stringResource(R.string.set_haptics), s.haptics, vm::haptics)
                    Divider()
                    SwitchLine(Icons.Filled.VolumeUp, stringResource(R.string.set_sound), s.sound, vm::sound)
                }
            }
            // Remote type: infrared, Wi-Fi or both
            if (page == "connection") item {
                Group(stringResource(R.string.set_remote_type), AppIcons.Remote) {
                    val ok by vm.hasEmitter.collectAsStateWithLifecycle()
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        val c = if (ok) LocalStatusColors.current.success else LocalStatusColors.current.warning
                        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(if (ok) R.string.rt_ir_found else R.string.rt_ir_missing), style = MaterialTheme.typography.bodyMedium, color = c)
                    }
                    Divider()
                    val modes = listOf(
                        Triple(com.universalir.data.repository.ConnectionMode.AUTO, R.string.rt_auto, if (ok) R.string.rt_auto_ir else R.string.rt_auto_noir),
                        Triple(com.universalir.data.repository.ConnectionMode.BOTH, R.string.rt_both, R.string.rt_both_desc),
                        Triple(com.universalir.data.repository.ConnectionMode.WIFI_ONLY, R.string.rt_wifi, R.string.rt_wifi_desc),
                    )
                    modes.forEachIndexed { i, (m, title, desc) ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().selectable(s.connectionMode == m, role = Role.RadioButton) { vm.connection(m) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            RadioButton(s.connectionMode == m, null)
                        }
                    }
                    Divider()
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.set_ir_repeat), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.set_ir_repeat_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            (1..5).forEachIndexed { i, n ->
                                SegmentedButton(s.irRepeat == n, { vm.irRepeat(n) }, SegmentedButtonDefaults.itemShape(i, 5)) { Text("${n}×") }
                            }
                        }
                    }
                }
            }
            // Air conditioner defaults
            if (page == "ac") item {
                Group(stringResource(R.string.cat_ac), Icons.Filled.Thermostat) {
                    Segmented(stringResource(R.string.set_units), listOf(TemperatureUnit.CELSIUS to R.string.set_celsius, TemperatureUnit.FAHRENHEIT to R.string.set_fahrenheit_short),
                        s.temperatureUnit) { vm.unit(it) }
                    Divider()
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.set_default_ac), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(10.dp))
                        val modes = listOf(AcMode.COOL, AcMode.HEAT, AcMode.AUTO, AcMode.DRY, AcMode.FAN_ONLY)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { i, m ->
                                SegmentedButton(s.defaultAcMode == m, { vm.defaultAc(s.defaultAcTemp, m) }, SegmentedButtonDefaults.itemShape(i, modes.size),
                                    icon = {}) { Icon(modeIcon(m), stringResource(modeName(m)), Modifier.size(20.dp)) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(modeName(s.defaultAcMode)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { vm.defaultAc(s.defaultAcTemp - 1, s.defaultAcMode) }, shape = CircleShape, contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(48.dp), enabled = s.defaultAcTemp > 16) { Icon(AppIcons.Minus, stringResource(R.string.ac_temp_down), Modifier.size(18.dp)) }
                            Text(com.universalir.core.ui.formatTemp(s.defaultAcTemp, s.temperatureUnit), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                            OutlinedButton(onClick = { vm.defaultAc(s.defaultAcTemp + 1, s.defaultAcMode) }, shape = CircleShape, contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(48.dp), enabled = s.defaultAcTemp < 32) { Icon(AppIcons.Plus, stringResource(R.string.ac_temp_up), Modifier.size(18.dp)) }
                        }
                    }
                }
            }
            // Help
            if (page == "help") item {
                Group(stringResource(R.string.set_help), Icons.Filled.School) {
                    LinkLine(Icons.Filled.School, stringResource(R.string.set_onboarding), onClick = onOnboarding)
                    Divider()
                    LinkLine(Icons.Filled.Build, stringResource(R.string.nav_hardware), onClick = onDiagnostics)
                    Divider()
                    LinkLine(Icons.Filled.PrivacyTip, stringResource(R.string.set_privacy), onClick = { privacyOpen = !privacyOpen })
                    AnimatedVisibility(privacyOpen) {
                        Text(stringResource(R.string.set_privacy_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 64.dp, end = 16.dp, bottom = 14.dp))
                    }
                }
            }
            // Advanced
            if (page == "advanced") item {
                Group(stringResource(R.string.set_advanced), Icons.Filled.Code) {
                    LinkLine(Icons.Filled.Storage, stringResource(R.string.nav_database), stringResource(R.string.set_db_hint), onClick = onDatabase)
                    Divider()
                    LinkLine(Icons.Filled.ManageSearch, stringResource(R.string.nav_explorer), onClick = onExplorer)
                    Divider()
                    LinkLine(Icons.Filled.Insights, stringResource(R.string.nav_protocols), onClick = onProtocols)
                    Divider()
                    LinkLine(AppIcons.Info, stringResource(R.string.nav_about), onClick = onAbout)
                    Divider()
                    LinkLine(Icons.Filled.Code, stringResource(R.string.set_github), stringResource(R.string.set_github_desc),
                        onClick = { openUrl(UpdateChecker.REPO_URL) })
                }
            }
            // Developer
            if (list) item { DeveloperCard(onClick = { openUrl(UpdateChecker.DEVELOPER_URL) }) }
        }
    }
    val title = pages.firstOrNull { it.key == openPage && !wide }?.let { stringResource(it.title) } ?: stringResource(R.string.nav_settings)
    AppScaffold(title, onBack = { if (openPage != null && !wide) openPage = null else onBack() }) { padding ->
        TwoPane(
            modifier = Modifier.padding(padding),
            first = { SideEffect { wide = true }; pane(null) },
            second = { AnimatedContent(shownPage ?: pages.first().key, transitionSpec = { pageChange(forward = true) }, label = "settingsPane") { pane(it) } },
        ) {
            SideEffect { wide = false }
            AnimatedContent(openPage, transitionSpec = { pageChange(forward = targetState != null) }, label = "settingsPage") { pane(it) }
        }
    }
}

private val buttonSizes = listOf(ButtonSize.SMALL to R.string.set_small, ButtonSize.MEDIUM to R.string.set_medium,
    ButtonSize.LARGE to R.string.set_large, ButtonSize.EXTRA_LARGE to R.string.set_xlarge)

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, stringResource(R.string.action_clear)) } },
        placeholder = { Text(stringResource(R.string.set_search)) })
}

/** Smaller / larger buttons, a slider and a sample line. The new size is saved when the finger lifts, so the slider doesn't move while dragging. */
@Composable
private fun TextSizeRow(percent: Int, onChange: (Int) -> Unit) {
    var shown by remember(percent) { mutableStateOf(percent) }
    val label = stringResource(R.string.set_text_size)
    val steps = (TEXT_SCALE.last - TEXT_SCALE.first) / 10 - 1
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("$shown%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(percent - 10) }, enabled = percent > TEXT_SCALE.first) { Icon(AppIcons.Minus, stringResource(R.string.set_text_smaller)) }
            Slider(shown.toFloat(), { shown = Math.round(it / 10f) * 10 }, Modifier.weight(1f).semantics { contentDescription = label; stateDescription = "$shown%" },
                valueRange = TEXT_SCALE.first.toFloat()..TEXT_SCALE.last.toFloat(), steps = steps, onValueChangeFinished = { onChange(shown) })
            IconButton(onClick = { onChange(percent + 10) }, enabled = percent < TEXT_SCALE.last) { Icon(AppIcons.Plus, stringResource(R.string.set_text_larger)) }
        }
        val sample = MaterialTheme.typography.bodyLarge
        Text(stringResource(R.string.set_text_preview), style = sample.copy(fontSize = sample.fontSize * shown / percent, lineHeight = sample.lineHeight * shown / percent))
    }
}

/** One thing the settings search can find. [target] is a settings page or an action; [words] are other ways people name it. */
private class SettingEntry(val title: Int, val icon: ImageVector, val target: String, val words: String = "")

private val settingEntries: List<SettingEntry> by lazy {
    listOf(
        SettingEntry(R.string.set_appearance, Icons.Filled.Palette, "theme", "theme dark light night mode look سمة ثيم داكن فاتح ليلي שחור כהה בהיר ערכת נושא"),
        SettingEntry(R.string.set_accent, Icons.Filled.Palette, "theme", "color colour لون الوان צבע"),
        SettingEntry(R.string.set_glass, Icons.Filled.BlurOn, "theme", "transparent blur شفاف زجاج שקוף"),
        SettingEntry(R.string.set_pure_black, Icons.Filled.DarkMode, "theme", "oled amoled اسود שחור"),
        SettingEntry(R.string.set_text_size, Icons.Filled.FormatSize, "access", "font bigger zoom خط تكبير تصغير نص كتابة גופן פונט הגדלה"),
        SettingEntry(R.string.set_bold, Icons.Filled.FormatBold, "access", "font thick خط سميك غامق גופן עבה"),
        SettingEntry(R.string.set_contrast, Icons.Filled.Contrast, "access", "vision blind see نظر رؤية وضوح مكفوفين ראייה עיוור"),
        SettingEntry(R.string.set_motion, Icons.Filled.Animation, "access", "animation motion effects slow انيميشن حركة تاثيرات بطء אנימציה תנועה"),
        SettingEntry(R.string.set_button_size, Icons.Filled.TouchApp, "access", "bigger keys ازرار تكبير تصغير כפתורים מקשים"),
        SettingEntry(R.string.set_access, Icons.Filled.Accessibility, "access", "disability blind talkback screen reader اعاقة مكفوفين قارئ الشاشة עיוור מוגבלות"),
        SettingEntry(R.string.style_title, Icons.Filled.Palette, "buttons", "remote shape classic شكل ريموت צורה שלט"),
        SettingEntry(R.string.set_layout, AppIcons.Remote, "buttons", "remote arrange ريموت ترتيب שלט סידור"),
        SettingEntry(R.string.set_volume_keys, AppIcons.VolumeUp, "buttons", "sound phone صوت هاتف ווליום קול"),
        SettingEntry(R.string.set_language, Icons.Filled.Language, "language", "translate arabic hebrew english عربي عبري انجليزي ترجمة ערבית עברית אנגלית"),
        SettingEntry(R.string.set_remote_type, Icons.Filled.Wifi, "connection", "infrared ir wifi wi-fi اشعة تحت الحمراء واي فاي אינפרא אדום"),
        SettingEntry(R.string.nav_bluetooth, AppIcons.Mouse, "bluetooth", "mouse keyboard ماوس فارة كيبورد بلوتوث لوحة مفاتيح עכבר מקלדת בלוטות"),
        SettingEntry(R.string.set_ir_repeat, AppIcons.Remote, "connection", "repeat signal strong تكرار اشارة חזרה אות"),
        SettingEntry(R.string.set_units, Icons.Filled.Thermostat, "ac", "celsius fahrenheit degree مئوية فهرنهايت حرارة צלזיוס פרנהייט"),
        SettingEntry(R.string.set_default_ac, Icons.Filled.Thermostat, "ac", "air conditioner cool heat مكيف تبريد تدفئة מזגן קירור חימום"),
        SettingEntry(R.string.set_haptics, Icons.Filled.Vibration, "feedback", "vibration vibrate اهتزاز רטט"),
        SettingEntry(R.string.set_sound, Icons.Filled.VolumeUp, "feedback", "tone beep صوت نغمة צליל"),
        SettingEntry(R.string.set_onboarding, Icons.Filled.School, "onboarding", "tutorial guide intro شرح تعليم مقدمة הדרכה"),
        SettingEntry(R.string.nav_hardware, Icons.Filled.Build, "hardware", "test check problem فحص اختبار مشكلة בדיקה תקלה"),
        SettingEntry(R.string.set_privacy, Icons.Filled.PrivacyTip, "help", "data بيانات נתונים"),
        SettingEntry(R.string.nav_database, Icons.Filled.Storage, "database", "import export backup codes استيراد تصدير نسخ اكواد ייבוא ייצוא גיבוי"),
        SettingEntry(R.string.nav_explorer, Icons.Filled.ManageSearch, "explorer", "codes اكواد קודים"),
        SettingEntry(R.string.nav_protocols, Icons.Filled.Insights, "protocols", "nec rc5"),
        SettingEntry(R.string.nav_about, AppIcons.Info, "about", "version developer license اصدار مطور גרסה מפתח"),
        SettingEntry(R.string.set_github, Icons.Filled.Code, "github", "bug report source مشكلة بلاغ באג דיווח"),
        SettingEntry(R.string.set_check_updates, Icons.Filled.SystemUpdate, "update", "new version download اصدار جديد تحميل تحديث גרסה חדשה עדכון"),
        SettingEntry(R.string.set_update_codes, Icons.Filled.CloudDownload, "codes", "new remotes codes database download internet اكواد جديدة ريموت تحميل تحديث انترنت קודים חדשים שלטים הורדה עדכון"),
    )
}

/** Settings whose name, page or other names contain every typed word; names that start with the query come first. */
@Composable
private fun searchSettings(query: String): List<Triple<SettingEntry, String, String?>> {
    val typed = query.split(' ').map(TextNormalizer::normalize).filter { it.isNotEmpty() }
    if (typed.isEmpty()) return emptyList()
    val pageNames = settingsPages().associate { it.key to stringResource(it.title) }
    return settingEntries.map { e -> Triple(e, stringResource(e.title), pageNames[e.target]) }
        .filter { (e, name, page) -> TextNormalizer.normalize(name + page.orEmpty() + e.words).let { all -> typed.all { it in all } } }
        .sortedBy { (_, name, _) -> if (typed.first() in TextNormalizer.normalize(name)) 0 else 1 }
        .map { (e, name, page) -> Triple(e, name, page.takeIf { it != name }) }
}

@Composable
private fun UpdateRow(checking: Boolean, update: AppUpdateResult?, onCheck: () -> Unit, onDownload: (String) -> Unit) {
    val status = LocalStatusColors.current
    when {
        checking -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.upd_checking), style = MaterialTheme.typography.bodyMedium)
        }
        update is AppUpdateResult.Available -> Column {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(stringResource(R.string.upd_available, update.manifest.versionName), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (update.manifest.notes.isNotBlank()) Text(update.manifest.notes.replace(Regex("[#*>`]"), "").trim(), maxLines = 8,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { onDownload(update.manifest.url) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Icon(Icons.Filled.SystemUpdate, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.upd_download))
            }
        }
        else -> Column {
            when (update) {
                AppUpdateResult.UpToDate -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    Icon(Icons.Filled.Check, null, tint = status.success, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.upd_latest), style = MaterialTheme.typography.bodyMedium, color = status.success)
                }
                is AppUpdateResult.Failed -> Text(stringResource(R.string.upd_failed), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 10.dp))
                else -> {}
            }
            OutlinedButton(onClick = onCheck, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.SystemUpdate, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.set_check_updates))
            }
        }
    }
}

private const val SHOWN_REMOTES = 10

/** Downloads new remotes without a new app version, and says how many came and which. */
@Composable
private fun CodesRow(progress: Float?, result: CodeUpdateResult?, installed: Pair<Int, Int>?, onUpdate: () -> Unit) {
    if (progress != null) return Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(R.string.codes_updating), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    }
    Column {
        val text = when (result) {
            null -> null
            CodeUpdateResult.UpToDate -> stringResource(R.string.codes_latest)
            is CodeUpdateResult.Updated -> stringResource(R.string.codes_done, result.added.size.toString()) +
                (if (result.improved.isEmpty()) "" else "\n" + stringResource(R.string.codes_improved, result.improved.size.toString()))
            CodeUpdateResult.NeedsApp -> stringResource(R.string.codes_need_app)
            is CodeUpdateResult.Failed -> stringResource(R.string.codes_failed)
        }
        val good = result is CodeUpdateResult.Updated || result == CodeUpdateResult.UpToDate
        if (text != null) Row(Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            val color = if (good) LocalStatusColors.current.success else MaterialTheme.colorScheme.error
            if (good) { Icon(Icons.Filled.Check, null, tint = color, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
        }
        // Which ones: new first, then the improved ones.
        if (result is CodeUpdateResult.Updated) (result.added + result.improved).let { names ->
            names.take(SHOWN_REMOTES).forEach { com.universalir.core.ui.LtrText("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
            if (names.size > SHOWN_REMOTES) com.universalir.core.ui.LtrText("+${names.size - SHOWN_REMOTES}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (names.isNotEmpty()) Spacer(Modifier.height(10.dp))
        }
        if (installed != null) Text(stringResource(R.string.codes_in_app, installed.first.toString(), installed.second.toString()), Modifier.padding(bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onUpdate, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Filled.CloudDownload, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.set_update_codes))
        }
    }
}

/** Titled card holding a group of rows. */
@Composable
private fun Group(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    Column {
        Row(Modifier.padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) { Column { content() } }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

@Composable
private fun IconTile(icon: ImageVector) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun SwitchLine(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, null)
    }
}

@Composable
private fun LinkLine(icon: ImageVector, title: String, subtitle: String? = null, selected: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressBounce(0.98f).then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer).semantics { this.selected = true } else Modifier).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Segmented(title: String, options: List<Pair<T, Int>>, selected: T, onPick: (T) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(10.dp))
        // Many choices or large text don't fit in one row: wrap them as chips instead of cutting the words.
        if (options.size > 3 || textGrowth() > 1.25f) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, res) -> FilterChip(selected == v, { onPick(v) }, { Text(stringResource(res)) }) }
        }
        else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, res) ->
                SegmentedButton(selected == v, { onPick(v) }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(stringResource(res), maxLines = 1) }
            }
        }
    }
}

/** Mini mock-up of the app in each theme, so the choice is visual. */
@Composable
private fun ThemeCard(mode: ThemeMode, label: Int, selected: ThemeMode, modifier: Modifier, onPick: (ThemeMode) -> Unit) {
    val isSel = mode == selected
    Surface(onClick = { onPick(mode) }, modifier = modifier.pressBounce().semantics { this.selected = isSel }, shape = MaterialTheme.shapes.large,
        border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp))) {
                if (mode != ThemeMode.DARK) MiniScreen(Color(0xFFF6F7F9), Color(0xFFFFFFFF), Color(0xFF0E1116), Modifier.weight(1f))
                if (mode != ThemeMode.LIGHT) MiniScreen(Color(0xFF0E1116), Color(0xFF1F242D), Color(0xFFE6E9EF), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSel) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(4.dp)) }
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MiniScreen(bg: Color, card: Color, ink: Color, modifier: Modifier) {
    Column(modifier.fillMaxSize().background(bg).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth(0.6f).height(5.dp).clip(CircleShape).background(ink.copy(alpha = 0.7f)))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(2) {
                Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(6.dp)).background(card)) {
                    Box(Modifier.padding(4.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF2F6BFF)))
                }
            }
        }
    }
}

@Composable
private fun DeveloperCard(onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.pressBounce(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text("AK", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.about_made_by), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(DEVELOPER_NAME, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.about_author_role), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.about_website), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The developer's name stays in Latin letters in every language. */
const val DEVELOPER_NAME = "Abdullah Sheikh Khalil"


/** One category on the Settings list: where it goes, and a one-line summary of what is set there now. */
private class SettingsPage(val key: String, val title: Int, val icon: ImageVector, val summary: @Composable (com.universalir.data.repository.AppSettings, String) -> String)

@Composable
private fun settingsPages(): List<SettingsPage> = listOf(
    SettingsPage("theme", R.string.set_appearance, Icons.Filled.Palette) { st, _ ->
        listOfNotNull(stringResource(when (st.theme) { ThemeMode.LIGHT -> R.string.set_light; ThemeMode.DARK -> R.string.set_dark; else -> R.string.set_system }),
            if (st.glass) stringResource(R.string.set_glass) else null).joinToString(" · ")
    },
    SettingsPage("buttons", R.string.set_buttons, AppIcons.Remote) { st, _ ->
        stringResource(com.universalir.feature.remote.remoteStyleName(st.remoteStyle)) + " · " +
            stringResource(buttonSizes.first { it.first == st.buttonSize }.second)
    },
    SettingsPage("access", R.string.set_access, Icons.Filled.Accessibility) { st, _ ->
        stringResource(R.string.set_text_size) + " ${st.textScale}% · " + stringResource(R.string.set_motion)
    },
    SettingsPage("language", R.string.set_language, Icons.Filled.Language) { _, _ ->
        val tag = currentAppLanguage()
        appLanguages.firstOrNull { it.first == tag }?.let { stringResource(it.second) } ?: stringResource(R.string.set_system)
    },
    SettingsPage("connection", R.string.set_remote_type, Icons.Filled.Wifi) { st, _ ->
        stringResource(when (st.connectionMode) {
            com.universalir.data.repository.ConnectionMode.BOTH -> R.string.rt_both
            com.universalir.data.repository.ConnectionMode.WIFI_ONLY -> R.string.rt_wifi
            else -> R.string.rt_auto
        }) + " · ${st.irRepeat}×"
    },
    SettingsPage("ac", R.string.cat_ac, Icons.Filled.Thermostat) { st, _ ->
        stringResource(modeName(st.defaultAcMode)) + " · " + com.universalir.core.ui.formatTemp(st.defaultAcTemp, st.temperatureUnit)
    },
    SettingsPage("feedback", R.string.set_feedback, Icons.Filled.Vibration) { st, _ ->
        listOfNotNull(if (st.haptics) stringResource(R.string.set_haptics) else null, if (st.sound) stringResource(R.string.set_sound) else null)
            .joinToString(" · ").ifEmpty { "—" }
    },
    SettingsPage("help", R.string.set_help, Icons.Filled.School) { _, _ -> stringResource(R.string.set_onboarding) },
    SettingsPage("advanced", R.string.set_advanced, Icons.Filled.Code) { _, _ -> stringResource(R.string.nav_database) },
)
