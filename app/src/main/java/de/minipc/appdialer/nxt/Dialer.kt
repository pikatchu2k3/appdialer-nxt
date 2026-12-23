package de.minipc.appdialer.nxt

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.minipc.appdialer.nxt.ui.theme.AppDialerNXTTheme
import de.minipc.appdialer.nxt.ui.theme.paletteFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(vm: MainVm, onDark: (Boolean) -> Unit, onDim: (Boolean) -> Unit, onBlur: (Int) -> Unit = {}, onClose: () -> Unit) {
    val s by vm.settings.collectAsState()
    // Bis die gespeicherten Einstellungen da sind, nichts Inhaltliches zeichnen (sonst blitzen die Standardwerte auf)
    val ready by vm.ready.collectAsState()
    if (!ready) { Box(Modifier.fillMaxSize()); return }
    // Overlay nur fuer die Suche; Einstellungen/Ausgeblendete sind immer ein normaler Vollbild-Screen
    val overlay = !s.fullscreen && vm.screen == Screen.MAIN
    LaunchedEffect(overlay, s.dim) { onDim(overlay && s.dim) }
    LaunchedEffect(overlay, s.blur) { onBlur(if (overlay) s.blur else 0) }
    val dark = when (s.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.HELL -> false
        else -> true
    }
    LaunchedEffect(dark) { onDark(dark) }
    AppDialerNXTTheme(darkTheme = dark, dynamicColor = s.dynamicColor, amoled = s.theme == ThemeMode.AMOLED,
        palette = paletteFor(s.palette)) { FxLayer {
        Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = BuildConfig.DEBUG },
            color = if (overlay) Color.Transparent else MaterialTheme.colorScheme.background) {
            BackHandler(enabled = vm.screen != Screen.MAIN) {
                if (vm.screen == Screen.SETTINGS) vm.settingsBack() else vm.screen = Screen.SETTINGS
            }
            val inPreview = vm.preview && vm.screen == Screen.MAIN
            // In der Vorschau fuehren Zuruecktaste und Tippen ausserhalb der Karte in die Einstellungen zurueck
            val close = if (inPreview) vm::endPreview else onClose
            BackHandler(enabled = overlay || inPreview, onBack = close)
            Box(Modifier.fillMaxSize()) {
                when (vm.screen) {
                    Screen.MAIN -> DialerScreen(vm, s, overlay, close)
                    Screen.SETTINGS -> SettingsScreen(vm, s)
                    Screen.HIDDEN -> HiddenScreen(vm, s)
                    Screen.DESIGNS -> DesignScreen(vm, s)
                    Screen.GESTURES -> GesturesScreen(vm, s)
                    Screen.QUICK -> QuickScreen(vm, s)
                    Screen.SHORTCUTS -> ShortcutsScreen(vm, s)
                }
                if (inPreview) {
                    // Schwebende Taste zurueck in die Einstellungen; dort, wo die Karte nicht sitzt
                    val atTop = !overlay || s.anchor != Anchor.OBEN
                    ExtendedFloatingActionButton(
                        onClick = vm::endPreview,
                        icon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) },
                        text = { Text(stringResource(R.string.preview_back)) },
                        modifier = Modifier.align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                            .safeDrawingPadding().padding(16.dp).testTag("vorschau_zurueck"),
                    )
                }
            }
        }
    } }
}

// ---------------- Startbildschirm ----------------

/** Lage der Overlay-Karte in der Sitzung: Unterkante (px), Ziehbereich, Eingabehoehe, Schluessel der Berechnung. */
private class CardGeo {
    var key: List<Any> = emptyList()
    var bottom = 0
    var range = 0..0
    var inputH = 0
}

@Composable
fun DialerScreen(vm: MainVm, s: Settings, overlay: Boolean, onClose: () -> Unit) {
    if (overlay) {
        val cur by rememberUpdatedState(s)
        val insets = WindowInsets.safeDrawing
        // Waehrend des Ziehens: Unterkante in px. Nur in der Layout-Phase gelesen -> kein Recompose, kein Ruckeln.
        var drag by remember { mutableStateOf<Int?>(null) }
        val geo = remember { CardGeo() }
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // Kartenaufteilung v0.6: Tastenfeld fest, Inhaltsbereich GENAU EINE Reihe (Kacheln bzw. Vorschlaege)
        val dens = LocalDensity.current
        val insetDp = with(dens) { (insets.getTop(dens) + insets.getBottom(dens)).toDp().value }
        val maxDp = minOf(maxHeight.value * 0.8f, maxHeight.value - insetDp - 16f)
        // Eine Reihe: beim Tippen die Vorschlaege, leer die zuletzt genutzten Apps - gleiche Hoehe,
        // damit die Karte beim ersten Zeichen nicht springt.
        val listWantDp = oneLineHeightDp(s.tileSize.scale) * listCount(s.rows)
        val dims = cardDims(maxDp, s.keyScale, listWantDp, if (s.t9) 4 else 3)
        val listNow = listWantDp.toFloat()
        val handle = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { drag = geo.bottom },
                onVerticalDrag = { ch, dy -> ch.consume(); drag = ((drag ?: geo.bottom) + dy.roundToInt()).coerceIn(geo.range) },
                onDragEnd = {
                    val b = drag ?: geo.bottom
                    geo.bottom = b; drag = null
                    // gespeichert wird der Anteil der Oberkante der Karte in Eingabehoehe (wie cardTop/FREI)
                    val f = fractionOf(b - geo.inputH, (geo.range.first - geo.inputH)..(geo.range.last - geo.inputH))
                    if (cur.anchor != Anchor.FREI || cur.pos != f) vm.set { it[K.anchor] = Anchor.FREI.name; it[K.pos] = f }
                },
                onDragCancel = { drag = null },
            )
        }
        // Tippen ausserhalb der Karte schliesst; die Karte selbst schluckt Taps (pointerInput)
        Layout(
            content = {
                // v0.13: Karte wahlweise durchscheinend; dann ohne Schatten (er schiene durch) und mit feinem Rand
                val cardAlpha = opacityOf(s.cardTransparency, MAX_CARD_TRANSPARENCY)
                val glass = cardAlpha < 1f
                DesignFrame(s) { Surface(
                    Modifier.pointerInput(Unit) { detectTapGestures { } }.testTag("karte"),
                    shape = RoundedCornerShape(24.dp),
                    color = if (glass) MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha) else MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp, shadowElevation = if (glass) 0.dp else 8.dp,
                    border = if (glass) BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)) else null,
                ) {
                    DialerContent(vm, s, overlay = true, onClose, Modifier.fillMaxWidth(), handle, listNow, dims.keyScale)
                } }
            },
            modifier = Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = stringResource(R.string.button_close), onClick = onClose),
        ) { m, c ->
            val top = insets.getTop(this); val bottom = insets.getBottom(this); val edge = 8.dp.roundToPx()
            val w = (c.maxWidth * clampWidth(s.width)).roundToInt()
            // hoechstens 80 % der Hoehe und nie groesser als der sichere Bereich; wird es eng, scrollt die Liste
            val maxH = minOf((c.maxHeight * 0.8f).roundToInt(), c.maxHeight - top - bottom - 2 * edge).coerceAtLeast(0)
            val p = m[0].measure(Constraints(minWidth = w, maxWidth = w, maxHeight = maxH))
            // Leer und beim Tippen unterscheidet sich nur der (feste) Trefferbereich -> Eingabehoehe schon vorab bekannt.
            // p.height enthaelt die Liste schon gekappt (weight + height(listNow)), darum nichts mehr abziehen.
            val inputH = minOf(maxH, p.height)
            // Unterkante (= Tastatur) einmal je Sitzung; neu nur bei Fenster/Insets/Eingabehoehe/Position - nie wegen der Trefferzahl
            val key = listOf(c.maxHeight, top, bottom, inputH, s.anchor, s.pos)
            if (key != geo.key) {
                geo.key = key
                geo.inputH = inputH
                geo.range = bottomRange(c.maxHeight, inputH, top, bottom, edge)
                geo.bottom = sessionBottom(c.maxHeight, inputH, s.anchor, s.pos, top, bottom, edge, 24.dp.roundToPx())
            }
            val b = drag?.coerceIn(geo.range) ?: geo.bottom
            layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - w) / 2, b - p.height) }
        }
        }
    } else {
        DesignFrame(s) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                DialerContent(vm, s, overlay = false, onClose, Modifier.fillMaxSize().safeDrawingPadding(), handle = null, null, s.keyScale)
                // v0.15: Verlauf des Tastenfelds unter der Navigationsleiste weiterfuehren, sonst bricht er dort ab
                val end = if (s.frameDesign) padStyle(s).d.background2 else 0L
                if (end != 0L) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.safeDrawing).background(Color(end)))
            }
        }
    }
}

/**
 * v0.15: Karte (Kopfzeile, Trefferbereich, Rand, Kontextmenue) in den Farben der Tastenfeld-Vorlage statt des
 * App-Farbthemas - sonst sitzt z. B. ein blaues "Ozean"-Tastenfeld in einem grauen Rahmen. Ohne eigenen Grund
 * (System/Material You) oder mit ausgeschalteter Einstellung bleibt alles beim App-Farbthema.
 */
@Composable
fun DesignFrame(s: Settings, content: @Composable () -> Unit) {
    val f = if (s.frameDesign) padStyle(s).d.frame() else null
    if (f == null) { content(); return }
    val bg = Color(f.surface); val on = Color(f.onSurface)
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
        background = bg, onBackground = on, surface = bg, onSurface = on,
        surfaceVariant = Color(f.tile), onSurfaceVariant = Color(f.onVariant),
        primary = Color(f.primary), primaryContainer = Color(f.tile), onPrimaryContainer = on,
        // Menues und Dialoge aus der Karte: gleicher Grund, damit die Schrift lesbar bleibt
        surfaceContainerLowest = bg, surfaceContainerLow = bg, surfaceContainer = bg,
        surfaceContainerHigh = bg, surfaceContainerHighest = bg, surfaceBright = bg, surfaceDim = bg,
        // Keine Toenung durch die Erhoehung der Karte: die eigene Farbe. Transparent waere falsch - Material setzt nur
        // den Alphawert neu und legt dann Schwarz ueber die Karte (heller Kopf sichtbar grauer als das Tastenfeld).
        surfaceTint = bg,
        outline = Color(f.onVariant).copy(alpha = 0.5f),
    ), content = content)
}

/** Suchzeile + Treffer (Kacheln seitlich oder Liste) + Tastatur. Overlay: Trefferbereich mit fester Hoehe. */
@Composable
fun DialerContent(
    vm: MainVm, s: Settings, overlay: Boolean, onClose: () -> Unit, modifier: Modifier, handle: Modifier?,
    listDp: Float?, keyScale: Float,
) {
    Column(modifier) {
        QueryHeader(vm, handle)
        Spacer(Modifier.height(GAP_DP.dp))
        Hits(vm, s, overlay, listDp)
        val ctx = LocalContext.current
        val closeNow by rememberUpdatedState(onClose)
        val openSettings = remember(vm) { { vm.openSettings() } }
        val onGesture = remember(vm, ctx) { { g: Gesture -> vm.gesture(ctx, g) { closeNow() } } }
        if (s.t9) T9Pad(vm, s, keyScale, openSettings, onGesture) else Qwerty(vm, s, keyScale, openSettings, onGesture)
    }
}

/** Kopfzeile; liest die Eingabe selbst, damit nur sie (nicht das Tastenfeld) bei jedem Zeichen neu gezeichnet wird. */
@Composable
private fun QueryHeader(vm: MainVm, handle: Modifier?) {
    val q by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    // Kopfzeile: Ziehgriff (verschiebt die ganze Karte; im Vollbild ohne Zieh-Wirkung, handle = null).
    // Leer zeigt sie den Griff, beim Tippen die Eingabe - keine eigene Suchzeile mehr (Einstellungen: Langdruck auf ABC/123).
    val gripDesc = stringResource(if (handle != null) R.string.cd_move_window else R.string.cd_move_window_compact_only)
    val hitsDesc = stringResource(R.string.search_hits_desc, results.count { it.kind != Kind.CALL })
    Box(Modifier.fillMaxWidth().height(GRIP_DP.dp).then(handle ?: Modifier).testTag("griff")
        .semantics { contentDescription = gripDesc },
        contentAlignment = Alignment.Center) {
        if (q.isEmpty()) Box(Modifier.size(40.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)))
        else Text(q, Modifier.padding(horizontal = 16.dp).testTag("suchfeld").semantics { contentDescription = "$q, $hitsDesc" },
            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface)
        // Zahnrad rechts in der Kopfzeile (Langdruck auf ABC/123 geht zusaetzlich)
        IconButton(onClick = { vm.openSettings() }, Modifier.align(Alignment.CenterEnd).size(GRIP_DP.dp).testTag("einstellungen")) {
            Icon(Icons.Filled.Settings, stringResource(R.string.settings_title), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Trefferbereich (Startansicht, Treffer, Leertext); liest Eingabe, Treffer und Startansicht selbst. */
@Composable
private fun ColumnScope.Hits(vm: MainVm, s: Settings, overlay: Boolean, listDp: Float?) {
    val q by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val home by vm.home.collectAsState()
    val indexed = vm.index.collectAsState().value.isNotEmpty()
    // Benachrichtigungspunkte einmal sammeln, nicht je Kachel
    val dots by (if (s.notifDots) NotifDots.packages else NO_DOTS).collectAsState()
    // Overlay v0.6: GENAU EINE Reihe (Kacheln bzw. Vorschlaege) mit fester Hoehe - die Karte
    // springt beim ersten Zeichen nicht und der Inhalt wandert von "zuletzt genutzt" zu "Treffer".
    val listMod = (if (listDp != null) Modifier.weight(1f, fill = false).height(listDp.dp)
        else Modifier.weight(1f)).fillMaxWidth()
    // Kachelbreite aus der Kartenbreite (minus 12 dp Innenabstand links): n ganze Kacheln + Anschnitt der naechsten
    val cardDp = LocalConfiguration.current.screenWidthDp * (if (overlay) clampWidth(s.width) else 1f)
    val tileW = if (s.tiles) tileWidthDp(cardDp - 12, s.tileSize.scale).dp else null
    val tilePad = PaddingValues(horizontal = 12.dp)
    val gap = Arrangement.spacedBy(TILE_GAP_DP.dp)
    // Ueberschrift nur bei mehreren Zeilen - bei einer Zeile frisst sie 24 dp und schneidet
    // die App-Namen unter den Symbolen ab (v0.6.1).
    val withHead = showSectionHeader(listCount(s.rows))
    if (q.isEmpty()) {
        // v0.6: eine Zeile "zuletzt genutzt" OBEN im Bereich (frueher unten, darueber Leerraum)
        LazyColumn(listMod.testTag("startliste")) {
            home.forEach { (title, list) ->
                if (withHead) item(key = "h|$title") { Header(homeTitle(title)) }
                // gleiche App darf in "Zuletzt" und "Haeufig" stehen -> Schluessel pro Abschnitt
                if (tileW != null) item(key = "r|$title") {
                    // Frischer Scrollzustand bei jeder Aenderung der Reihe und bei jedem App-Eintritt:
                    // ein LazyRow haelt seine Position sonst per key fest, und wenn die Liste umsortiert
                    // wird (gerade genutzte App rutscht nach vorn), wandert der neue erste Eintrag links
                    // aus dem Bild - der Nutzer muesste erst wischen, um ihn zu sehen.
                    val rowState = remember(list.map { it.key }, vm.session) { LazyListState() }
                    LazyRow(state = rowState, modifier = Modifier.fillMaxWidth().testTag("kachelreihe"),
                        contentPadding = tilePad, horizontalArrangement = gap) {
                        items(list, key = { it.key }) { EntryRow(it, s, vm, dots, tileW) }
                    }
                } else items(list, key = { "$title|${it.key}" }) { EntryRow(it, s, vm, dots) }
            }
            // Erst wenn die App-Liste da ist: sonst blitzt der Leertext kurz auf (Liste noch im Laden)
            if (indexed && home.all { it.second.isEmpty() }) item {
                Text(stringResource(if (s.startView == StartView.KEINE) R.string.search_hint else R.string.home_empty),
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else if (results.isEmpty()) {
        Box(listMod.testTag("ergebnisse")) {
            Text(stringResource(R.string.search_no_hits), Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else if (tileW != null) {
        // so viele Kachelreihen, wie in die Hoehe passen; waagerecht wischen, Reihenfolge wie in der Liste.
        // Frischer Zustand je Trefferliste/Eintritt: die besten Treffer stehen links und muessen ohne
        // Wischen sichtbar sein (gleiche Falle wie in der Startansicht).
        val gridState = remember(results.map { it.key }, vm.session) { LazyGridState() }
        // KEIN zusaetzlicher oberer Innenabstand: mit top = 6 dp sass die Kachelreihe beim Tippen
        // 6 dp tiefer als in der Startansicht (1297 statt 1281 px am Emulator) - die Reihe sprang
        // beim ersten Zeichen und die Kachel verlor 6 dp Hoehe, obwohl der Bereich nur EINE Reihe
        // hoch ist. Der Abstand zur Suchzeile kommt bereits aus dem Spacer darueber (GAP_DP).
        LazyHorizontalGrid(GridCells.FixedSize(tileHDp(s.tileSize.scale).dp), listMod.testTag("ergebnisse"),
            state = gridState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp), horizontalArrangement = gap, verticalArrangement = gap) {
            gridItems(results, key = { it.key }) { EntryRow(it, s, vm, dots, tileW) }
        }
    } else {
        LazyColumn(listMod.testTag("ergebnisse")) {
            items(results, key = { it.key }) { EntryRow(it, s, vm, dots) }
        }
    }
}

private val NO_DOTS = MutableStateFlow<Set<String>>(emptySet())

/**
 * Wie viele Zeilen der Inhaltsbereich hoch ist.
 *
 * Standard 1 (Nutzerwunsch v0.6). Bestandsinstallationen koennen in den Einstellungen
 * weiterhin mehrere Zeilen waehlen; dann ist die erste Zeile sichtbar und der Rest scrollbar.
 */
fun listCount(rows: Int): Int = rows.coerceIn(1, 10)

@Composable
fun Header(text: String) = Text(
    text, Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp).semantics { heading() },
    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(e: Entry, s: Settings, vm: MainVm, dots: Set<String>, tile: Dp? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var packDialog by remember { mutableStateOf(false) }
    var quickDialog by remember { mutableStateOf(false) }
    val fav = e.key in s.favorites
    // v0.14: Benachrichtigungspunkt (nur mit Einstellung und Benachrichtigungszugriff)
    val dot = s.notifDots && e.kind == Kind.APP && e.pkg in dots
    val sc = s.tileSize.scale
    val isApp = e.kind == Kind.APP || e.kind == Kind.SHORTCUT
    val title = if (e.kind == Kind.CALL) stringResource(R.string.call_number, e.number) else e.name
    // v0.13: Symbol-Popup und Effekt beim Antippen
    val fxHost = LocalFx.current
    val fx = s.fxStyle()
    val iconBounds = remember { BoundsHolder() }
    val iconTrack = if (fxHost != null && fx.any) Modifier.trackBounds(iconBounds) else Modifier
    val src = remember { MutableInteractionSource() }
    val surfaceArgb = MaterialTheme.colorScheme.surfaceVariant.toArgb().toLong() and 0xFFFFFFFFL
    val dens = LocalDensity.current.density
    if (fxHost != null && fx.any) PressWatcher(src,
        onDown = { fxHost.iconDown(fx, cachedIcon(e, s.packFor(e.key))?.asImageBitmap(), e.name.take(1).uppercase(), iconBounds.rect, surfaceArgb, dens) },
        onUp = fxHost::releaseIcon)
    val click = Modifier.combinedClickable(
        interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current,
        onClickLabel = stringResource(if (isApp) R.string.action_start else R.string.action_call),
        onLongClickLabel = stringResource(R.string.action_options),
        onLongClick = { if (e.kind != Kind.CALL) menu = true },
        // Mit Popup/Effekt kurz warten, damit die Animation zu sehen ist, bevor die App den Bildschirm uebernimmt
        onClick = { if (fx.any) scope.launch { delay(LAUNCH_DELAY_MS); vm.open(ctx, e) } else vm.open(ctx, e) },
    )
    Box {
        if (tile != null) {
            // Kachel: Icon, Name (2 Zeilen), Zusatz klein; feste Groesse
            Column(
                Modifier.width(tile).height(tileHDp(sc).dp).clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)).then(click)
                    .padding(horizontal = 4.dp, vertical = 4.dp).testTag("kachel"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,   // Symbol + Name mittig in der Kachel
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EntryIcon(e, s.packFor(e.key), size = tileIconDp(sc), iconTrack, s.iconShape)
                    if (fav) Icon(Icons.Filled.Star, stringResource(R.string.cd_favorite), Modifier.size(16.dp).align(Alignment.TopEnd), tint = MaterialTheme.colorScheme.primary)
                    if (dot) NotifDot(Modifier.align(Alignment.TopStart))
                }
                Text(title, Modifier.padding(top = 2.dp), maxLines = if (e.kind == Kind.SHORTCUT) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                // Nur Kontakte (Nummer) und Shortcuts (App) zeigen eine zweite Zeile. Apps: nur der Name (Nutzerwunsch).
                if (e.kind == Kind.CONTACT || e.kind == Kind.SHORTCUT) Text(e.sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else
        // kompakte Zeile (50 dp, Icon 38 dp): mind. 6 Treffer passen in die Overlay-Karte
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).then(click).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                EntryIcon(e, s.packFor(e.key), size = 46, iconTrack, s.iconShape)
                if (dot) NotifDot(Modifier.align(Alignment.TopStart))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                // Nur Kontakte (Nummer) und Shortcuts (App) zeigen eine zweite Zeile; Apps nur den Namen (Nutzerwunsch).
                if (e.kind == Kind.CONTACT || e.kind == Kind.SHORTCUT) Text(e.sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (fav) Icon(Icons.Filled.Star, stringResource(R.string.cd_favorite), tint = MaterialTheme.colorScheme.primary)
        }
        if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
            if (e.kind == Kind.CONTACT) DropdownMenuItem(text = { Text(stringResource(R.string.action_call)) }, onClick = { menu = false; vm.open(ctx, e) })
            DropdownMenuItem(text = { Text(stringResource(if (isApp) R.string.menu_app_info else R.string.menu_show_contact)) },
                onClick = { menu = false; ctx.openInfo(e) })
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_pin_shortcut)) }, onClick = {
                menu = false
                scope.launch {
                    val bmp = withContext(Dispatchers.IO) { loadIcon(ctx, e, s.packFor(e.key)) }
                    ctx.pinShortcut(e, bmp)
                }
            })
            DropdownMenuItem(text = { Text(stringResource(if (fav) R.string.menu_unfavorite else R.string.menu_favorite)) },
                onClick = { menu = false; vm.setAndRefreshWidgets { it.toggle(K.favorites, e.key) } })
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_hide)) }, onClick = { menu = false; vm.setAndRefreshWidgets { it.toggle(K.hidden, e.key) } })
            if (e.kind == Kind.APP) DropdownMenuItem(text = { Text(stringResource(R.string.menu_icon_pack_for_app)) },
                onClick = { menu = false; packDialog = true })
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_quick)) }, onClick = { menu = false; quickDialog = true })
            // Langdruck auf ein App-Symbol: Deinstallieren (System-Dialog; nicht fuer Systemapps und diese App)
            if (ctx.canUninstall(e)) DropdownMenuItem(text = { Text(stringResource(R.string.menu_uninstall)) },
                onClick = { menu = false; ctx.uninstallApp(e) })
        }
    }
    if (quickDialog) QuickAssignDialog(e, s, vm.index.collectAsState().value, vm) { quickDialog = false }
    if (packDialog) {
        LaunchedEffect(Unit) { vm.ensurePacks() }
        val packs by vm.packs.collectAsState()
        val opts = listOf("*" to stringResource(R.string.icon_override_global), "" to stringResource(R.string.icon_override_system)) +
            packs.orEmpty().map { it.pkg to it.label }
        ChoiceDialog(stringResource(R.string.icon_for_app, e.name), opts, s.iconOverrides[e.key] ?: "*",
            onDismiss = { packDialog = false }) { v ->
            vm.setOverride(e.key, v.takeIf { it != "*" }); packDialog = false
        }
    }
}

@Composable
fun EntryIcon(e: Entry, pack: String, size: Int = 40, modifier: Modifier = Modifier, shape: IconShape = IconShape.ORIGINAL) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(cachedIcon(e, pack)?.asImageBitmap(), e.key, pack) {
        if (value == null) value = withContext(Dispatchers.IO) { loadIcon(ctx, e, pack) }?.asImageBitmap()
    }
    val b = bmp
    if (b != null) {
        // Apps: randlos, damit das Symbol die Kachel/das Icon-Feld ganz ausfüllt (Nutzerwunsch v0.4.2).
        // Adaptive Icons bringen ihren eigenen Rand mit, deshalb hier bewusst KEIN zusätzliches Padding.
        // Deaktivierte Apps blass: sie starten nur ueber App Ops Shizuku
        Image(b, null, modifier.size(size.dp).clip(if (e.kind == Kind.APP || e.kind == Kind.SHORTCUT) shape.compose() else CircleShape),
            alpha = if (e.disabled) 0.45f else 1f)
    } else {
        Box(modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center) {
            if (e.kind == Kind.CALL) Icon(Icons.Filled.Call, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            else Text(e.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** v0.14: Symbolform als Compose-Form. ORIGINAL = randlos wie bisher. */
fun IconShape.compose(): androidx.compose.ui.graphics.Shape = when (this) {
    IconShape.ORIGINAL -> RoundedCornerShape(0)
    IconShape.KREIS -> CircleShape
    IconShape.ABGERUNDET -> RoundedCornerShape(30)
    IconShape.QUADRAT -> RoundedCornerShape(12)
    IconShape.TROPFEN -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 12, bottomStartPercent = 50)
}

/** Benachrichtigungspunkt oben links am Symbol. */
@Composable
fun NotifDot(modifier: Modifier) = Box(modifier.size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(1.5.dp)
    .clip(CircleShape).background(MaterialTheme.colorScheme.tertiary).testTag("benachrichtigungspunkt"))

// ---------------- Tastaturen ----------------

