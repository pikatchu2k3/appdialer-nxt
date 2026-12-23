package de.minipc.appdialer.nxt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag

// v0.14: Wischgesten, Schnellzugriff und Auswahl der App-Shortcuts.

// ---------------- Wischerkennung auf dem Tastenfeld ----------------

/**
 * Erkennt Wischgesten auf dem Tastenfeld. Laeuft im Initial-Durchgang VOR den Tasten: erst wenn ein Wisch einer
 * definierten Geste entspricht, werden die Bewegungen verbraucht - die Taste darunter bricht dann ab und tippt nichts.
 * Ohne passende Geste bleibt alles wie gehabt (Tippen, Langdruck).
 */
@Composable
fun Modifier.padGestures(gestures: List<Gesture>, t9: Boolean, rows: Int, onGesture: (Gesture) -> Unit): Modifier {
    if (!hasGestures(gestures, t9)) return this
    val cb = rememberUpdatedState(onGesture)
    return pointerInput(gestures, t9, rows) {
        val threshold = SWIPE_MIN_DP * density
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = down.position
            var fired = false
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!fired) {
                    val d = ch.position - start
                    val dir = swipeDir(d.x, d.y, threshold)
                    val g = dir?.let { matchGesture(gestures, t9, it, start.x, start.y, size.width.toFloat(), size.height.toFloat(), rows) }
                    if (g != null) { fired = true; cb.value(g) }
                }
                if (fired) ch.consume()
                if (!ch.pressed) break
            }
        }
    }
}

// ---------------- Beschriftungen ----------------

@Composable
fun padLabel(p: PadKind) = stringResource(when (p) {
    PadKind.BEIDE -> R.string.pad_both; PadKind.T9 -> R.string.keyboard_t9; PadKind.QWERTY -> R.string.pad_letters
})

@Composable
fun dirLabel(d: SwipeDir) = stringResource(when (d) {
    SwipeDir.OBEN -> R.string.dir_up; SwipeDir.UNTEN -> R.string.dir_down
    SwipeDir.LINKS -> R.string.dir_left; SwipeDir.RECHTS -> R.string.dir_right
})

@Composable
fun zoneLabel(z: SwipeZone) = stringResource(when (z) {
    SwipeZone.UEBERALL -> R.string.zone_anywhere; SwipeZone.LINKS -> R.string.zone_left
    SwipeZone.MITTE -> R.string.zone_middle; SwipeZone.RECHTS -> R.string.zone_right
    SwipeZone.OBERE_REIHE -> R.string.zone_top_row; SwipeZone.UNTERE_REIHE -> R.string.zone_bottom_row
    SwipeZone.RAND -> R.string.zone_edge
})

@Composable
fun actionLabel(a: SwipeAction) = stringResource(when (a) {
    SwipeAction.LOESCHEN -> R.string.gaction_backspace; SwipeAction.ALLES_LOESCHEN -> R.string.gaction_clear
    SwipeAction.TASTATUR -> R.string.gaction_keyboard; SwipeAction.EINSTELLUNGEN -> R.string.gaction_settings
    SwipeAction.SCHLIESSEN -> R.string.gaction_close; SwipeAction.ERSTER_TREFFER -> R.string.gaction_first
    SwipeAction.LETZTE_APP -> R.string.gaction_last; SwipeAction.APP -> R.string.gaction_app
})

private val ARROWS = mapOf(SwipeDir.OBEN to "↑", SwipeDir.UNTEN to "↓", SwipeDir.LINKS to "←", SwipeDir.RECHTS to "→")

/** Name eines Ziels (App/Kontakt/Shortcut) zum Schluessel, sonst "nicht gefunden". */
@Composable
fun targetName(index: List<Entry>, key: String): String =
    index.find { it.key == key }?.name?.ifBlank { null } ?: stringResource(R.string.target_missing)

// ---------------- Startbereich-Vorschau ----------------

/** Schema eines Tastenfelds mit hervorgehobenem Startbereich und Pfeil in Wischrichtung. */
@Composable
fun ZonePreview(zone: SwipeZone, dir: SwipeDir, rows: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Canvas(modifier.size(96.dp, 32.dp * rows / 3 + 40.dp)) {
        val w = size.width; val h = size.height
        // Tastenraster
        val cols = if (rows == 4) 3 else 10
        val cw = w / cols; val rh = h / rows
        for (r in 0 until rows) for (c in 0 until cols)
            drawRoundRect(cs.surfaceVariant, Offset(c * cw + 1.5f, r * rh + 1.5f), Size(cw - 3f, rh - 3f),
                androidx.compose.ui.geometry.CornerRadius(4f))
        // Startbereich (abgetastet, damit die Vorschau genau der Logik entspricht)
        val n = 24
        for (i in 0 until n) for (j in 0 until n) {
            val x = (i + 0.5f) * w / n; val y = (j + 0.5f) * h / n
            if (inZone(zone, x, y, w, h, rows)) drawRect(cs.primary.copy(alpha = 0.45f), Offset(i * w / n, j * h / n), Size(w / n + 0.5f, h / n + 0.5f))
        }
        val c = Offset(w / 2, h / 2)
        val len = minOf(w, h) * 0.35f
        val end = c + when (dir) {
            SwipeDir.OBEN -> Offset(0f, -len); SwipeDir.UNTEN -> Offset(0f, len)
            SwipeDir.LINKS -> Offset(-len, 0f); SwipeDir.RECHTS -> Offset(len, 0f)
        }
        drawLine(cs.onSurface, c, end, 3.dp.toPx())
        drawCircle(cs.onSurface, 4.dp.toPx(), end)
        drawRect(cs.outline, Offset.Zero, size, style = Stroke(1.dp.toPx()))
    }
}

// ---------------- Auswahl eines Ziels ----------------

/** Ziel waehlen: Apps, Kontakte und freigegebene Shortcuts, mit Filterfeld. */
@Composable
fun EntryPickerDialog(title: String, entries: List<Entry>, s: Settings, onDismiss: () -> Unit, onPick: (Entry) -> Unit) {
    var filter by remember { mutableStateOf("") }
    val shown = remember(entries, filter) {
        val f = filter.trim().lowercase()
        entries.filter { f.isEmpty() || it.name.lowercase().contains(f) || it.sub.lowercase().contains(f) }
            .sortedBy { it.name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth().testTag("ziel_filter"), singleLine = true,
                    label = { Text(stringResource(R.string.picker_filter)) })
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.key }) { e ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(e) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            EntryIcon(e, s.packFor(e.key), size = 36, shape = s.iconShape)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (e.kind != Kind.APP) Text(e.sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } },
    )
}

/** Was im Auswahldialog steht: alles, was die Suche finden kann. */
fun pickable(index: List<Entry>, s: Settings) = index.filter {
    it.kind == Kind.APP || it.kind == Kind.CONTACT || (it.kind == Kind.SHORTCUT && it.key in s.shortcutsOn)
}

// ---------------- Gesten ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChipRow(title: String, values: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { v -> FilterChip(selected = v == selected, onClick = { onPick(v) }, label = { Text(label(v)) }) }
    }
}

@Composable
fun GestureEditor(
    initial: Gesture, isNew: Boolean, index: List<Entry>, s: Settings,
    onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Gesture) -> Unit,
) {
    var g by remember { mutableStateOf(initial) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.gesture_new else R.string.gesture_edit)) },
        text = {
            LazyColumn {
                item {
                    ChipRow(stringResource(R.string.gesture_pad), PadKind.entries, g.pad, { padLabel(it) }) { g = g.copy(pad = it) }
                    ChipRow(stringResource(R.string.gesture_dir), SwipeDir.entries, g.dir, { "${ARROWS[it]} ${dirLabel(it)}" }) { g = g.copy(dir = it) }
                    ChipRow(stringResource(R.string.gesture_zone), SwipeZone.entries, g.zone, { zoneLabel(it) }) { g = g.copy(zone = it) }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (g.pad != PadKind.QWERTY) ZonePreview(g.zone, g.dir, 4)
                        if (g.pad != PadKind.T9) ZonePreview(g.zone, g.dir, 3)
                    }
                    ChipRow(stringResource(R.string.gesture_action), SwipeAction.entries, g.action, { actionLabel(it) }) {
                        g = g.copy(action = it); if (it == SwipeAction.APP && g.target.isEmpty()) picking = true
                    }
                    if (g.action == SwipeAction.APP) TextButton(onClick = { picking = true }) {
                        Text(if (g.target.isEmpty()) stringResource(R.string.gesture_pick_app) else targetName(index, g.target))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = g.action != SwipeAction.APP || g.target.isNotEmpty(), onClick = { onSave(g) }) {
                Text(stringResource(R.string.button_save))
            }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text(stringResource(R.string.button_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
            }
        },
    )
    if (picking) EntryPickerDialog(stringResource(R.string.gesture_pick_app), pickable(index, s), s, { picking = false }) {
        g = g.copy(target = it.key); picking = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GesturesScreen(vm: MainVm, s: Settings) {
    val index by vm.index.collectAsState()
    var editing by remember { mutableStateOf<Int?>(null) }   // -1 = neu
    fun save(list: List<Gesture>) = vm.set { it[K.gestures] = encodeGestures(list) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.gestures)) }, navigationIcon = {
            IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        }, actions = {
            IconButton(onClick = { editing = -1 }, Modifier.testTag("geste_neu")) { Icon(Icons.Filled.Add, stringResource(R.string.gesture_new)) }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { Text(stringResource(R.string.gestures_intro), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (s.gestures.isEmpty()) item {
                ClickRow(stringResource(R.string.gestures_presets), stringResource(R.string.gestures_presets_summary)) { save(GESTURE_PRESETS) }
            }
            s.gestures.forEachIndexed { i, g ->
                item(key = "g$i") {
                    val what = actionLabel(g.action) + if (g.action == SwipeAction.APP) ": ${targetName(index, g.target)}" else ""
                    ListItem(
                        leadingContent = { Text(ARROWS[g.dir].orEmpty(), fontSize = 28.sp, fontWeight = FontWeight.Bold) },
                        headlineContent = { Text(what) },
                        supportingContent = { Text("${padLabel(g.pad)} · ${zoneLabel(g.zone)}") },
                        trailingContent = {
                            IconButton(onClick = { save(s.gestures.filterIndexed { j, _ -> j != i }) }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.button_delete))
                            }
                        },
                        modifier = Modifier.clickable { editing = i }.testTag("geste_$i"),
                    )
                }
            }
        }
    }
    editing?.let { i ->
        val isNew = i < 0
        GestureEditor(if (isNew) Gesture(PadKind.BEIDE, SwipeDir.OBEN, SwipeZone.UEBERALL, SwipeAction.EINSTELLUNGEN) else s.gestures[i],
            isNew, index, s, onDismiss = { editing = null },
            onDelete = { save(s.gestures.filterIndexed { j, _ -> j != i }); editing = null }) { g ->
            save(if (isNew) s.gestures + g else s.gestures.mapIndexed { j, old -> if (j == i) g else old }); editing = null
        }
    }
}

// ---------------- Schnellzugriff ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickScreen(vm: MainVm, s: Settings) {
    val index by vm.index.collectAsState()
    var picking by remember { mutableStateOf<String?>(null) }
    fun save(m: Map<String, String>) = vm.set { it[K.quick] = encodeMap(m) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.quick)) }, navigationIcon = {
            IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { Text(stringResource(R.string.quick_intro), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            for ((title, t9, keys) in listOf(Triple(R.string.keyboard_t9, true, QUICK_T9), Triple(R.string.pad_letters, false, QUICK_QWERTY))) {
                item { Header(stringResource(title)) }
                items(keys, key = { quickKey(t9, it) }) { c ->
                    val k = quickKey(t9, c)
                    val target = s.quick[k]
                    ListItem(
                        leadingContent = {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Text(c.uppercase(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        headlineContent = { Text(if (target == null) stringResource(R.string.quick_free) else targetName(index, target)) },
                        trailingContent = target?.let { { IconButton(onClick = { save(s.quick - k) }) { Icon(Icons.Filled.Close, stringResource(R.string.button_delete)) } } },
                        modifier = Modifier.clickable { picking = k }.testTag("schnell_$k"),
                    )
                }
            }
        }
    }
    picking?.let { k ->
        EntryPickerDialog(stringResource(R.string.quick_pick, k.substringAfter(':').uppercase()), pickable(index, s), s, { picking = null }) {
            save(s.quick + (k to it.key)); picking = null
        }
    }
}

/** Dialog aus dem Kontextmenue: diese App auf eine Taste legen. */
@Composable
fun QuickAssignDialog(e: Entry, s: Settings, index: List<Entry>, vm: MainVm, onDismiss: () -> Unit) {
    val keys = if (s.t9) QUICK_T9 else QUICK_QWERTY
    val free = stringResource(R.string.quick_free)
    val opts = keys.map { c ->
        val k = quickKey(s.t9, c)
        val cur = s.quick[k]
        k to "${c.uppercase()} – ${if (cur == null) free else index.find { it.key == cur }?.name ?: cur}"
    }
    val selected = s.quick.entries.firstOrNull { it.value == e.key && it.key.startsWith(if (s.t9) "t9:" else "qw:") }?.key.orEmpty()
    ChoiceDialog(stringResource(R.string.quick_assign_title, e.name), opts, selected, onDismiss) { k ->
        // eine App liegt je Tastenfeld auf hoechstens einer Taste
        val m = s.quick.filterNot { it.value == e.key && it.key.startsWith(k.substringBefore(':')) } + (k to e.key)
        vm.set { it[K.quick] = encodeMap(m) }; onDismiss()
    }
}

// ---------------- App-Shortcuts ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutsScreen(vm: MainVm, s: Settings) {
    val all by vm.shortcuts.collectAsState()
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.shortcuts_pick)) }, navigationIcon = {
            IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { Text(stringResource(R.string.shortcuts_intro), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val list = all
            when {
                list == null -> item { Text(stringResource(R.string.loading), Modifier.padding(24.dp)) }
                list.isEmpty() -> item { Text(stringResource(R.string.shortcuts_none), Modifier.padding(24.dp)) }
                else -> list.groupBy { it.sub }.toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (app, scs) ->
                    item(key = "h|$app") {
                        val allOn = scs.all { it.key in s.shortcutsOn }
                        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Header(app) }
                            TextButton(onClick = {
                                vm.set { p ->
                                    val cur = p[K.shortcutsOn] ?: emptySet()
                                    p[K.shortcutsOn] = if (allOn) cur - scs.map { it.key }.toSet() else cur + scs.map { it.key }
                                }
                            }) { Text(stringResource(if (allOn) R.string.shortcuts_none_of_app else R.string.shortcuts_all_of_app)) }
                        }
                    }
                    items(scs, key = { it.key }) { e ->
                        val on = e.key in s.shortcutsOn
                        ListItem(
                            leadingContent = { EntryIcon(e, "", size = 36, shape = s.iconShape) },
                            headlineContent = { Text(e.name) },
                            trailingContent = { Switch(checked = on, onCheckedChange = null) },
                            modifier = Modifier.clickable(role = Role.Switch) { vm.set { it.toggle(K.shortcutsOn, e.key) } }.testTag("shortcut_${e.key}"),
                        )
                    }
                }
            }
        }
    }
}
