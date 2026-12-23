package de.minipc.appdialer.nxt

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Bildschirmfuellende Ebene UEBER der App: Tasten-Popups, Symbol-Popups und Teilcheneffekte.
// Sie nimmt keine Beruehrungen an (kein pointerInput) - alles darunter bleibt bedienbar.

/** Popup ueber einer Taste. Farben ARGB; [alpha] = Deckkraft aus der Transparenz-Einstellung. */
class KeyPopup(val id: Long, val label: String, val anchor: Rect, val fill: Long, val text: Long, val border: Long, val alpha: Float)

/** Vergroessertes App-Symbol ueber der Kachel. */
class IconPopup(val id: Long, val bmp: ImageBitmap?, val letter: String, val anchor: Rect, val style: IconPop,
                val tint: Long, val alpha: Float) {
    var released by mutableStateOf(false)
}

class FxHost {
    internal val particles = ArrayList<Particle>()
    internal var frame by mutableLongStateOf(0L)
    internal var running by mutableStateOf(false)
    internal var origin = Offset.Zero
    var keyPopup by mutableStateOf<KeyPopup?>(null)
    var iconPopup by mutableStateOf<IconPopup?>(null)
    private var hue = Random.nextFloat() * 360f
    private var ids = 0L

    /** Neuer Farbton je Antippen (goldener Winkel). */
    fun nextHue(): Float { hue = nextHue(hue); return hue }
    fun newId() = ++ids

    /** Effekt an einer Stelle in Root-Koordinaten. */
    fun burst(effect: PressEffect, at: Offset, density: Float, hue: Float) {
        if (effect == PressEffect.KEINE) return
        particles.addCapped(spawn(effect, at.x - origin.x, at.y - origin.y, hue, density))
        running = true
        frame++
    }

    fun hideKey(id: Long) { if (keyPopup?.id == id) keyPopup = null }
    fun releaseIcon(id: Long) { iconPopup?.takeIf { it.id == id }?.released = true }
}

val LocalFx = staticCompositionLocalOf<FxHost?> { null }

/** Legt die Effekt-Ebene ueber [content]. */
@Composable
fun FxLayer(content: @Composable () -> Unit) {
    val host = remember { FxHost() }
    CompositionLocalProvider(LocalFx provides host) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { host.origin = it.positionInRoot() }) {
            content()
            host.keyPopup?.let { KeyPopupView(it) }
            host.iconPopup?.let { IconPopupView(host, it) }
            ParticleCanvas(host)
        }
    }
}

@Composable
private fun ParticleCanvas(host: FxHost) {
    LaunchedEffect(host.running) {
        if (!host.running) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (host.particles.isNotEmpty()) {
            withFrameMillis { now ->
                host.particles.stepAll((now - last).toFloat())
                last = now
                host.frame++
            }
        }
        host.running = false
    }
    val d = LocalDensity.current.density
    val heart = remember { heartPath() }
    val star = remember { starPath() }
    Canvas(Modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") host.frame   // liest den Zaehler -> neu zeichnen je Bild
        for (p in host.particles) if (p.started) drawParticle(p, d, heart, star)
    }
}

private fun heartPath() = Path().apply {
    moveTo(0f, 0.9f)
    cubicTo(-1.4f, -0.1f, -0.9f, -1.3f, 0f, -0.45f)
    cubicTo(0.9f, -1.3f, 1.4f, -0.1f, 0f, 0.9f)
    close()
}

private fun starPath() = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5
        val r = if (i % 2 == 0) 1f else 0.45f
        val x = cos(a).toFloat() * r; val y = sin(a).toFloat() * r
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.drawParticle(p: Particle, d: Float, heart: Path, star: Path) {
    val t = p.progress
    val life = 1f - t
    val c = Color(p.color)
    when (p.shape) {
        Shape.FUNKE -> {
            val a = life * (if (life < 0.35f && Random.nextFloat() < 0.3f) 0.4f else 1f)
            drawLine(c.copy(alpha = a), Offset(p.prevX - p.vx * 18f, p.prevY - p.vy * 18f), Offset(p.x, p.y),
                strokeWidth = p.size * life * 1.2f, cap = StrokeCap.Round)
            drawCircle(c.copy(alpha = a), p.size * (0.4f + 0.6f * life), Offset(p.x, p.y))
        }
        Shape.KONFETTI -> {
            val flip = cos(p.wobble * 3f)
            val w = p.size * max(0.15f, abs(flip)); val h = p.size * 0.55f
            translate(p.x + sin(p.wobble) * 3f * d, p.y) {
                rotate(p.rotation, Offset.Zero) {
                    drawRect(c.copy(alpha = min(1f, life * 2.5f)), Offset(-w / 2, -h / 2), Size(w, h))
                }
            }
        }
        Shape.HERZ -> {
            val s = p.size * (0.4f + 0.6f * min(1f, t * 6f))
            translate(p.x + sin(p.wobble) * 6f * d, p.y) {
                rotate(p.rotation + sin(p.wobble) * 10f, Offset.Zero) {
                    scale(s, s, Offset.Zero) { drawPath(heart, c.copy(alpha = min(1f, life * 1.8f)), style = Fill) }
                }
            }
        }
        Shape.STERN -> {
            val tw = 0.65f + 0.35f * sin(t * 25f + p.rotation)
            val s = p.size * (0.5f + 0.5f * sin(PI * min(1f, t * 1.3f)).toFloat())
            translate(p.x, p.y) {
                rotate(p.rotation, Offset.Zero) {
                    scale(s, s, Offset.Zero) { drawPath(star, c.copy(alpha = (life * tw).coerceIn(0f, 1f))) }
                }
            }
        }
        Shape.BLASE -> {
            val popping = t > 0.88f
            val pp = if (popping) (t - 0.88f) / 0.12f else 0f
            val r = p.size * (1f + pp * 0.6f) * min(1f, 0.3f + t * 5f)
            val center = Offset(p.x + sin(p.wobble) * 5f * d, p.y)
            val a = 0.9f * (if (popping) 1f - pp else 1f)
            drawCircle(c.copy(alpha = a / 5), r, center)
            drawCircle(c.copy(alpha = a), r, center, style = Stroke(1.2f * d))
            drawCircle(Color.White.copy(alpha = a * 0.8f), r * 0.18f, center + Offset(-r * 0.35f, -r * 0.35f))
        }
        Shape.FLOCKE -> {
            val a = min(1f, min(t * 6f, life * 2f))
            translate(p.x + sin(p.wobble) * 8f * d, p.y) {
                for (arm in 0 until 3) rotate(p.rotation + arm * 60f, Offset.Zero) {
                    drawLine(c.copy(alpha = a), Offset(-p.size, 0f), Offset(p.size, 0f), max(1f, p.size * 0.22f), StrokeCap.Round)
                }
            }
        }
        Shape.RING -> {
            val eased = 1f - (1f - t) * (1f - t)
            drawCircle(c.copy(alpha = 0.86f * life), p.size * eased, Offset(p.x, p.y), style = Stroke(max(1f, 4f * d * life)))
        }
    }
}

@Composable
private fun BoxScope.KeyPopupView(k: KeyPopup) {
    val dens = LocalDensity.current
    val fx = LocalFx.current
    val w = max(k.anchor.width, with(dens) { 52.dp.toPx() })
    val h = k.anchor.height * 1.15f
    val x = k.anchor.center.x - w / 2 - (fx?.origin?.x ?: 0f)
    // ueber der Taste; ganz oben am Bildschirm nie abgeschnitten
    val y = max(0f, k.anchor.top - h - with(dens) { 4.dp.toPx() } - (fx?.origin?.y ?: 0f))
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(dens) { w.toDp() }, with(dens) { h.toDp() })
            .graphicsLayer { alpha = k.alpha }
            .shadow(6.dp, shape).clip(shape).background(Color(k.fill))
            .then(if (k.border != 0L) Modifier.border(1.5.dp, Color(k.border), shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(k.label, color = Color(k.text), fontSize = 30.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BoxScope.IconPopupView(host: FxHost, ip: IconPopup) {
    val dens = LocalDensity.current
    val t = remember(ip.id) { Animatable(0f) }
    LaunchedEffect(ip.id) { t.animateTo(1f, tween(POP_MS.toInt(), easing = LinearEasing)) }
    // Steht mindestens bis zum Ende der Animation (+ kurz), sonst bis zum Loslassen
    LaunchedEffect(ip.id, ip.released) {
        if (!ip.released) return@LaunchedEffect
        delay(max(0L, ((1f - t.value) * POP_MS).toLong()) + 140)
        if (host.iconPopup?.id == ip.id) host.iconPopup = null
    }
    val pose = popPose(ip.style, t.value)
    val size = max(ip.anchor.width, ip.anchor.height) * 1.6f
    val pad = with(dens) { 8.dp.toPx() }
    val box = size + 2 * pad
    val x = ip.anchor.center.x - box / 2 - host.origin.x
    val y = max(0f, ip.anchor.top - box * 0.75f - box * pose.lift - host.origin.y)
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(dens) { box.toDp() })
            .graphicsLayer {
                alpha = ip.alpha; scaleX = pose.scale; scaleY = pose.scale; rotationZ = pose.rotation
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .shadow(8.dp, shape).clip(shape).background(Color(ip.tint)),
        contentAlignment = Alignment.Center,
    ) {
        val sd = with(dens) { size.toDp() }
        if (ip.bmp != null) Image(ip.bmp, null, Modifier.size(sd))
        else Text(ip.letter, color = MaterialTheme.colorScheme.onSurface, fontSize = 36.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------- Anbindung an Tasten und Kacheln ----------------

/** Merkt sich die Lage eines Elements in Root-Koordinaten (ohne Recompose). */
class BoundsHolder { var rect: Rect = Rect.Zero }

fun Modifier.trackBounds(h: BoundsHolder) = onGloballyPositioned { h.rect = it.boundsInRoot() }

/**
 * Reagiert auf Druecken/Loslassen von [src]: [onDown] liefert eine Kennung, [onUp] bekommt sie zurueck.
 * Direkt an den Interaktionen statt collectIsPressedAsState, damit auch sehr kurze Taps nie verschluckt werden.
 */
@Composable
fun PressWatcher(src: InteractionSource, onDown: () -> Long?, onUp: (Long) -> Unit) {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    LaunchedEffect(src) {
        var id: Long? = null
        src.interactions.collect {
            when (it) {
                is PressInteraction.Press -> { id?.let(up); id = down() }
                is PressInteraction.Release, is PressInteraction.Cancel -> { id?.let(up); id = null }
            }
        }
    }
}

/** Popup- und Effekt-Einstellungen, einmal je Bildaufbau aus den Settings gelesen. */
class FxStyle(
    val keyPopup: Boolean, val colorful: Boolean, val popupAlpha: Float, val iconPop: IconPop, val effect: PressEffect,
) {
    val any get() = keyPopup || iconPop != IconPop.AUS || effect != PressEffect.KEINE
}

fun Settings.fxStyle() = FxStyle(keyPopup, colorfulPopup, opacityOf(popupTransparency, MAX_POPUP_TRANSPARENCY), iconPop, pressEffect)

/** Taste gedrueckt: Popup (falls an) und Effekt. Liefert die Popup-Kennung fuers Loslassen. */
fun FxHost.keyDown(fx: FxStyle, label: String, rect: Rect, d: KeyDesign, density: Float, showPopup: Boolean): Long? {
    val hue = if (fx.colorful || fx.effect != PressEffect.KEINE) nextHue() else 0f
    var id: Long? = null
    val popup = fx.keyPopup && showPopup && label.isNotEmpty()
    if (popup) {
        val fill = if (fx.colorful) hsv(hue, 0.85f, 0.95f) else d.face()
        val text = if (fx.colorful) readable(0xFFFFFFFF, fill) else d.digit
        id = newId()
        keyPopup = KeyPopup(id, label, rect, fill, text, if (fx.colorful) 0 else d.border, fx.popupAlpha)
    }
    // ueber dem Popup, sonst aus der Taste selbst (wie bei der FUTO-Tastatur)
    val at = if (popup) Offset(rect.center.x, rect.top - rect.height * 0.6f) else rect.center
    burst(fx.effect, at, density, hue)
    return id
}

/** App-Symbol gedrueckt: vergroessertes Symbol (falls an) und Effekt. */
fun FxHost.iconDown(fx: FxStyle, bmp: ImageBitmap?, letter: String, rect: Rect, surface: Long, density: Float): Long? {
    val hue = if (fx.colorful || fx.effect != PressEffect.KEINE) nextHue() else 0f
    var id: Long? = null
    if (fx.iconPop != IconPop.AUS) {
        id = newId()
        val tint = if (fx.colorful) hsv(hue, 0.55f, 0.95f) else surface
        iconPopup = IconPopup(id, bmp, letter, rect, fx.iconPop, tint, fx.popupAlpha)
    }
    val at = if (id != null) Offset(rect.center.x, rect.top - rect.height * 0.9f) else rect.center
    burst(fx.effect, at, density, hue)
    return id
}
