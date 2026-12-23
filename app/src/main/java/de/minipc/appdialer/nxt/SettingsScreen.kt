package de.minipc.appdialer.nxt

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.Manifest
import android.app.role.RoleManager
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.minipc.appdialer.nxt.ui.theme.Palette
import de.minipc.appdialer.nxt.ui.theme.paletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- Einstellungen ----------------

/** Offener Auswahldialog der Einstellungen. */
private enum class Dlg { NONE, KB, SORT, START, WINDOW, POS, WIDTH, ROWS, TILES, SCALE, THEME, PALETTE, EFFECT, ICONPOP, TILESIZE, ICONSHAPE, PACK }

@Composable
fun ClickRow(title: String, summary: String?, onClick: (() -> Unit)? = null) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = summary?.let { { Text(it) } },
    modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
)

@Composable
fun SwitchRow(title: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = summary?.let { { Text(it) } },
    trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    modifier = Modifier.clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
)

@Composable
fun ChoiceDialog(
    title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit,
    preview: (@Composable (String) -> Unit)? = null, onPick: (String) -> Unit,
) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options) { (value, label) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton) { onPick(value) },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = value == selected, onClick = null)
                        Column(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp)) {
                            Text(label)
                            preview?.invoke(value)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } },
    )

/** Anzeigetexte zu Kennungen, die im Datenmodell (und in den Tests) deutsche Klartexte tragen. */
@Composable
internal fun homeTitle(t: String) = when (t) {
    HOME_RECENT -> stringResource(R.string.start_recent)
    HOME_FREQUENT -> stringResource(R.string.start_frequent)
    else -> t
}

@Composable
internal fun designLabel(d: KeyDesign) = when (d.id) {
    "system" -> stringResource(R.string.design_system)
    "dunkel" -> stringResource(R.string.design_dark)
    "amoled" -> stringResource(R.string.design_amoled)
    "hell" -> stringResource(R.string.design_light)
    "umriss" -> stringResource(R.string.design_outline)
    "klassisch" -> stringResource(R.string.design_classic)
    "neon" -> stringResource(R.string.design_neon)
    "ozean" -> stringResource(R.string.design_ocean)
    "sonnenuntergang" -> stringResource(R.string.design_sunset)
    "aurora" -> stringResource(R.string.design_aurora)
    "wald" -> stringResource(R.string.design_forest)
    "bonbon" -> stringResource(R.string.design_candy)
    "retro" -> stringResource(R.string.design_retro)
    "glas" -> stringResource(R.string.design_glass)
    "mitternacht" -> stringResource(R.string.design_midnight)
    "galaxie" -> stringResource(R.string.design_galaxy)
    "synthwave" -> stringResource(R.string.design_synthwave)
    "lagune" -> stringResource(R.string.design_lagoon)
    "kirschbluete" -> stringResource(R.string.design_sakura)
    "minze" -> stringResource(R.string.design_mint)
    "mechanik" -> stringResource(R.string.design_mechanical)
    "schreibmaschine" -> stringResource(R.string.design_typewriter)
    "terminal" -> stringResource(R.string.design_terminal)
    "schwarzgold" -> stringResource(R.string.design_blackgold)
    "regenbogen" -> stringResource(R.string.design_rainbow)
    "makronen" -> stringResource(R.string.design_macarons)
    else -> d.label
}

@Composable
private fun tileSizeLabel(t: TileSize) = stringResource(when (t) {
    TileSize.KLEIN -> R.string.scale_compact; TileSize.NORMAL -> R.string.scale_normal; TileSize.GROSS -> R.string.scale_large
})

@Composable
private fun iconShapeLabel(i: IconShape) = stringResource(when (i) {
    IconShape.ORIGINAL -> R.string.shape_original; IconShape.KREIS -> R.string.shape_circle
    IconShape.ABGERUNDET -> R.string.shape_rounded; IconShape.QUADRAT -> R.string.shape_square
    IconShape.TROPFEN -> R.string.shape_teardrop
})

@Composable
private fun paletteLabel(p: Palette) = stringResource(when (p) {
    Palette.STANDARD -> R.string.palette_standard
    Palette.OZEAN -> R.string.palette_ocean
    Palette.WALD -> R.string.palette_forest
    Palette.SONNENUNTERGANG -> R.string.palette_sunset
    Palette.LAVENDEL -> R.string.palette_lavender
    Palette.ROSE -> R.string.palette_rose
    Palette.NEON -> R.string.palette_neon
    Palette.GRAPHIT -> R.string.palette_graphite
})

@Composable
private fun effectLabel(e: PressEffect) = stringResource(when (e) {
    PressEffect.KEINE -> R.string.effect_none
    PressEffect.FEUERWERK -> R.string.effect_fireworks
    PressEffect.KONFETTI -> R.string.effect_confetti
    PressEffect.HERZEN -> R.string.effect_hearts
    PressEffect.STERNE -> R.string.effect_stars
    PressEffect.BLASEN -> R.string.effect_bubbles
    PressEffect.SCHNEE -> R.string.effect_snow
    PressEffect.WELLE -> R.string.effect_ripple
    PressEffect.ZUFALL -> R.string.effect_random
})

@Composable
private fun iconPopLabel(i: IconPop) = stringResource(when (i) {
    IconPop.AUS -> R.string.icon_pop_off
    IconPop.ZOOM -> R.string.icon_pop_zoom
    IconPop.HUEPFEN -> R.string.icon_pop_bounce
    IconPop.WACKELN -> R.string.icon_pop_wobble
    IconPop.DREHEN -> R.string.icon_pop_spin
})

/** Schieberegler in Prozent; gespeichert wird erst beim Loslassen (kein DataStore-Schreiben je Pixel). */
@Composable
fun PercentSliderRow(title: String, summary: String, value: Int, max: Int, tag: String, onChange: (Int) -> Unit) {
    var v by remember(value) { mutableStateOf(value.toFloat()) }
    ListItem(
        headlineContent = { Text("$title: ${v.roundToInt()} %") },
        supportingContent = {
            Column {
                Text(summary)
                Slider(v, { v = it }, Modifier.testTag(tag), valueRange = 0f..max.toFloat(), steps = max / 10 - 1,
                    onValueChangeFinished = { onChange(v.roundToInt()) })
            }
        },
    )
}

@Composable
private fun accentLabel(c: Long) = when (c) {
    0L -> stringResource(R.string.accent_none)
    0xFF4285F4 -> stringResource(R.string.accent_blue)
    0xFF34A853 -> stringResource(R.string.accent_green)
    0xFFEA4335 -> stringResource(R.string.accent_red)
    0xFFFB8C00 -> stringResource(R.string.accent_orange)
    0xFF9C27B0 -> stringResource(R.string.accent_purple)
    0xFF00ACC1 -> stringResource(R.string.accent_turquoise)
    else -> ACCENTS.find { it.first == c }?.second ?: ""
}

@Composable
private fun sortLabel(s: Sort) = when (s) {
    Sort.HAEUFIG -> stringResource(R.string.sort_frequent)
    Sort.ZULETZT -> stringResource(R.string.sort_recent)
    Sort.ALPHABETISCH -> stringResource(R.string.sort_alpha)
}

@Composable
private fun startLabel(v: StartView) = when (v) {
    StartView.ZULETZT -> stringResource(R.string.start_recent)
    StartView.HAEUFIG -> stringResource(R.string.start_frequent)
    StartView.BEIDES -> stringResource(R.string.start_both)
    StartView.KEINE -> stringResource(R.string.start_none)
}

@Composable
private fun posLabel(a: Anchor) = when (a) {
    Anchor.UNTEN -> stringResource(R.string.anchor_bottom)
    Anchor.MITTE -> stringResource(R.string.anchor_middle)
    Anchor.OBEN -> stringResource(R.string.anchor_top)
    Anchor.FREI -> stringResource(R.string.anchor_free)
}

private val WIDTHS = listOf(0.85f to R.string.width_85, 0.95f to R.string.width_95, 1f to R.string.width_full)
private val SCALES = listOf(0.85f to R.string.scale_compact, 1f to R.string.scale_normal, 1.15f to R.string.scale_large)

@Composable
private fun themeLabel(t: ThemeMode) = when (t) {
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    ThemeMode.HELL -> stringResource(R.string.theme_light)
    ThemeMode.DUNKEL -> stringResource(R.string.theme_dark)
    ThemeMode.AMOLED -> stringResource(R.string.theme_amoled)
}

/** v0.15: Kategorien der Einstellungen - Reihenfolge = Reihenfolge in der Uebersicht. */
enum class SettingsPage(val title: Int, val summary: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    SUCHE(R.string.section_search, R.string.page_search_summary, Icons.Filled.Search),
    TASTATUR(R.string.keyboard, R.string.page_keyboard_summary, Icons.Filled.Phone),
    FENSTER(R.string.section_window, R.string.page_window_summary, Icons.Filled.Menu),
    DARSTELLUNG(R.string.section_appearance, R.string.page_appearance_summary, Icons.Filled.Face),
    EFFEKTE(R.string.section_effects, R.string.page_effects_summary, Icons.Filled.Star),
    WIDGET(R.string.section_widget, R.string.page_widget_summary, Icons.Filled.Home),
    DATEN(R.string.page_data, R.string.page_data_summary, Icons.Filled.Build),
}

/** v0.15: Zeile einer Einstellung; leuchtet zweimal auf, wenn sie das Ziel eines Suchtreffers ist. */
@Composable
fun Glow(vm: MainVm, key: String, content: @Composable () -> Unit) {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    val on = vm.settingsGlow == key
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        repeat(2) {
            a.animateTo(1f, androidx.compose.animation.core.tween(280))
            a.animateTo(0f, androidx.compose.animation.core.tween(520))
        }
        if (vm.settingsGlow == key) vm.settingsGlow = null
    }
    val c = MaterialTheme.colorScheme.primary
    Box(Modifier.drawBehind { if (a.value > 0f) drawRect(c.copy(alpha = 0.28f * a.value)) }
        .then(if (on) Modifier.testTag("leuchtet") else Modifier)) { content() }
}

/** v0.15: Suchfeld oben in der Uebersicht. */
@Composable
fun SettingsSearchField(vm: MainVm) = OutlinedTextField(
    vm.settingsQuery, { vm.settingsQuery = it },
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("einstellungen_suche"),
    placeholder = { Text(stringResource(R.string.settings_search_hint)) },
    leadingIcon = { Icon(Icons.Filled.Search, null) },
    trailingIcon = if (vm.settingsQuery.isEmpty()) null else ({
        IconButton(onClick = { vm.settingsQuery = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.settings_search_clear)) }
    }),
    singleLine = true, shape = RoundedCornerShape(28.dp),
)

@Composable
fun PageRow(p: SettingsPage, onClick: () -> Unit) = ListItem(
    leadingContent = { Icon(p.icon, null, tint = MaterialTheme.colorScheme.primary) },
    headlineContent = { Text(stringResource(p.title)) },
    supportingContent = { Text(stringResource(p.summary)) },
    modifier = Modifier.clickable(onClick = onClick).testTag("seite_${p.name.lowercase()}"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainVm, s: Settings) {
    val ctx = LocalContext.current
    val packs by vm.packs.collectAsState()
    val index by vm.index.collectAsState()
    var dialog by remember { mutableStateOf(Dlg.NONE) }
    val scope = rememberCoroutineScope()
    // v0.14: Sichern/Wiederherstellen ueber den System-Dateidialog (kein Speicherrecht noetig)
    val savedToast = stringResource(R.string.toast_backup_saved)
    val restoredFmt = stringResource(R.string.toast_backup_restored)
    val backupError = stringResource(R.string.toast_backup_error)
    val exportDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.exportSettings(uri) }.isSuccess }
            Toast.makeText(ctx, if (ok) savedToast else backupError, Toast.LENGTH_SHORT).show()
        }
    }
    val importDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { ctx.importSettings(uri) }.getOrNull() }
            Toast.makeText(ctx, if (n != null) restoredFmt.format(n) else backupError, Toast.LENGTH_LONG).show()
            if (n != null) {
                vm.rebuild(full = true)
                withContext(Dispatchers.IO) { Widget.refresh(ctx) }
                ctx.setHideFromRecents(ctx.dataStore.data.first().toSettings().hideFromRecents)
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setAndRebuild { it[K.contacts] = granted }
    }
    val hasPerm = hasContactsPermission(ctx)
    // Assistent-Rolle ab Android 10; Zustand neu bei jedem App-Eintritt (z. B. zurueck aus den System-Einstellungen)
    val roles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ctx.getSystemService(RoleManager::class.java) else null
    fun isAssistant() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    var assistant by remember(vm.session) { mutableStateOf(isAssistant()) }
    val assistOn = stringResource(R.string.toast_assistant_on)
    val assistPick = stringResource(R.string.toast_assistant_pick)
    // Kein Rollen-Dialog (alte Android-Version, oder das System lehnt die Anfrage ab): Hinweis + Assistenten-Einstellungen
    val pickInSettings = { Toast.makeText(ctx, assistPick, Toast.LENGTH_LONG).show(); ctx.openAssistantSettings() }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        assistant = isAssistant()
        if (assistant) Toast.makeText(ctx, assistOn, Toast.LENGTH_SHORT).show() else pickInSettings()
    }
    val page = vm.settingsPage
    LaunchedEffect(page) { if (page == SettingsPage.DARSTELLUNG) vm.ensurePacks() }   // Icon-Packs erst hier suchen
    // Katalog in der aktuellen Sprache; neu nur bei Sprachwechsel
    val conf = LocalConfiguration.current
    val settingHits = remember(conf) {
        SETTINGS_CATALOG.mapIndexed { i, r -> SettingHit(i, ctx.getString(r.title), ctx.getString(r.summary), ctx.getString(r.page.title)) }
    }
    // je Seite eigener Scrollzustand: zurueck in der Uebersicht steht man wieder oben
    // v0.13.3: zurueck aus der Vorschau an derselben Stelle weiter
    val listState = remember(page) {
        val (i, o) = vm.previewScroll ?: (0 to 0)
        vm.previewScroll = null
        LazyListState(i, o)
    }
    Scaffold(floatingActionButton = {
        // v0.13.3: Aenderungen sofort ansehen, ohne die Einstellungen zu verlassen
        ExtendedFloatingActionButton(
            onClick = { vm.startPreview(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) },
            icon = { Icon(Icons.Filled.PlayArrow, null) },
            text = { Text(stringResource(R.string.preview)) },
            modifier = Modifier.testTag("vorschau"),
        )
    }, topBar = {
        TopAppBar(title = { Text(page?.let { stringResource(it.title) } ?: stringResource(R.string.settings_title)) }, navigationIcon = {
            IconButton(onClick = { vm.settingsBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        })
    }) { pad ->
        // v0.15: zum Suchtreffer scrollen, dann aufleuchten lassen
        LaunchedEffect(page, vm.settingsTarget) {
            val key = vm.settingsTarget ?: return@LaunchedEffect
            if (page == null) return@LaunchedEffect
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
            repeat(20) {
                val info = listState.layoutInfo
                val hit = info.visibleItemsInfo.find { it.key == key }
                if (hit != null) {
                    // ganz sichtbar lassen oder ins obere Drittel holen
                    val vh = info.viewportEndOffset - info.viewportStartOffset
                    if (hit.offset < info.viewportStartOffset || hit.offset + hit.size > info.viewportEndOffset)
                        listState.animateScrollBy((hit.offset - vh / 3).toFloat())
                    vm.settingsTarget = null
                    vm.settingsGlow = key
                    return@LaunchedEffect
                }
                if (!listState.canScrollForward) { vm.settingsTarget = null; return@LaunchedEffect }
                listState.animateScrollBy(info.viewportEndOffset * 0.8f)
            }
            vm.settingsTarget = null
        }
        // unten Platz lassen, damit die Vorschau-Taste die letzte Zeile nicht verdeckt
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
            // v0.15: Uebersicht mit Kategorien statt einer langen Liste
            if (page == null) {
                item { SettingsSearchField(vm) }
            }
            if (page == null && vm.settingsQuery.isNotBlank()) {
                // v0.15: Treffer ueber alle Kategorien; Antippen oeffnet die Kategorie (bzw. die Unterseite)
                val found = searchSettings(settingHits, vm.settingsQuery)
                if (found.isEmpty()) item {
                    Text(stringResource(R.string.settings_search_none), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(found, key = { "treffer_${it.id}" }) { h ->
                    val ref = SETTINGS_CATALOG[h.id]
                    ListItem(
                        leadingContent = { Icon(ref.page.icon, null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(h.title) },
                        supportingContent = { Text(h.category) },
                        modifier = Modifier.clickable {
                            vm.settingsQuery = ""
                            vm.settingsPage = ref.page
                            // Shortcut-Auswahl gibt es nur bei eingeschalteter Shortcut-Suche - sonst zum Schalter
                            val sub = ref.screen?.takeIf { it != Screen.SHORTCUTS || s.searchShortcuts }
                            if (sub != null) vm.screen = sub
                            else vm.settingsTarget = if (ref.screen == Screen.SHORTCUTS) "search_shortcuts"
                                else ref.key
                        }.testTag("treffer_${h.id}"),
                    )
                }
            }
            if (page == null && vm.settingsQuery.isBlank()) {
                items(SettingsPage.entries) { pg -> PageRow(pg) { vm.settingsPage = pg } }
            item {
                ClickRow("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
                    stringResource(R.string.about_privacy))
            }
            }
            if (page == SettingsPage.SUCHE) {
            item(key = "assistant") { Glow(vm, "assistant") {
                ClickRow(stringResource(R.string.assistant),
                    stringResource(if (assistant) R.string.assistant_summary_on else R.string.assistant_summary_off)) {
                    when {
                        assistant -> ctx.openAssistantSettings()
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true ->
                            roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
                        else -> pickInSettings()
                    }
                }
            } }
            item(key = "assistant_settings") { Glow(vm, "assistant_settings") { ClickRow(stringResource(R.string.assistant_settings), stringResource(R.string.assistant_settings_summary)) { ctx.openAssistantSettings() } } }
            item(key = "search_apps") { Glow(vm, "search_apps") { SwitchRow(stringResource(R.string.search_apps), stringResource(R.string.search_apps_summary), s.searchApps) { v -> vm.set { it[K.apps] = v } } } }
            item(key = "search_contacts") { Glow(vm, "search_contacts") {
                SwitchRow(stringResource(R.string.search_contacts),
                    stringResource(if (hasPerm) R.string.search_contacts_summary else R.string.search_contacts_summary_no_permission),
                    s.searchContacts && hasPerm) { v ->
                    if (v && !hasPerm) permission.launch(Manifest.permission.READ_CONTACTS)
                    else { vm.setAndRebuild { it[K.contacts] = v } }
                }
            } }
            item(key = "open_locked") { Glow(vm, "open_locked") {
                val ops = remember(vm.session) { appOpsInstalled(ctx) }
                SwitchRow(stringResource(R.string.open_locked),
                    stringResource(if (ops) R.string.open_locked_summary else R.string.open_locked_summary_missing),
                    s.openLocked && ops, enabled = ops) { v -> vm.setAndRebuild { it[K.openLocked] = v } }
            } }
            item(key = "show_disabled") { Glow(vm, "show_disabled") {
                val ops = remember(vm.session) { appOpsInstalled(ctx) }
                SwitchRow(stringResource(R.string.show_disabled),
                    stringResource(if (ops) R.string.show_disabled_summary else R.string.open_locked_summary_missing),
                    s.showDisabled && s.openLocked && ops, enabled = ops && s.openLocked) { v -> vm.setAndRebuild { it[K.showDisabled] = v } }
            } }
            // v0.14: App-Shortcuts - aus, bis der Nutzer sie einschaltet UND einzeln freigibt
            item(key = "search_shortcuts") { Glow(vm, "search_shortcuts") {
                SwitchRow(stringResource(R.string.search_shortcuts), stringResource(R.string.search_shortcuts_summary), s.searchShortcuts) { v ->
                    vm.setAndRebuild { it[K.searchShortcuts] = v }
                }
            } }
            if (s.searchShortcuts) item(key = "shortcuts_pick") { Glow(vm, "shortcuts_pick") {
                ClickRow(stringResource(R.string.shortcuts_pick), stringResource(R.string.shortcuts_pick_summary, s.shortcutsOn.size)) {
                    vm.screen = Screen.SHORTCUTS
                }
            } }
            item(key = "sort") { Glow(vm, "sort") { ClickRow(stringResource(R.string.sort), sortLabel(s.sort)) { dialog = Dlg.SORT } } }
            item(key = "typed_first") { Glow(vm, "typed_first") { SwitchRow(stringResource(R.string.typed_first), stringResource(R.string.typed_first_summary), s.typedFirst) { v -> vm.set { it[K.typedFirst] = v } } } }
            item(key = "start_view") { Glow(vm, "start_view") { ClickRow(stringResource(R.string.start_view), startLabel(s.startView)) { dialog = Dlg.START } } }
            }
            if (page == SettingsPage.TASTATUR) {
            item(key = "keyboard") { Glow(vm, "keyboard") { ClickRow(stringResource(R.string.keyboard), stringResource(if (s.t9) R.string.keyboard_t9 else if (s.qwertz) R.string.keyboard_qwertz else R.string.keyboard_qwerty)) { dialog = Dlg.KB } } }
            item(key = "key_size") { Glow(vm, "key_size") { ClickRow(stringResource(R.string.key_size), SCALES.find { it.first == s.keyScale }?.let { stringResource(it.second) } ?:"${s.keyScale}×") { dialog = Dlg.SCALE } } }
            item(key = "key_design") { Glow(vm, "key_design") {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.key_design)) },
                    supportingContent = {
                        Column {
                            Text(designLabel(designFor(s.keyDesign)))
                            KeyPreview(padStyle(s, scale = 1f), Modifier.padding(top = 6.dp).width(210.dp).testTag("design_vorschau"))
                        }
                    },
                    modifier = Modifier.clickable { vm.screen = Screen.DESIGNS },
                )
            } }
            item(key = "frame_design") { Glow(vm, "frame_design") {
                SwitchRow(stringResource(R.string.frame_design), stringResource(R.string.frame_design_summary), s.frameDesign) { v ->
                    vm.set { it[K.frameDesign] = v }
                }
            } }
            item(key = "accent") { Glow(vm, "accent") {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.accent)) },
                    supportingContent = {
                        Column {
                            Text(ACCENTS.find { it.first == s.accent }?.let { accentLabel(it.first) } ?: stringResource(R.string.accent_other), Modifier.padding(bottom = 6.dp))
                            Row {
                                ACCENTS.forEach { (c, name) ->
                                    val sel = c == s.accent
                                    val label = accentLabel(c)
                                    val colorDesc = stringResource(if (sel) R.string.cd_color_selected else R.string.cd_color, label)
                                    Box(Modifier.padding(end = 6.dp).size(36.dp).clip(CircleShape)
                                        .background(if (c == 0L) MaterialTheme.colorScheme.surfaceVariant else Color(c))
                                        .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
                                        .clickable(role = Role.RadioButton, onClickLabel = label) { vm.set { it[K.accent] = c } }
                                        .semantics { contentDescription = colorDesc }
                                        .testTag("farbe_$name"),
                                        contentAlignment = Alignment.Center) {
                                        if (c == 0L) Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    },
                )
            } }
            item(key = "haptics") { Glow(vm, "haptics") { SwitchRow(stringResource(R.string.haptics), stringResource(R.string.haptics_summary), s.haptics) { v -> vm.set { it[K.haptics] = v } } } }
            item { Header(stringResource(R.string.section_gestures_quick)) }
            item(key = "gestures") { Glow(vm, "gestures") { ClickRow(stringResource(R.string.gestures), stringResource(R.string.gestures_summary, s.gestures.size)) { vm.screen = Screen.GESTURES } } }
            item(key = "quick") { Glow(vm, "quick") { ClickRow(stringResource(R.string.quick), stringResource(R.string.quick_summary, s.quick.size)) { vm.screen = Screen.QUICK } } }
            }
            if (page == SettingsPage.FENSTER) {
            item(key = "window_mode") { Glow(vm, "window_mode") { ClickRow(stringResource(R.string.window_mode), stringResource(if (s.fullscreen) R.string.window_fullscreen else R.string.window_compact)) { dialog = Dlg.WINDOW } } }
            item(key = "position") { Glow(vm, "position") { ClickRow(stringResource(R.string.position), stringResource(R.string.position_summary, posLabel(s.anchor))) { dialog = Dlg.POS } } }
            item(key = "position_reset") { Glow(vm, "position_reset") {
                val posToast = stringResource(R.string.toast_position_bottom)
                ClickRow(stringResource(R.string.position_reset), stringResource(R.string.position_reset_summary)) {
                    vm.set { it[K.anchor] = Anchor.UNTEN.name; it[K.pos] = 1f }
                    Toast.makeText(ctx, posToast, Toast.LENGTH_SHORT).show()
                }
            } }
            item(key = "width") { Glow(vm, "width") { ClickRow(stringResource(R.string.width), WIDTHS.find { it.first == s.width }?.let { stringResource(it.second) } ?:"${(s.width * 100).roundToInt()} %") { dialog = Dlg.WIDTH } } }
            item(key = "rows") { Glow(vm, "rows") { ClickRow(stringResource(R.string.rows), if (s.rows == 1) stringResource(R.string.rows_one) else stringResource(R.string.rows_summary, s.rows)) { dialog = Dlg.ROWS } } }
            item(key = "results_layout") { Glow(vm, "results_layout") { ClickRow(stringResource(R.string.results_layout), stringResource(if (s.tiles) R.string.results_tiles else R.string.results_list)) { dialog = Dlg.TILES } } }
            item { Header(stringResource(R.string.section_background)) }
            item(key = "dim") { Glow(vm, "dim") {
                SwitchRow(stringResource(R.string.dim), stringResource(if (s.fullscreen) R.string.dim_summary_fullscreen else R.string.dim_summary),
                    s.dim, enabled = !s.fullscreen) { v -> vm.set { it[K.dim] = v } }
            } }
            item(key = "blur") { Glow(vm, "blur") {
                // v0.14: Unschaerfe hinter dem Fenster - nur Android 12+ und wenn das System sie gerade erlaubt
                val blurOk = remember(vm.session) {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ctx.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
                }
                if (blurOk) PercentSliderRow(stringResource(R.string.blur),
                    stringResource(if (s.fullscreen) R.string.card_transparency_summary_fullscreen else R.string.blur_summary),
                    s.blur, 100, "regler_unschaerfe") { v -> vm.set { it[K.blur] = v } }
                else ClickRow(stringResource(R.string.blur), stringResource(
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) R.string.blur_unsupported else R.string.blur_disabled))
            } }
            item(key = "card_transparency") { Glow(vm, "card_transparency") {
                PercentSliderRow(stringResource(R.string.card_transparency),
                    stringResource(if (s.fullscreen) R.string.card_transparency_summary_fullscreen else R.string.card_transparency_summary),
                    s.cardTransparency, MAX_CARD_TRANSPARENCY, "regler_karte") { v -> vm.set { it[K.cardTransparency] = v } }
            } }
            item(key = "hide_from_recents") { Glow(vm, "hide_from_recents") {
                SwitchRow(stringResource(R.string.hide_from_recents), stringResource(R.string.hide_from_recents_summary), s.hideFromRecents) { v ->
                    vm.set { it[K.hideFromRecents] = v }
                    ctx.setHideFromRecents(v)
                }
            } }
            }
            if (page == SettingsPage.DARSTELLUNG) {
            item(key = "theme") { Glow(vm, "theme") { ClickRow(stringResource(R.string.theme), themeLabel(s.theme)) { dialog = Dlg.THEME } } }
            item(key = "palette") { Glow(vm, "palette") { ClickRow(stringResource(R.string.palette), paletteLabel(paletteFor(s.palette))) { dialog = Dlg.PALETTE } } }
            // hier wird das Aussehen gesucht: gleicher Weg zur Galerie wie unter "Tastatur"
            item { ClickRow(stringResource(R.string.key_design), designLabel(designFor(s.keyDesign))) { vm.screen = Screen.DESIGNS } }
            item(key = "dynamic_colors") { Glow(vm, "dynamic_colors") {
                val ok = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val custom = paletteFor(s.palette) != Palette.STANDARD
                SwitchRow(stringResource(R.string.dynamic_colors),
                    stringResource(if (custom) R.string.dynamic_colors_summary_palette else if (ok) R.string.dynamic_colors_summary else R.string.dynamic_colors_summary_old),
                    s.dynamicColor && ok && !custom, enabled = ok && !custom) { v -> vm.set { it[K.dynamic] = v } }
            } }
            item { Header(stringResource(R.string.section_tiles)) }
            item(key = "tile_size") { Glow(vm, "tile_size") { ClickRow(stringResource(R.string.tile_size), tileSizeLabel(s.tileSize)) { dialog = Dlg.TILESIZE } } }
            item(key = "icon_shape") { Glow(vm, "icon_shape") { ClickRow(stringResource(R.string.icon_shape), iconShapeLabel(s.iconShape)) { dialog = Dlg.ICONSHAPE } } }
            item(key = "notif_dots") { Glow(vm, "notif_dots") {
                val access = remember(vm.session) { NotifDots.hasAccess(ctx) }
                SwitchRow(stringResource(R.string.notif_dots),
                    stringResource(if (access) R.string.notif_dots_summary else R.string.notif_dots_summary_no_access),
                    s.notifDots && access) { v ->
                    vm.set { it[K.notifDots] = v }
                    if (v && !access) NotifDots.openAccessSettings(ctx)
                }
            } }
            item { Header(stringResource(R.string.icon_pack)) }
            item(key = "icon_pack") { Glow(vm, "icon_pack") {
                val p = packs
                when {
                    p == null -> ClickRow(stringResource(R.string.icon_pack), stringResource(R.string.icon_pack_searching))
                    p.isEmpty() -> ClickRow(stringResource(R.string.icon_pack), stringResource(R.string.icon_pack_none))
                    else -> ClickRow(stringResource(R.string.icon_pack), p.find { it.pkg == s.iconPack }?.label ?: stringResource(R.string.icon_system)) { dialog = Dlg.PACK }
                }
            } }
            if (s.iconPack.isNotEmpty()) item { PackPreview(s.iconPack, packs.orEmpty().find { it.pkg == s.iconPack }?.label, index) }
            }
            if (page == SettingsPage.EFFEKTE) {
            item(key = "key_popup") { Glow(vm, "key_popup") { SwitchRow(stringResource(R.string.key_popup), stringResource(R.string.key_popup_summary), s.keyPopup) { v -> vm.set { it[K.keyPopup] = v } } } }
            item(key = "icon_pop") { Glow(vm, "icon_pop") { ClickRow(stringResource(R.string.icon_pop), iconPopLabel(s.iconPop)) { dialog = Dlg.ICONPOP } } }
            item(key = "press_effect") { Glow(vm, "press_effect") { ClickRow(stringResource(R.string.press_effect), effectLabel(s.pressEffect)) { dialog = Dlg.EFFECT } } }
            item(key = "colorful_popup") { Glow(vm, "colorful_popup") { SwitchRow(stringResource(R.string.colorful_popup), stringResource(R.string.colorful_popup_summary), s.colorfulPopup) { v -> vm.set { it[K.colorfulPopup] = v } } } }
            item(key = "popup_transparency") { Glow(vm, "popup_transparency") {
                PercentSliderRow(stringResource(R.string.popup_transparency), stringResource(R.string.popup_transparency_summary),
                    s.popupTransparency, MAX_POPUP_TRANSPARENCY, "regler_popup") { v -> vm.set { it[K.popupTransparency] = v } }
            } }
            item {
                // Zum Ausprobieren: echte Tasten mit den aktuellen Popup-/Effekt-Einstellungen (ohne Eingabe)
                val p = padStyle(s, scale = 0.8f)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.effects_try)) },
                    supportingContent = {
                        Row(Modifier.width(240.dp).padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).padBackground(p.d).padding(3.dp)
                            .testTag("effekt_vorschau")) {
                            listOf("1" to "", "2" to "ABC", "3" to "DEF").forEachIndexed { i, (d, l) ->
                                PadKey(d, Modifier.weight(1f), p, sub = l, index = i) { }
                            }
                        }
                    },
                )
            }
            }
            if (page == SettingsPage.WIDGET) {
            item(key = "widget_transparent") { Glow(vm, "widget_transparent") { SwitchRow(stringResource(R.string.widget_transparent), stringResource(R.string.widget_transparent_summary), s.widgetTransparent) { v -> vm.setAndRefreshWidgets { it[K.widgetTransparent] = v } } } }
            item(key = "widget_search_bar") { Glow(vm, "widget_search_bar") { SwitchRow(stringResource(R.string.widget_search_bar), stringResource(R.string.widget_search_bar_summary), s.widgetSearchBar) { v -> vm.setAndRefreshWidgets { it[K.widgetSearchBar] = v } } } }
            item(key = "widget_variants") { Glow(vm, "widget_variants") { ClickRow(stringResource(R.string.widget_variants), stringResource(R.string.widget_variants_summary)) } }
            }
            if (page == SettingsPage.DATEN) {
            item { Header(stringResource(R.string.section_backup)) }
            item(key = "backup_export") { Glow(vm, "backup_export") { ClickRow(stringResource(R.string.backup_export), stringResource(R.string.backup_export_summary)) { exportDoc.launch("appdialer-nxt-einstellungen.txt") } } }
            item(key = "backup_import") { Glow(vm, "backup_import") { ClickRow(stringResource(R.string.backup_import), stringResource(R.string.backup_import_summary)) { importDoc.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) } } }
            item { Header(stringResource(R.string.section_index)) }
            item(key = "index_rebuild") { Glow(vm, "index_rebuild") {
                val apps = index.count { it.kind == Kind.APP }
                val contacts = index.count { it.kind == Kind.CONTACT }
                val rebuildToast = stringResource(R.string.toast_index_rebuilding)
                ClickRow(stringResource(R.string.index_rebuild), stringResource(R.string.index_summary, apps, contacts)) {
                    vm.rebuild(full = true)
                    Toast.makeText(ctx, rebuildToast, Toast.LENGTH_SHORT).show()
                }
            } }
            item(key = "hidden_show") { Glow(vm, "hidden_show") { ClickRow(stringResource(R.string.hidden_show), stringResource(R.string.hidden_count, s.hidden.size)) { vm.screen = Screen.HIDDEN } } }
            }
        }
    }
    when (dialog) {
        Dlg.KB -> ChoiceDialog(stringResource(R.string.keyboard), listOf("t9" to stringResource(R.string.keyboard_t9), "qwertz" to stringResource(R.string.keyboard_qwertz), "qwerty" to stringResource(R.string.keyboard_qwerty)),
            if (s.t9) "t9" else if (s.qwertz) "qwertz" else "qwerty", { dialog = Dlg.NONE }) { v ->
            vm.clear(); vm.set { it[K.t9] = v == "t9"; if (v != "t9") it[K.qwertz] = v == "qwertz" }; dialog = Dlg.NONE }
        Dlg.SORT -> ChoiceDialog(stringResource(R.string.sort), Sort.entries.map { it.name to sortLabel(it) }, s.sort.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.sort] = v }; dialog = Dlg.NONE
        }
        Dlg.START -> ChoiceDialog(stringResource(R.string.start_view), StartView.entries.map { it.name to startLabel(it) }, s.startView.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.startView] = v }; dialog = Dlg.NONE
        }
        Dlg.WINDOW -> ChoiceDialog(stringResource(R.string.window_mode), listOf("overlay" to stringResource(R.string.window_compact), "full" to stringResource(R.string.window_fullscreen)),
            if (s.fullscreen) "full" else "overlay", { dialog = Dlg.NONE }) { v -> vm.set { it[K.fullscreen] = v == "full" }; dialog = Dlg.NONE }
        Dlg.POS -> ChoiceDialog(stringResource(R.string.position), Anchor.entries.map { it.name to posLabel(it) }, s.anchor.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.anchor] = v }; dialog = Dlg.NONE
        }
        Dlg.WIDTH -> ChoiceDialog(stringResource(R.string.width), WIDTHS.map { it.first.toString() to stringResource(it.second) }, s.width.toString(), { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.width] = v.toFloat() }; dialog = Dlg.NONE
        }
        Dlg.ROWS -> ChoiceDialog(stringResource(R.string.rows), (1..10).map { "$it" to if (it == 1) stringResource(R.string.rows_one) else stringResource(R.string.rows_n, it) }, "${s.rows}", { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.rows] = v.toInt() }; dialog = Dlg.NONE
        }
        Dlg.TILES -> ChoiceDialog(stringResource(R.string.results_layout), listOf("tiles" to stringResource(R.string.results_tiles), "list" to stringResource(R.string.results_list)),
            if (s.tiles) "tiles" else "list", { dialog = Dlg.NONE }) { v -> vm.set { it[K.tiles] = v == "tiles" }; dialog = Dlg.NONE }
        Dlg.SCALE -> ChoiceDialog(stringResource(R.string.key_size), SCALES.map { it.first.toString() to stringResource(it.second) }, s.keyScale.toString(), { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.keyScale] = v.toFloat() }; dialog = Dlg.NONE
        }
        Dlg.THEME -> ChoiceDialog(stringResource(R.string.theme), ThemeMode.entries.map { it.name to themeLabel(it) }, s.theme.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.theme] = v }; dialog = Dlg.NONE
        }
        Dlg.PALETTE -> ChoiceDialog(stringResource(R.string.palette), Palette.entries.map { it.name to paletteLabel(it) }, paletteFor(s.palette).name, { dialog = Dlg.NONE },
            preview = { name -> PaletteSwatch(paletteFor(name)) }) { v ->
            vm.set { it[K.palette] = v }; dialog = Dlg.NONE
        }
        Dlg.EFFECT -> ChoiceDialog(stringResource(R.string.press_effect), PressEffect.entries.map { it.name to effectLabel(it) }, s.pressEffect.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.pressEffect] = v }; dialog = Dlg.NONE
        }
        Dlg.ICONPOP -> ChoiceDialog(stringResource(R.string.icon_pop), IconPop.entries.map { it.name to iconPopLabel(it) }, s.iconPop.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.iconPop] = v }; dialog = Dlg.NONE
        }
        Dlg.TILESIZE -> ChoiceDialog(stringResource(R.string.tile_size), TileSize.entries.map { it.name to tileSizeLabel(it) }, s.tileSize.name, { dialog = Dlg.NONE }) { v ->
            vm.set { it[K.tileSize] = v }; dialog = Dlg.NONE
        }
        Dlg.ICONSHAPE -> ChoiceDialog(stringResource(R.string.icon_shape), IconShape.entries.map { it.name to iconShapeLabel(it) }, s.iconShape.name, { dialog = Dlg.NONE },
            preview = { v ->
                // Vorschau mit dem Symbol der ersten App
                index.firstOrNull { it.kind == Kind.APP }?.let { e ->
                    EntryIcon(e, s.packFor(e.key), size = 36, Modifier.padding(top = 4.dp), IconShape.valueOf(v))
                }
            }) { v ->
            vm.set { it[K.iconShape] = v }; dialog = Dlg.NONE
        }
        Dlg.PACK -> ChoiceDialog(stringResource(R.string.icon_pack_choose), listOf("" to stringResource(R.string.icon_system)) + packs.orEmpty().map { it.pkg to it.label },
            s.iconPack, { dialog = Dlg.NONE }) { v -> vm.setIcons { it[K.iconPack] = v }; dialog = Dlg.NONE }
        Dlg.NONE -> {}
    }
}

/** Drei Farbpunkte (Hauptfarbe, Zweitfarbe, Flaeche) eines Farbthemas im Auswahldialog. */
@Composable
fun PaletteSwatch(p: Palette) {
    if (p == Palette.STANDARD) return
    val dark = MaterialTheme.colorScheme.surface.luminanceApprox() < 0.5f
    Row(Modifier.padding(top = 4.dp)) {
        listOf(if (dark) p.primaryDark else p.primaryLight, p.secondary, if (dark) p.variantDark else p.variantLight).forEach {
            Box(Modifier.padding(end = 6.dp).size(18.dp).clip(CircleShape).background(Color(it))
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}

private fun Color.luminanceApprox() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Vorschau: Name, Paket, Anzahl Zuordnungen, Beispiel-Icons installierter Apps (off-thread geladen). */
@Composable
fun PackPreview(pack: String, label: String?, index: List<Entry>) {
    val ctx = LocalContext.current
    val data by produceState<Pair<Int, List<ImageBitmap>>?>(null, pack, index) {
        value = withContext(Dispatchers.IO) {
            val map = IconPacks.appfilter(ctx, pack)
            val samples = index.asSequence().filter { it.kind == Kind.APP && ("${it.pkg}/${it.cls}" in map || it.pkg in map) }
                .take(6).mapNotNull { loadIcon(ctx, it, pack)?.asImageBitmap() }.toList()
            map.componentCount() to samples
        }
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(label ?: pack, style = MaterialTheme.typography.titleMedium)
            Text(pack, style = MaterialTheme.typography.bodySmall)
            val d = data
            if (d == null) Text(stringResource(R.string.loading)) else {
                Text(stringResource(R.string.icon_mappings, d.first), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 8.dp)) {
                    d.second.forEach { Image(it, null, Modifier.size(40.dp)); Spacer(Modifier.width(8.dp)) }
                }
                if (d.second.isEmpty()) Text(stringResource(R.string.icon_pack_no_match))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenScreen(vm: MainVm, s: Settings) {
    val index by vm.index.collectAsState()
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.hidden_title)) }, navigationIcon = {
            IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (s.hidden.isEmpty()) item { Text(stringResource(R.string.hidden_empty), Modifier.padding(24.dp)) }
            items(s.hidden.sorted()) { key ->
                val e = index.find { it.key == key }
                ListItem(
                    headlineContent = { Text(e?.name ?: key) },
                    supportingContent = e?.let { { Text(it.sub) } },
                    leadingContent = e?.let { { EntryIcon(it, s.packFor(it.key)) } },
                    trailingContent = { TextButton(onClick = { vm.setAndRefreshWidgets { it.toggle(K.hidden, key) } }) { Text(stringResource(R.string.hidden_unhide)) } },
                )
            }
        }
    }
}
