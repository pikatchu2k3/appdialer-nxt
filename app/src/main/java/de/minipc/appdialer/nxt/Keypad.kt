package de.minipc.appdialer.nxt

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

/** Aufgeloestes Aussehen des Tastenfelds: Vorlage (+ Material You bei "System") + Akzent, Tastengroesse, Haptik. */
class PadStyle(val d: KeyDesign, val scale: Float, val haptics: Boolean, val bgAlpha: Float = 1f, val fx: FxStyle? = null)

/** Kurze Pause vor dem App-Start, damit Symbol-Popup und Effekt sichtbar sind. */
const val LAUNCH_DELAY_MS = 180L

private fun Color.argb() = toArgb().toLong() and 0xFFFFFFFFL

/** Die eine Stelle, an der eine Vorlage auf die Tastatur angewendet wird. */
@Composable
fun padStyle(s: Settings, id: String = s.keyDesign, scale: Float = s.keyScale): PadStyle {
    val cs = MaterialTheme.colorScheme
    val base = designFor(id).let {
        if (!it.dynamic) it else it.copy(fill = cs.surfaceVariant.argb(), digit = cs.onSurfaceVariant.argb(),
            letters = cs.onSurfaceVariant.argb(), pressed = cs.secondaryContainer.argb(),
            fnFill = cs.secondaryContainer.argb(), fnInk = cs.onSecondaryContainer.argb())
    }
    return PadStyle(base.withAccent(s.accent), scale, s.haptics,
        bgAlpha = opacityOf(s.cardTransparency, MAX_CARD_TRANSPARENCY), fx = s.fxStyle())
}

/**
 * Tastenform, Fuellung, Rahmen, Trennlinie - gezeichnet innerhalb der unveraenderten Tastenflaeche.
 * [press] 0..1 = wie weit gedrueckt; nur beim Zeichnen gelesen, ein Tastendruck loest also kein Recompose aus.
 */
fun Modifier.keyFace(d: KeyDesign, press: () -> Float = { 0f }) = drawWithCache {
    val bw = d.borderDp.dp.toPx()
    val depth = d.depthDp.dp.toPx()
    val glow = d.glow && bw > 0
    val circle = d.shape == KeyShape.KREIS
    // Tastenkappe: die Flaeche ist um den Sockel niedriger und sinkt beim Druecken darauf ab
    val h = size.height - depth
    // KREIS: auf breiten Tasten ein Kreis, auf schmalen eine Kapsel - ein Kreis waere dort kleiner als sein Buchstabe
    val sz = Size(if (circle) minOf(size.width, h) else size.width, h)
    val at = Offset((size.width - sz.width) / 2, 0f)
    val cr = CornerRadius(if (circle) sz.width / 2 else d.shape.radiusDp.dp.toPx())
    // v0.13: Verlauf (fill -> fill2) und Neon-Leuchten; gedrueckt immer einfarbig
    val fill = if (d.fill2 != 0L) Brush.verticalGradient(listOf(Color(d.fill), Color(d.fill2)), at.y, at.y + sz.height)
        else SolidColor(Color(d.fill))
    val gloss = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)), at.y, at.y + sz.height * 0.55f)
    val pressed = Color(d.pressed); val border = Color(d.border); val edge = Color(d.edge())
    onDrawBehind {
        val p = press()
        if (depth > 0) drawRoundRect(edge, at + Offset(0f, depth), sz, cr)
        translate(top = depth * 0.8f * p) {
            if (p < 1f) {
                drawRoundRect(fill, at, sz, cr)
                if (d.gloss) drawRoundRect(gloss, at, Size(sz.width, sz.height * 0.55f), cr)
            }
            if (p > 0f) drawRoundRect(pressed.copy(alpha = p), at, sz, cr)
            val o = at + Offset(bw / 2, bw / 2); val bs = Size(sz.width - bw, sz.height - bw)
            if (glow) for (i in 1..3) drawRoundRect(border.copy(alpha = (0.16f + 0.14f * p) / i), o, bs, cr, Stroke(bw + i * 3.dp.toPx()))
            if (bw > 0) drawRoundRect(border, o, bs, cr, Stroke(bw))
        }
        if (d.divider != 0L) drawLine(Color(d.divider), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
    }
}

/** Beschriftung mittig auf der Tastenkappe halten; sie sinkt beim Druecken mit. */
private fun Modifier.onKeyFace(d: KeyDesign, press: () -> Float) =
    if (d.depthDp == 0f) this else graphicsLayer { translationY = d.depthDp.dp.toPx() * (0.8f * press() - 0.5f) }

/** Grund des Tastenfelds: Farbe oder Verlauf, darueber die Zeichnung der Vorlage. */
fun Modifier.padBackground(d: KeyDesign, alpha: Float = 1f): Modifier {
    if (d.background == 0L) return this
    fun c(v: Long) = Color(v).let { if (alpha < 1f) it.copy(alpha = it.alpha * alpha) else it }
    val ground = if (d.background2 == 0L) background(c(d.background))
        else background(Brush.verticalGradient(listOf(c(d.background), c(d.background2))))
    return if (d.pattern == PadPattern.KEINE) ground else ground.padPattern(d.pattern, c(d.patternColor))
}

@Composable
fun KeyLabels(label: String, sub: String, p: PadStyle, d: KeyDesign = p.d) {
    // v0.5: Ziffer 22 sp, Buchstaben 15 sp (Original: Buchstaben so gross wie Ziffern; vorher 16/11 sp)
    // digitScale (Klassisch) nur fuer einzelne Ziffern - 'ABC' und die schmalen Buchstabentasten haben den Platz nicht
    val big = 22f * p.scale * (if (label.length > 1) d.letterScale else if (label.firstOrNull()?.isDigit() == true) d.digitScale else 1f)
    val font = when (d.font) { KeyFont.NORMAL -> null; KeyFont.SERIF -> FontFamily.Serif; KeyFont.MONO -> FontFamily.Monospace }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(d.digit), fontSize = big.sp, lineHeight = (big * 1.15f).sp, fontWeight = FontWeight.Medium, fontFamily = font)
        if (sub.isNotEmpty()) Text(sub, color = Color(d.letters), fontSize = (15f * p.scale * d.letterScale).sp,
            lineHeight = (18f * p.scale * d.letterScale).sp, fontFamily = font)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PadKey(
    label: String, modifier: Modifier, p: PadStyle, sub: String = "",
    desc: String = "$label $sub".trim(), onLong: (() -> Unit)? = null,
    popup: Boolean = true, mark: Boolean = false, index: Int = 0, fn: Boolean = false,
    content: (@Composable (KeyDesign) -> Unit)? = null, onClick: () -> Unit,
) {
    val d = remember(p.d, index, fn) { p.d.forKey(index, fn) }
    val view = LocalView.current
    val tap = { if (p.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    val src = remember { MutableInteractionSource() }
    // sofort gedrueckt, weich zurueck; an den Interaktionen statt am Zustand, damit auch ein sehr kurzer Tipp sichtbar ist
    val press = remember { Animatable(0f) }
    LaunchedEffect(src) {
        src.interactions.collectLatest {
            when (it) {
                is PressInteraction.Press -> press.snapTo(1f)
                is PressInteraction.Release, is PressInteraction.Cancel -> press.animateTo(0f, tween(160))
            }
        }
    }
    // v0.13: Tasten-Popup und Effekt
    val fxHost = LocalFx.current
    val bounds = remember { BoundsHolder() }
    val dens = LocalDensity.current.density
    val fx = p.fx
    val keyFx = fxHost != null && fx != null && (fx.keyPopup || fx.effect != PressEffect.KEINE)
    if (fxHost != null && fx != null && keyFx) PressWatcher(src,
        onDown = { fxHost.keyDown(fx, label, bounds.rect, d, dens, popup) }, onUp = fxHost::hideKey)
    // Feste Hoehe (62 dp x Tastengroesse) + 4 dp Rand je Seite: jede Vorlage belegt exakt dieselbe Flaeche.
    // Antippbar ist die ganze Zelle inkl. Fuge (wie im Original keine toten Zwischenraeume).
    Box(
        modifier.semantics(mergeDescendants = true) { contentDescription = desc; role = Role.Button }
            .combinedClickable(src, indication = null, onLongClick = onLong?.let { l -> { tap(); l() } }, onClick = { tap(); onClick() })
            .padding((KEY_GAP_DP / 2).dp).height(keyDp(p.scale).dp).then(if (keyFx) Modifier.trackBounds(bounds) else Modifier).keyFace(d) { press.value },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.onKeyFace(d) { press.value }) { if (content != null) content(d) else KeyLabels(label, sub, p, d) }
        // v0.14: Punkt = Taste hat einen Schnellzugriff (Langdruck)
        if (mark) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).clip(CircleShape).background(Color(d.letters)))
    }
}

/** Eine nicht bedienbare Taste der Vorschau. */
@Composable
private fun RowScope.PreviewKey(p: PadStyle, index: Int, fn: Boolean = false, content: @Composable (KeyDesign) -> Unit) {
    val d = remember(p.d, index, fn) { p.d.forKey(index, fn) }
    Box(Modifier.weight(1f).padding((KEY_GAP_DP / 2).dp).height(keyDp(p.scale).dp).keyFace(d), contentAlignment = Alignment.Center) {
        Box(Modifier.onKeyFace(d) { 0f }) { content(d) }
    }
}

/**
 * Verkleinertes Tastenfeld fuer die Einstellungen (nicht bedienbar): oberste und unterste Reihe,
 * mit [middle] auch die zweite.
 * Verkleinert wird ueber die Dichte, damit Ecken, Rahmen und Tastenkappen im selben Verhaeltnis bleiben wie im Original.
 */
@Composable
fun KeyPreview(p: PadStyle, modifier: Modifier = Modifier, zoom: Float = 0.5f, middle: Boolean = false) {
    val real = LocalDensity.current
    Box(modifier.clearAndSetSemantics { }) {
        // Die Schriftgroesse des Systems bleibt aussen vor, sonst sprengt sie die Miniatur
        CompositionLocalProvider(LocalDensity provides Density(real.density * zoom, 1f)) {
            // "System" hat keinen eigenen Grund und liegt wie in der App auf der Kartenfarbe
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)
                .padBackground(p.d).padding((KEY_GAP_DP / 2).dp)) {
                T9_KEYS.chunked(3).take(if (middle) 2 else 1).forEachIndexed { r, row ->
                    Row { row.forEachIndexed { c, (n, l) -> PreviewKey(p, r * 3 + c) { KeyLabels(n, l, p, it) } } }
                }
                Row {
                    PreviewKey(p, 9, fn = true) { KeyLabels("ABC", "", p, it) }
                    PreviewKey(p, 10) { KeyLabels("0", "+", p, it) }
                    PreviewKey(p, 11, fn = true) { KeyIcon(R.drawable.ic_backspace, p, it) }
                }
            }
        }
    }
}

private val T9_KEYS = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL",
    "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ")

@Composable
fun T9Pad(vm: MainVm, s: Settings, scale: Float = s.keyScale, onSettings: (() -> Unit)? = null, onGesture: ((Gesture) -> Unit)? = null) {
    val p = padStyle(s, scale = scale)
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padGestures(if (onGesture != null) s.gestures else emptyList(), true, 4) { onGesture?.invoke(it) }
        .padBackground(p.d, p.bgAlpha).padding((KEY_GAP_DP / 2).dp).testTag("tastatur_t9")) {
        T9_KEYS.chunked(3).forEachIndexed { r, row ->
            Row {
                row.forEachIndexed { c, (d, l) ->
                    // Taste 1 ist eine normale Ziffer; Eingabe loeschen = Langdruck auf die Loeschtaste
                    // v0.14: Langdruck = Schnellzugriff, nur wenn die Taste belegt ist
                    val qk = quickKey(true, d[0])
                    val q = qk in s.quick
                    PadKey(d, Modifier.weight(1f).testTag("taste_$d"), p, sub = l, mark = q, index = r * 3 + c,
                        onLong = if (q) ({ vm.quick(ctx, qk) }) else null) { vm.type(d[0]) }
                }
            }
        }
        Row {
            PadKey("ABC", Modifier.weight(1f), p, desc = stringResource(R.string.cd_switch_to_qwerty),
                onLong = onSettings, popup = false, fn = true) {
                vm.clear(); vm.set { it[K.t9] = false }
            }
            PadKey("0", Modifier.weight(1f).testTag("taste_0"), p, sub = "+", index = 10, onLong = { vm.type('+') }) { vm.type('0') }
            BackKey(vm, p, Modifier.weight(1f))
        }
    }
}

@Composable
fun BackKey(vm: MainVm, p: PadStyle, modifier: Modifier) =
    PadKey("", modifier, p, desc = stringResource(R.string.cd_delete_key), onLong = vm::clear, popup = false, fn = true,
        content = { KeyIcon(R.drawable.ic_backspace, p, it) },
        onClick = vm::backspace)

@Composable
fun KeyIcon(res: Int, p: PadStyle, d: KeyDesign) =
    Icon(painterResource(res), null, Modifier.size((28f * p.scale).dp), tint = Color(d.digit))

@Composable
fun Qwerty(vm: MainVm, s: Settings, scale: Float = s.keyScale, onSettings: (() -> Unit)? = null, onGesture: ((Gesture) -> Unit)? = null) {
    val p = padStyle(s, scale = scale)
    val ctx = LocalContext.current
    // [index] laeuft schraeg ueber das Feld (Spalte + Reihe): bunte Vorlagen ergeben so einen durchgehenden Verlauf
    @Composable fun RowScope.Letter(c: Char, index: Int) {
        val qk = quickKey(false, c)
        val q = qk in s.quick
        PadKey(c.uppercase(), Modifier.weight(1f), p, mark = q, index = index, onLong = if (q) ({ vm.quick(ctx, qk) }) else null) { vm.type(c) }
    }
    Column(Modifier.fillMaxWidth().padGestures(if (onGesture != null) s.gestures else emptyList(), false, 3) { onGesture?.invoke(it) }
        .padBackground(p.d, p.bgAlpha).padding((KEY_GAP_DP / 2).dp).testTag("tastatur_qwerty")) {
        listOf(if (s.qwertz) "qwertzuiop" else "qwertyuiop", "asdfghjkl").forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                if (row.length < 10) Spacer(Modifier.weight(0.5f))
                row.forEachIndexed { i, c -> Letter(c, r + i) }
                if (row.length < 10) Spacer(Modifier.weight(0.5f))
            }
        }
        Row {
            PadKey("123", Modifier.weight(1.5f), p, desc = stringResource(R.string.cd_switch_to_t9),
                onLong = onSettings, popup = false, fn = true) {
                vm.clear(); vm.set { it[K.t9] = true }
            }
            (if (s.qwertz) "yxcvbnm" else "zxcvbnm").forEachIndexed { i, c -> Letter(c, 3 + i) }
            BackKey(vm, p, Modifier.weight(1.5f))
        }
    }
}

