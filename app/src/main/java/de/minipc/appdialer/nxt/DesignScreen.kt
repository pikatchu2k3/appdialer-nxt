package de.minipc.appdialer.nxt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// v0.15: Galerie der Tastatur-Themen. Jede Karte zeigt das echte Tastenfeld verkleinert; Antippen uebernimmt sofort.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignScreen(vm: MainVm, s: Settings) {
    val shown = KEY_DESIGNS.filter { d -> vm.designFilter == null || d.isLight().let { it == null || it == vm.designFilter } }
    // Zurueck aus der Vorschau an derselben Stelle weiter; sonst beim gewaehlten Thema beginnen (Eintrag 0 = Filterzeile)
    val grid = remember {
        val at = vm.previewScroll ?: ((shown.indexOfFirst { it.id == s.keyDesign } + 1).let { if (it <= 2) 0 else it } to 0)
        vm.previewScroll = null
        LazyGridState(at.first, at.second)
    }
    Scaffold(floatingActionButton = {
        ExtendedFloatingActionButton(
            onClick = { vm.startPreview(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset) },
            icon = { Icon(Icons.Filled.PlayArrow, null) },
            text = { Text(stringResource(R.string.preview)) },
            modifier = Modifier.testTag("vorschau"),
        )
    }, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.key_design)) }, navigationIcon = {
            IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
        })
    }) { pad ->
        // unten Platz lassen, damit die Vorschau-Taste die letzte Reihe nicht verdeckt
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.padding(pad).fillMaxSize().selectableGroup().testTag("themen"), grid,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((value, label) in listOf(null to R.string.design_filter_all, false to R.string.design_dark, true to R.string.design_light))
                        FilterChip(selected = vm.designFilter == value, onClick = { vm.designFilter = value }, label = { Text(stringResource(label)) })
                }
            }
            items(shown, key = { it.id }) { d ->
                DesignCard(d, padStyle(s, d.id, 1f), d.id == s.keyDesign) { vm.set { it[K.keyDesign] = d.id } }
            }
        }
    }
}

@Composable
private fun DesignCard(d: KeyDesign, p: PadStyle, selected: Boolean, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.clip(shape).background(cs.surfaceVariant.copy(alpha = 0.45f))
        .border(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outline.copy(alpha = 0.3f), shape)
        .selectable(selected, role = Role.RadioButton, onClick = onPick).padding(8.dp).testTag("thema_${d.id}")) {
        KeyPreview(p, Modifier.fillMaxWidth(), zoom = 0.42f, middle = true)
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(designLabel(d), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            if (selected) Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), tint = cs.primary)
        }
    }
}
