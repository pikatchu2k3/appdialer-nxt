package de.minipc.appdialer.nxt

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// v0.15: Zeichnungen auf dem Grund des Tastenfelds. Fester Startwert: das Bild ist bei jedem Oeffnen gleich.
// Alles wird je Groesse einmal berechnet (drawWithCache) und beim Tippen nicht neu gezeichnet.

/** Zeichnet [pattern] in [color] ueber den Grund, hinter die Tasten. */
fun Modifier.padPattern(pattern: PadPattern, color: Color): Modifier = drawWithCache {
    val w = size.width; val h = size.height
    val paint: DrawScope.() -> Unit = when (pattern) {
        PadPattern.KEINE -> ({})
        PadPattern.STERNE -> {
            val rnd = Random(7)
            // viele kleine, wenige grosse Sterne; die grossen mit Hof
            val stars = List(150) { Triple(Offset(rnd.nextFloat() * w, rnd.nextFloat() * h), rnd.nextFloat().pow(5), 0.35f + 0.65f * rnd.nextFloat()) }
            ({
                for ((at, big, bright) in stars) {
                    val r = (0.5f + 1.4f * big).dp.toPx()
                    if (big > 0.35f) drawCircle(color.copy(alpha = color.alpha * 0.18f), r * 3.2f, at)
                    drawCircle(color.copy(alpha = color.alpha * bright), r, at)
                }
            })
        }
        PadPattern.RASTER -> {
            val horizon = h * 0.42f
            val sun = w * 0.24f
            val glow = Brush.verticalGradient(listOf(Color(0xFFFFD166), color.copy(alpha = 1f)), horizon - sun, horizon)
            ({
                // Sonne ueber dem Horizont, darunter das Gitter in Fluchtperspektive
                clipRect(bottom = horizon) { drawCircle(glow, sun, Offset(w / 2, horizon), alpha = color.alpha) }
                val line = 1.dp.toPx()
                for (i in 0..9) {
                    val y = horizon + (h - horizon) * (i / 9f).pow(2)
                    drawLine(color, Offset(0f, y), Offset(w, y), line)
                }
                for (i in -10..10) drawLine(color, Offset(w / 2 + i * w * 0.05f, horizon), Offset(w / 2 + i * w * 0.22f, h), line)
            })
        }
        PadPattern.WELLEN -> {
            val waves = List(5) { i ->
                val y0 = h * (0.18f + 0.18f * i); val amp = h * 0.035f; val len = w * (0.55f + 0.08f * i)
                Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (x <= w + 8f) { lineTo(x, y0 + amp * sin(2 * PI * x / len + i * 1.3).toFloat()); x += 8f }
                    lineTo(w, h); close()
                }
            }
            ({
                for (p in waves) {
                    drawPath(p, color.copy(alpha = color.alpha * 0.28f))
                    drawPath(p, color.copy(alpha = color.alpha * 0.8f), style = Stroke(1.dp.toPx()))
                }
            })
        }
        PadPattern.BLUETEN -> {
            val rnd = Random(21)
            val petal = Path().apply {
                // Bluetenblatt mit Kerbe, Spitze im Ursprung, Laenge 1
                moveTo(0f, 0f)
                cubicTo(-0.55f, -0.35f, -0.45f, -1f, -0.12f, -1f)
                lineTo(0f, -0.86f); lineTo(0.12f, -1f)
                cubicTo(0.45f, -1f, 0.55f, -0.35f, 0f, 0f)
                close()
            }
            class Item(val at: Offset, val r: Float, val turn: Float, val whole: Boolean)
            // gleichmaessig verstreut: je Rasterfeld eine Bluete oder ein einzelnes Blatt
            val items = List(5 * 6) { i ->
                Item(Offset((i % 5 + rnd.nextFloat()) * w / 5, (i / 5 + rnd.nextFloat()) * h / 6),
                    (9f + 8f * rnd.nextFloat()).dp.toPx(), rnd.nextFloat() * 360f, rnd.nextFloat() < 0.55f)
            }
            ({
                for (b in items) translate(b.at.x, b.at.y) {
                    for (k in 0 until if (b.whole) 5 else 1) rotate(b.turn + k * 72f, Offset.Zero) {
                        scaleAt(b.r) { drawPath(petal, color) }
                    }
                    if (b.whole) drawCircle(Color.White.copy(alpha = color.alpha), b.r * 0.16f, Offset.Zero)
                }
            })
        }
    }
    onDrawBehind { clipRect { paint() } }
}

private inline fun DrawScope.scaleAt(f: Float, crossinline block: DrawScope.() -> Unit) =
    drawContext.canvas.run { save(); scale(f, f); block(); restore() }
