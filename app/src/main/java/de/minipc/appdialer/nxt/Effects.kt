package de.minipc.appdialer.nxt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Reine Logik ohne Android (EffectsTest): Popups und Effekte beim Antippen von Tasten und App-Symbolen.
// Vorbild ist der Tasteneffekt der FUTO-Tastatur (gleiche Effekte, gleiches Verhalten), hier fuer Compose.

/** Effekt beim Antippen einer Taste oder eines App-Symbols. Gespeichert wird der Name - nicht umbenennen. */
enum class PressEffect { KEINE, FEUERWERK, KONFETTI, HERZEN, STERNE, BLASEN, SCHNEE, WELLE, ZUFALL }

/** Wie das vergroesserte App-Symbol ueber der Kachel erscheint. AUS = kein Symbol-Popup. */
enum class IconPop { AUS, ZOOM, HUEPFEN, WACKELN, DREHEN }

/** Form eines Teilchens; jede Form hat ihre eigene Zeichenroutine. */
enum class Shape { FUNKE, KONFETTI, HERZ, STERN, BLASE, FLOCKE, RING }

/** Obergrenze, damit schnelles Tippen nie die Bildrate frisst. Aelteste Teilchen fallen zuerst weg. */
const val MAX_PARTICLES = 400

/** Hoechstwerte der Schieberegler (Prozent). Ganz durchsichtig waere unbenutzbar. */
const val MAX_POPUP_TRANSPARENCY = 90
const val MAX_CARD_TRANSPARENCY = 80

/** v0.14: Radius der Fenster-Unschaerfe bei 100 % (dp). */
const val MAX_BLUR_DP = 40

/** Goldener Winkel: aufeinanderfolgende Farbtoene liegen immer gut verteilt. */
const val GOLDEN_ANGLE = 137.508f

fun nextHue(hue: Float) = (hue + GOLDEN_ANGLE) % 360f

/** Transparenz in Prozent -> Deckkraft 0..1, geklemmt auf den erlaubten Bereich. */
fun opacityOf(transparencyPercent: Int, max: Int) = 1f - transparencyPercent.coerceIn(0, max) / 100f

/** HSV -> ARGB (opak), ohne android.graphics.Color, damit es im Unit-Test laeuft. */
fun hsv(hue: Float, saturation: Float, value: Float): Long {
    val h = ((hue % 360f) + 360f) % 360f / 60f
    val s = saturation.coerceIn(0f, 1f); val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1 - abs(h % 2 - 1))
    val (r, g, b) = when (h.toInt()) {
        0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    val m = v - c
    fun ch(f: Float) = ((f + m) * 255).roundToInt().coerceIn(0, 255).toLong()
    return 0xFF000000 or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

/** Ein Teilchen. Koordinaten in px, Geschwindigkeit in px/ms, Zeiten in ms. */
class Particle(
    val shape: Shape,
    var x: Float, var y: Float,
    val color: Long,
    val size: Float,
    val life: Long,
    var vx: Float = 0f, var vy: Float = 0f,
    val gravity: Float = 0f,            // px/ms²
    val drag: Float = 1f,               // Geschwindigkeitsfaktor je ms
    var rotation: Float = 0f, val rotationSpeed: Float = 0f,   // Grad, Grad/ms
    var wobble: Float = 0f, val wobbleSpeed: Float = 0f,       // seitliches Schaukeln
    var age: Long = 0,                  // < 0: startet erst spaeter (zweiter Ring der Welle)
    var prevX: Float = x, var prevY: Float = y,
) {
    val progress get() = (age.toFloat() / life).coerceIn(0f, 1f)
    val alive get() = age < life
    val started get() = age >= 0

    /** Einen Zeitschritt weiter; liefert false, sobald das Teilchen verschwunden ist. */
    fun step(dtMs: Float): Boolean {
        val wasStarted = started
        age += dtMs.toLong()
        if (!started) return true
        if (!wasStarted) return alive   // gerade erst gestartet: an der Startposition zeichnen
        prevX = x; prevY = y
        if (drag != 1f) { val d = drag.pow(dtMs); vx *= d; vy *= d }
        vy += gravity * dtMs
        x += vx * dtMs; y += vy * dtMs
        rotation += rotationSpeed * dtMs
        wobble += wobbleSpeed * dtMs
        return alive
    }
}

/** ZUFALL wird bei jedem Antippen zu einem echten Effekt aufgeloest; KEINE bleibt KEINE. */
fun resolve(effect: PressEffect, rnd: Random): PressEffect =
    if (effect != PressEffect.ZUFALL) effect
    else PressEffect.entries.filter { it != PressEffect.KEINE && it != PressEffect.ZUFALL }.random(rnd)

private fun Random.f(min: Float, max: Float) = min + nextFloat() * (max - min)

/**
 * Teilchen eines Effekts an Position ([x], [y]) in px. [hue] = Grundfarbton 0..360, [d] = Bildschirmdichte.
 * Liefert eine neue Liste; Begrenzung auf [MAX_PARTICLES] macht der Aufrufer ([addCapped]).
 */
fun spawn(effect: PressEffect, x: Float, y: Float, hue: Float, d: Float, rnd: Random = Random.Default): List<Particle> =
    when (resolve(effect, rnd)) {
        PressEffect.KEINE, PressEffect.ZUFALL -> emptyList()
        PressEffect.FEUERWERK -> List(28) { i ->
            val a = 2 * PI * i / 28 + rnd.f(-0.2f, 0.2f)
            val sp = rnd.f(0.12f, 0.34f) * d
            val c = if (rnd.nextFloat() < 0.15f) (if (rnd.nextBoolean()) 0xFFFFFFFF else 0xFFFFE678)
                else hsv(hue + rnd.f(-60f, 60f), rnd.f(0.75f, 1f), 1f)
            Particle(Shape.FUNKE, x, y, c, rnd.f(1.5f, 3.3f) * d, (750 * rnd.f(0.6f, 1.1f)).toLong(),
                vx = cos(a).toFloat() * sp, vy = sin(a).toFloat() * sp - 0.08f * d, gravity = 0.0006f * d, drag = 0.996f)
        }
        PressEffect.KONFETTI -> List(22) {
            val a = -PI / 2 + rnd.f(-1.1f, 1.1f)
            val sp = rnd.f(0.2f, 0.42f) * d
            Particle(Shape.KONFETTI, x, y, hsv(rnd.f(0f, 360f), rnd.f(0.7f, 0.95f), 1f), rnd.f(3f, 5f) * d,
                rnd.f(900f, 1300f).toLong(), vx = cos(a).toFloat() * sp, vy = sin(a).toFloat() * sp,
                gravity = 0.0011f * d, drag = 0.994f, rotation = rnd.f(0f, 360f), rotationSpeed = rnd.f(-0.6f, 0.6f),
                wobble = rnd.f(0f, 6.28f), wobbleSpeed = rnd.f(0.01f, 0.025f))
        }
        PressEffect.HERZEN -> List(4 + rnd.nextInt(3)) {
            Particle(Shape.HERZ, x + rnd.f(-12f, 12f) * d, y, hsv(rnd.f(330f, 375f), rnd.f(0.55f, 0.9f), 1f),
                rnd.f(5f, 9f) * d, rnd.f(1000f, 1400f).toLong(), vx = rnd.f(-0.03f, 0.03f) * d, vy = -rnd.f(0.06f, 0.11f) * d,
                rotation = rnd.f(-15f, 15f), wobble = rnd.f(0f, 6.28f), wobbleSpeed = rnd.f(0.006f, 0.012f))
        }
        PressEffect.STERNE -> List(9) { i ->
            val a = 2 * PI * i / 9 + rnd.f(-0.3f, 0.3f)
            val sp = rnd.f(0.07f, 0.16f) * d
            val c = if (rnd.nextFloat() < 0.6f) hsv(rnd.f(42f, 55f), rnd.f(0.5f, 0.9f), 1f) else hsv(hue + rnd.f(-30f, 30f), 0.6f, 1f)
            Particle(Shape.STERN, x, y, c, rnd.f(4f, 7f) * d, rnd.f(700f, 1000f).toLong(),
                vx = cos(a).toFloat() * sp, vy = sin(a).toFloat() * sp, drag = 0.995f,
                rotation = rnd.f(0f, 72f), rotationSpeed = rnd.f(-0.4f, 0.4f))
        }
        PressEffect.BLASEN -> List(5 + rnd.nextInt(3)) {
            Particle(Shape.BLASE, x + rnd.f(-14f, 14f) * d, y, hsv(hue + rnd.f(-80f, 80f), rnd.f(0.25f, 0.5f), 1f),
                rnd.f(4f, 9f) * d, rnd.f(1100f, 1600f).toLong(), vx = rnd.f(-0.02f, 0.02f) * d, vy = -rnd.f(0.04f, 0.09f) * d,
                wobble = rnd.f(0f, 6.28f), wobbleSpeed = rnd.f(0.005f, 0.01f))
        }
        PressEffect.SCHNEE -> List(10) {
            Particle(Shape.FLOCKE, x + rnd.f(-22f, 22f) * d, y + rnd.f(-14f, 4f) * d,
                if (rnd.nextFloat() < 0.7f) 0xFFFFFFFF else 0xFFBEE1FF, rnd.f(2.5f, 5f) * d, rnd.f(1300f, 1900f).toLong(),
                vx = rnd.f(-0.015f, 0.015f) * d, vy = rnd.f(0.025f, 0.06f) * d, rotation = rnd.f(0f, 60f),
                rotationSpeed = rnd.f(-0.08f, 0.08f), wobble = rnd.f(0f, 6.28f), wobbleSpeed = rnd.f(0.004f, 0.009f))
        }
        // Zwei Ringe; der zweite startet 120 ms spaeter (negatives Alter)
        PressEffect.WELLE -> List(2) { i ->
            Particle(Shape.RING, x, y, hsv(hue + i * 40f, 0.8f, 1f), rnd.f(34f, 44f) * d, 600, age = -120L * i)
        }
    }

/** Neue Teilchen anhaengen; wird es zu viel, fallen die aeltesten weg. */
fun MutableList<Particle>.addCapped(new: List<Particle>, max: Int = MAX_PARTICLES) {
    addAll(new.takeLast(max))
    if (size > max) subList(0, size - max).clear()
}

/** Alle Teilchen einen Schritt weiter, verschwundene entfernen. Grosse Spruenge (Hintergrund) auf 50 ms begrenzt. */
fun MutableList<Particle>.stepAll(dtMs: Float) {
    val dt = dtMs.coerceIn(0f, 50f)
    removeAll { !it.step(dt) }
}

// ---------------- Symbol-Popup ----------------

/**
 * Verlauf des Symbol-Popups (0..1 seit dem Antippen, Dauer [POP_MS]) -> Skalierung, Versatz nach oben (Anteil der
 * Symbolgroesse) und Drehung in Grad. Am Ende stehen alle Stile auf derselben Ruhelage.
 */
const val POP_MS = 320L

data class PopPose(val scale: Float, val lift: Float, val rotation: Float)

fun popPose(style: IconPop, t: Float): PopPose {
    val p = t.coerceIn(0f, 1f)
    // Ueberschwingen am Ende (easeOutBack): springt ueber das Ziel hinaus und federt zurueck
    val c = 1.70158f
    val back = 1 + (c + 1) * (p - 1).pow(3) + c * (p - 1).pow(2)
    return when (style) {
        IconPop.AUS -> PopPose(1f, 0f, 0f)
        IconPop.ZOOM -> PopPose(0.4f + 0.6f * back, 0.15f * back, 0f)
        IconPop.HUEPFEN -> PopPose(1f, 0.15f + 0.35f * abs(sin(p * PI * 2).toFloat()) * (1 - p), 0f)
        IconPop.WACKELN -> PopPose(0.6f + 0.4f * back, 0.15f * back, 14f * sin(p * PI * 4).toFloat() * (1 - p))
        IconPop.DREHEN -> PopPose(0.3f + 0.7f * back, 0.15f * back, -360f * (1 - p).pow(2))
    }
}
