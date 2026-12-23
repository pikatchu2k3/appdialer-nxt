package de.minipc.appdialer.nxt

import kotlin.math.abs

// Reine Logik ohne Android (GesturesTest): Wischgesten auf dem Tastenfeld und Schnellzugriff per Langdruck.

/** Richtung einer Wischgeste. Gespeichert wird der Name - nicht umbenennen. */
enum class SwipeDir { OBEN, UNTEN, LINKS, RECHTS }

/**
 * Wo die Geste beginnen muss (Startpunkt auf dem Tastenfeld). Spalten = Drittel der Breite (beim T9-Feld genau
 * die drei Tastenspalten), Reihen = oberste bzw. unterste Tastenreihe, RAND = aeusserer Streifen ([EDGE_FRACTION]).
 */
enum class SwipeZone { UEBERALL, LINKS, MITTE, RECHTS, OBERE_REIHE, UNTERE_REIHE, RAND }

/** Was die Geste ausloest. APP startet [Gesture.target] (Eintragsschluessel). */
enum class SwipeAction { LOESCHEN, ALLES_LOESCHEN, TASTATUR, EINSTELLUNGEN, SCHLIESSEN, ERSTER_TREFFER, LETZTE_APP, APP }

/** Fuer welches Tastenfeld die Geste gilt. */
enum class PadKind { BEIDE, T9, QWERTY }

data class Gesture(
    val pad: PadKind, val dir: SwipeDir, val zone: SwipeZone, val action: SwipeAction, val target: String = "",
) {
    fun appliesTo(t9: Boolean) = pad == PadKind.BEIDE || (pad == PadKind.T9) == t9
}

/** Mindestweg einer Wischgeste in dp - darunter bleibt es ein normaler Tastendruck. */
const val SWIPE_MIN_DP = 40f

/** Breite des Randstreifens als Anteil der kuerzeren Seite. */
const val EDGE_FRACTION = 0.15f

/**
 * Richtung aus dem Weg (dx, dy) in px, oder null, solange der Weg kuerzer als [threshold] ist oder schraeg verlaeuft
 * (die Hauptachse muss deutlich - 1.5-fach - ueberwiegen, sonst waere ein schraeger Wisch zufaellig).
 */
fun swipeDir(dx: Float, dy: Float, threshold: Float): SwipeDir? {
    val ax = abs(dx); val ay = abs(dy)
    return when {
        maxOf(ax, ay) < threshold -> null
        ax >= ay * 1.5f -> if (dx < 0) SwipeDir.LINKS else SwipeDir.RECHTS
        ay >= ax * 1.5f -> if (dy < 0) SwipeDir.OBEN else SwipeDir.UNTEN
        else -> null
    }
}

/** Liegt der Startpunkt (x, y) im Bereich [zone] eines Tastenfelds w x h mit [rows] Reihen? */
fun inZone(zone: SwipeZone, x: Float, y: Float, w: Float, h: Float, rows: Int): Boolean {
    if (w <= 0f || h <= 0f) return false
    val rowH = h / rows.coerceAtLeast(1)
    val edge = minOf(w, h) * EDGE_FRACTION
    return when (zone) {
        SwipeZone.UEBERALL -> true
        SwipeZone.LINKS -> x < w / 3
        SwipeZone.MITTE -> x >= w / 3 && x < w * 2 / 3
        SwipeZone.RECHTS -> x >= w * 2 / 3
        SwipeZone.OBERE_REIHE -> y < rowH
        SwipeZone.UNTERE_REIHE -> y >= h - rowH
        SwipeZone.RAND -> x < edge || x > w - edge || y < edge || y > h - edge
    }
}

/**
 * Passende Geste fuer einen Wisch: gleiches Tastenfeld, gleiche Richtung, Startpunkt im Bereich. Ein enger Bereich
 * gewinnt vor UEBERALL, damit "links oben -> App A" und "ueberall oben -> Einstellungen" nebeneinander gehen;
 * sonst entscheidet die Reihenfolge der Liste.
 */
fun matchGesture(
    list: List<Gesture>, t9: Boolean, dir: SwipeDir, x: Float, y: Float, w: Float, h: Float, rows: Int,
): Gesture? = list.asSequence()
    .filter { it.appliesTo(t9) && it.dir == dir && inZone(it.zone, x, y, w, h, rows) }
    .sortedBy { if (it.zone == SwipeZone.UEBERALL) 1 else 0 }
    .firstOrNull()

/** Gibt es fuer dieses Tastenfeld ueberhaupt eine Geste? Ohne bleibt das Tastenfeld unveraendert. */
fun hasGestures(list: List<Gesture>, t9: Boolean) = list.any { it.appliesTo(t9) }

/** Vorschlag zum Einfuegen: einfache, gut merkbare Gesten fuer beide Tastenfelder. */
val GESTURE_PRESETS = listOf(
    Gesture(PadKind.BEIDE, SwipeDir.LINKS, SwipeZone.UEBERALL, SwipeAction.LOESCHEN),
    Gesture(PadKind.BEIDE, SwipeDir.RECHTS, SwipeZone.UEBERALL, SwipeAction.TASTATUR),
    Gesture(PadKind.BEIDE, SwipeDir.OBEN, SwipeZone.UEBERALL, SwipeAction.ERSTER_TREFFER),
    Gesture(PadKind.BEIDE, SwipeDir.UNTEN, SwipeZone.UEBERALL, SwipeAction.SCHLIESSEN),
)

// Persistenz: eine Zeile je Geste, Tab-getrennt. Unbekannte Zeilen (aeltere/neuere Version) fallen still weg.
fun encodeGestures(list: List<Gesture>): String =
    list.joinToString("\n") { "${it.pad}\t${it.dir}\t${it.zone}\t${it.action}\t${it.target.replace('\t', ' ').replace('\n', ' ')}" }

fun decodeGestures(s: String?): List<Gesture> =
    s.orEmpty().lineSequence().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size !in 4..5) return@mapNotNull null
        runCatching {
            Gesture(PadKind.valueOf(p[0]), SwipeDir.valueOf(p[1]), SwipeZone.valueOf(p[2]), SwipeAction.valueOf(p[3]), p.getOrElse(4) { "" })
        }.getOrNull()
    }.toList()

// ---------------- Schnellzugriff ----------------

/** Schluessel einer Taste: "t9:5" (Ziffern 1-9) bzw. "qw:a" (Buchstaben). */
fun quickKey(t9: Boolean, c: Char) = if (t9) "t9:$c" else "qw:${c.lowercaseChar()}"

/** Belegbare Tasten. 0 bleibt frei (Langdruck = "+"). */
val QUICK_T9 = ('1'..'9').toList()
val QUICK_QWERTY = ('a'..'z').toList()
