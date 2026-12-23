package de.minipc.appdialer.nxt

import kotlin.math.pow
import kotlin.math.roundToInt

// Reine Logik ohne Android (OverlayTest): Lage der Overlay-Karte und Tastenfeld-Vorlagen.

// ---------------- Fenster-Geometrie ----------------

/** Einstellung "Position": Unten/Mitte/Oben rasten ein, FREI = zuletzt gezogener Anteil. */
enum class Anchor { UNTEN, MITTE, OBEN, FREI }

/** Erlaubter Bereich der Kartenoberkante (px): unter der Statusleiste, Karte endet ueber der Navigationsleiste, je [edge] Rand. */
fun topRange(screenH: Int, cardH: Int, topInset: Int, bottomInset: Int, edge: Int): IntRange {
    val lo = topInset + edge
    return lo..maxOf(lo, screenH - bottomInset - edge - cardH)
}

/**
 * Oberkante der Karte in px, immer im sicheren Bereich (Clamping). UNTEN haelt [bottomGap] Abstand zur
 * Navigationsleiste, FREI nutzt den gespeicherten Anteil (0 = ganz oben, 1 = ganz unten).
 * Ist die Karte hoeher als der Bereich, liegt sie oben an (nie negativ).
 */
fun cardTop(
    screenH: Int, cardH: Int, anchor: Anchor, fraction: Float,
    topInset: Int, bottomInset: Int, edge: Int, bottomGap: Int,
): Int {
    val r = topRange(screenH, cardH, topInset, bottomInset, edge)
    val f = if (fraction.isNaN()) 1f else fraction.coerceIn(0f, 1f)
    return when (anchor) {
        Anchor.OBEN -> r.first
        Anchor.MITTE -> (r.first + r.last) / 2
        Anchor.UNTEN -> (screenH - bottomInset - bottomGap - cardH).coerceIn(r)
        Anchor.FREI -> r.first + ((r.last - r.first) * f).roundToInt()
    }
}

/** Gezogene Oberkante -> zu speichernder Anteil 0..1. */
fun fractionOf(top: Int, r: IntRange): Float =
    if (r.last <= r.first) 0f else ((top - r.first).toFloat() / (r.last - r.first)).coerceIn(0f, 1f)

/** Breiten-Anteil der Karte, begrenzt auf 0.5..1.0. */
fun clampWidth(f: Float) = if (f.isNaN()) 0.95f else f.coerceIn(0.5f, 1f)

// ---------------- Feste Kartenhoehe (v0.4) ----------------

const val ROW_DP = 50          // Listenzeile
const val TILE_H_DP = 88       // Kachelhoehe: Symbol 52 + Name; kompakt, damit das Symbol nicht oben klebt (v0.4.3)
const val TILE_GAP_DP = 8
const val TILE_PEEK_DP = 20    // sichtbarer Anschnitt der naechsten Kachel
const val TILE_MIN_DP = 78f
const val TILE_MAX_DP = 92f

/**
 * Hoehe des Inhaltsbereichs (dp) fuer GENAU EINE Reihe.
 *
 * Nutzerwunsch (v0.6): Beim Oeffnen die zuletzt genutzten Apps, beim Tippen die Vorschlaege –
 * aber immer nur EINE Zeile. Vorher belegte der Bereich fest [rows] Zeilen (Standard 4 = 200 dp):
 * leer sassen die Kacheln unten und darueber blieb Leerraum, beim Tippen standen die Vorschlaege
 * oben und darunter blieb Leerraum. Jetzt ist der Bereich genau so hoch wie eine Kachelreihe
 * bzw. eine Listenzeile – die Karte wird kompakt und der Inhalt wandert beim Tippen nach oben.
 */
fun listHeightDp(rows: Int, typing: Boolean): Int =
    if (typing) oneLineHeightDp() else oneLineHeightDp()

/** Hoehe des EINZEILIGEN Inhaltsbereichs (dp): Kachelreihe bzw. (Kontakt-)Listenzeile. */
fun oneLineHeightDp(tileScale: Float = 1f): Int = tileHDp(tileScale).coerceAtLeast(ROW_DP)

/** v0.14: Kachelgroesse. Gespeichert wird der Name. */
enum class TileSize(val scale: Float) { KLEIN(0.85f), NORMAL(1f), GROSS(1.15f) }

/** v0.14: Form der App-Symbole. ORIGINAL = wie geliefert (randlos, bisheriges Verhalten). */
enum class IconShape { ORIGINAL, KREIS, ABGERUNDET, QUADRAT, TROPFEN }

/** Kachelhoehe (dp) je Kachelgroesse. */
fun tileHDp(scale: Float = 1f): Int = (TILE_H_DP * scale).roundToInt()

/** Symbolgroesse in der Kachel (dp) je Kachelgroesse. */
fun tileIconDp(scale: Float = 1f): Int = (52 * scale).roundToInt()

/**
 * Wird die Abschnitts-Ueberschrift ("Zuletzt verwendet") angezeigt?
 *
 * v0.6.1: Nur bei mehreren sichtbaren Zeilen. Die Ueberschrift ist rund 24 dp hoch und passt bei
 * einer einzigen Zeile nicht mehr in den Bereich hinein - Ueberschrift (24) + Kachelreihe (88) = 112 dp
 * bei nur 88 dp Bereich. Gemessen (Emulator): die App-Namen wurden dadurch auf 2 px zusammengedrueckt
 * (Textknoten y 1510..1512 statt ~40 px hoch), weil der Beschnitt genau die Textzeile unter dem
 * Symbol trifft.
 *
 * Bei einer Zeile ist die Beschriftung ohnehin entbehrlich: direkt unter der Suchzeile stehen die
 * zuletzt genutzten Apps. Bei mehreren Zeilen unterscheidet sie die Abschnitte.
 */
fun showSectionHeader(visibleLines: Int): Boolean = visibleLines > 1

/**
 * Unterkante der Karte (px) = Lage der Tastatur. Einmal je Sitzung aus der Eingabehoehe [inputH] berechnet: die
 * Position (Anker/Anteil) gilt fuer die Karte beim Tippen; leer ist sie niedriger und waechst beim ersten Zeichen
 * nach oben. Die Unterkante haengt nie von der Trefferzahl ab.
 */
fun sessionBottom(
    screenH: Int, inputH: Int, anchor: Anchor, fraction: Float,
    topInset: Int, bottomInset: Int, edge: Int, bottomGap: Int,
): Int = cardTop(screenH, inputH, anchor, fraction, topInset, bottomInset, edge, bottomGap) + inputH

/** Erlaubter Bereich der Unterkante beim Ziehen: die Karte in Eingabehoehe bleibt im sicheren Bereich. */
fun bottomRange(screenH: Int, inputH: Int, topInset: Int, bottomInset: Int, edge: Int): IntRange =
    topRange(screenH, inputH, topInset, bottomInset, edge).let { (it.first + inputH)..(it.last + inputH) }

// ---------------- Kartenaufteilung (v0.5, Vergleich mit der Original-App) ----------------

const val GRIP_DP = 36         // Kopfzeile: Ziehgriff, beim Tippen die Eingabe (keine Suchzeile mehr)
const val GAP_DP = 8           // einheitlicher Abstand Suchzeile / Treffer / Tastenfeld / Kartenrand
const val KEY_DP = 62          // Tastenfuellung bei "Normal" (vorher 44)
const val KEY_GAP_DP = 8       // Fuge zwischen Tasten (vorher 4); gehoert zur Touch-Flaeche, keine tote Zone
const val MIN_LIST_DP = 96     // eine Kachelreihe; erst darunter werden die Tasten kleiner
const val MIN_KEY_SCALE = 0.6f // Untergrenze fuer winzige Fenster

/** Tastenfuellung (dp) je Tastengroesse. */
fun keyDp(scale: Float) = KEY_DP * scale

/** Raster einer Tastenreihe (dp): Fuellung + Fuge = antippbare Zelle. Normal = 70 dp wie die Original-App. */
fun keyRowDp(scale: Float) = keyDp(scale) + KEY_GAP_DP

/** Hoehe des Tastenfelds (dp): [rows] Reihen plus Aussenrand, sodass jede Taste 8 dp Abstand zum Kartenrand hat. */
fun padDp(scale: Float, rows: Int = 4) = rows * keyRowDp(scale) + KEY_GAP_DP

/** Kopf der Karte (dp): Kopfzeile, Abstand zum Trefferbereich. */
const val HEAD_DP = GRIP_DP + GAP_DP

/** Aufteilung der Overlay-Karte in dp. [keyScale] kann kleiner als gewuenscht sein (nur auf sehr kleinen Fenstern). */
data class CardDims(val keyScale: Float, val listDp: Float, val padDp: Float) {
    val cardDp get() = HEAD_DP + listDp + padDp
}

/**
 * Regel fuer knappe Fenster: Die Karte bleibt <= [maxDp] und der Inhaltsbereich hoechstens [listWantDp].
 *
 * v0.6: [listWantDp] ist eine OBERgrenze (eine Zeile), fruher ein Mindestwert. Vorher galt
 * `d.listDp >= MIN_LIST_DP` (96 dp) - mit einer gewuenschten Zeile von 88 dp haette das die Karte
 * wieder auf Minimum aufgeblaeht. Wird es eng, schrumpft zuerst der Inhaltsbereich, dann die Tasten
 * (nie unter [MIN_KEY_SCALE]).
 */
fun cardDims(maxDp: Float, scale: Float, listWantDp: Int, padRows: Int = 4): CardDims {
    val want = listWantDp.toFloat()
    val minList = minOf(want, MIN_LIST_DP.toFloat())
    val fit = ((maxDp - HEAD_DP - minList - KEY_GAP_DP) / padRows - KEY_GAP_DP) / KEY_DP
    val s = minOf(scale, fit).coerceAtLeast(MIN_KEY_SCALE)
    val pad = padDp(s, padRows)
    return CardDims(s, minOf(want, maxDp - HEAD_DP - pad).coerceAtLeast(0f), pad)
}

/** Ganze Kacheln je Reihe in [availDp] (ab der ersten Kachel); dahinter bleibt ein Anschnitt sichtbar. Nie 0. */
fun tilesVisible(availDp: Float, scale: Float = 1f): Int =
    maxOf(1, ((availDp - TILE_PEEK_DP) / (TILE_MIN_DP * scale + TILE_GAP_DP)).toInt())

/** Kachelbreite (dp) 96..110: [tilesVisible] ganze Kacheln plus mindestens 24 dp der naechsten. */
fun tileWidthDp(availDp: Float, scale: Float = 1f): Float =
    ((availDp - TILE_PEEK_DP) / tilesVisible(availDp, scale) - TILE_GAP_DP).coerceIn(TILE_MIN_DP * scale, TILE_MAX_DP * scale)

// ---------------- Tastenfeld-Design ----------------

/** Form der Tasten. KREIS: Telefon-Waehlfeld; Tasten, die schmaler als hoch sind (Buchstabenfeld), werden zur Kapsel. */
enum class KeyShape(val radiusDp: Int) { ECKIG(8), RUND(16), KREIS(-1) }

/** v0.15: Schrift der Tastenbeschriftung. */
enum class KeyFont { NORMAL, SERIF, MONO }

/** v0.15: Zeichnung auf dem Grund des Tastenfelds, hinter den Tasten. */
enum class PadPattern { KEINE, STERNE, RASTER, WELLEN, BLUETEN }

/** Eine Vorlage: nur Aussehen, nie die Anordnung. Farben als ARGB, 0 = keine/durchsichtig. */
data class KeyDesign(
    val id: String,
    val label: String,
    val shape: KeyShape,
    val background: Long,          // Grund des Tastenfelds (0 = Kartenfarbe)
    val fill: Long,                // Tastenfuellung
    val digit: Long,               // Ziffer/Hauptbeschriftung
    val letters: Long,             // Buchstaben darunter
    val pressed: Long,             // Fuellung beim Druecken
    val border: Long = 0,
    val borderDp: Float = 0f,
    val divider: Long = 0,         // duenne Trennlinie unter jeder Taste
    val digitScale: Float = 1f,    // Klassisch: grosse Ziffern (nicht fuer Buchstaben)
    val dynamic: Boolean = false,  // System: Farben kommen zur Laufzeit aus Material You (Werte hier = Fallback)
    val fill2: Long = 0,           // v0.13: Verlauf von fill (oben) nach fill2 (unten), 0 = einfarbig
    val glow: Boolean = false,     // v0.13: leuchtender Rahmen (Neon), nur mit border
    // ---- v0.15 ----
    val background2: Long = 0,     // Verlauf des Grunds nach unten, 0 = einfarbig (nur mit background)
    val fnFill: Long = 0,          // Funktionstasten (ABC/123, Loeschen) in eigener Farbe, 0 = wie die anderen
    val fnInk: Long = 0,           // Beschriftung der Funktionstasten, nur mit fnFill
    val tints: List<Long> = emptyList(), // bunte Tasten: Fuellung reihum statt fill
    val tintInk: Long = 0,         // Beschriftung der bunten Tasten, nur mit tints
    val depthDp: Float = 0f,       // Hoehe der Tastenkappe: Sockel unter der Flaeche, beim Druecken sinkt sie ein
    val gloss: Boolean = false,    // Glanz auf der oberen Haelfte
    val font: KeyFont = KeyFont.NORMAL,
    val letterScale: Float = 1f,   // Buchstaben und 'ABC' kleiner, wenn sie sonst nicht in den Kreis passen
    val pattern: PadPattern = PadPattern.KEINE,
    val patternColor: Long = 0,    // nur mit pattern
)

val KEY_DESIGNS = listOf(
    // Fallback-Farben = Material-3-Standard dunkel (surfaceVariant / onSurfaceVariant)
    KeyDesign("system", "System (Material You)", KeyShape.RUND, 0, 0xFF49454F, 0xFFCAC4D0, 0xFFCAC4D0, 0xFF625B71, dynamic = true),
    KeyDesign("dunkel", "Dunkel", KeyShape.ECKIG, 0xFF1B1C1F, 0xFF2D2F33, 0xFFFFFFFF, 0xFFBDC1C6, 0xFF4A4D52),
    KeyDesign("amoled", "AMOLED", KeyShape.ECKIG, 0xFF000000, 0xFF0A0A0A, 0xFFFFFFFF, 0xFFB0B0B0, 0xFF262626,
        divider = 0xFF3A3A3A),
    KeyDesign("hell", "Hell", KeyShape.RUND, 0xFFE8EAED, 0xFFFFFFFF, 0xFF202124, 0xFF5F6368, 0xFFD2D5DA),
    KeyDesign("umriss", "Umriss", KeyShape.RUND, 0xFF101418, 0x00000000, 0xFF8AB4F8, 0xFFAECBFA, 0xFF2A3A55,
        border = 0xFF8AB4F8, borderDp = 1.5f),
    KeyDesign("klassisch", "Klassisch (Telefon)", KeyShape.KREIS, 0xFF202124, 0xFF3C4043, 0xFFFFFFFF, 0xFFDADCE0, 0xFF5F6368,
        digitScale = 1.35f),
    // ---- v0.13: neue Themen ----
    KeyDesign("neon", "Neon", KeyShape.RUND, 0xFF07070F, 0xFF12122A, 0xFF4DF3FF, 0xFFFF6AD5, 0xFF2B1F55,
        border = 0xFF00E5FF, borderDp = 1.5f, glow = true),
    KeyDesign("ozean", "Ozean", KeyShape.RUND, 0xFF041C2C, 0xFF0F4C75, 0xFFFFFFFF, 0xFFBBE1FA, 0xFF3282B8,
        fill2 = 0xFF0B3A5B),
    KeyDesign("sonnenuntergang", "Sonnenuntergang", KeyShape.RUND, 0xFF2B1036, 0xFFFF7A6B, 0xFF240B1E, 0xFF3D1233, 0xFFE8505B,
        fill2 = 0xFFFFB05C),
    KeyDesign("aurora", "Aurora", KeyShape.RUND, 0xFF0E0A1F, 0xFF4A1FB8, 0xFFFFFFFF, 0xFFEDE5FF, 0xFF6E3FD8,
        fill2 = 0xFF16606E),
    KeyDesign("wald", "Wald", KeyShape.ECKIG, 0xFF13241A, 0xFF1F3A2B, 0xFFE8F5E9, 0xFFA5D6A7, 0xFF2E5E43),
    KeyDesign("bonbon", "Bonbon (Pastell)", KeyShape.KREIS, 0xFFFCE4EC, 0xFFFFFFFF, 0xFF6A1B9A, 0xFF8E2463, 0xFFF8BBD0,
        digitScale = 1.2f),
    KeyDesign("retro", "Retro-LCD", KeyShape.ECKIG, 0xFF8BAC0F, 0xFF9BBC0F, 0xFF0F380F, 0xFF173F17, 0xFF7A9A0C,
        border = 0xFF306230, borderDp = 1f),
    KeyDesign("glas", "Glas", KeyShape.RUND, 0xFF0D1117, 0x33FFFFFF, 0xFFFFFFFF, 0xFFDCE3EA, 0xFF3A4350,
        border = 0x66FFFFFF, borderDp = 1f),
    // ---- v0.15: Tastenkappen, Grund mit Verlauf/Zeichnung, farbige Funktionstasten ----
    KeyDesign("mitternacht", "Mitternacht", KeyShape.RUND, 0xFF0B1026, 0xFF27316A, 0xFFF4F6FF, 0xFFB3BEEE, 0xFF46549F,
        fill2 = 0xFF1C2450, background2 = 0xFF1E2858, fnFill = 0xFFF5C46B, fnInk = 0xFF1A1A2E, depthDp = 3f),
    KeyDesign("galaxie", "Galaxie", KeyShape.RUND, 0xFF0B0620, 0xC02A1650, 0xFFFFFFFF, 0xFFE3D3FF, 0xFF6B3FA8,
        border = 0x66C9A7FF, borderDp = 1f, background2 = 0xFF3A1460, fnFill = 0xFFB388FF, fnInk = 0xFF1A0B33,
        pattern = PadPattern.STERNE, patternColor = 0xE6FFFFFF),
    KeyDesign("synthwave", "Synthwave", KeyShape.ECKIG, 0xFF170A2E, 0xD0200F40, 0xFF7DF9FF, 0xFFFFB3DA, 0xFF6A1B78,
        border = 0xFFFF4FA3, borderDp = 1.5f, glow = true, background2 = 0xFF5A1466, fnFill = 0xFFFF5FAE, fnInk = 0xFF1A0B2E,
        pattern = PadPattern.RASTER, patternColor = 0xB3FF4FD8),
    KeyDesign("lagune", "Lagune", KeyShape.RUND, 0xFF012A36, 0xC0033F4E, 0xFFFFFFFF, 0xFFC4F6EF, 0xFF0C7C80,
        border = 0x6679F2E6, borderDp = 1f, background2 = 0xFF0A7F86, fnFill = 0xFFFFC76B, fnInk = 0xFF06262C,
        pattern = PadPattern.WELLEN, patternColor = 0x5979F2E6),
    KeyDesign("kirschbluete", "Kirschblüte", KeyShape.RUND, 0xFFFFF3F6, 0xE6FFFFFF, 0xFF7A2545, 0xFF9C3D62, 0xFFFFC2D4,
        border = 0xFFF7B8CB, borderDp = 1f, background2 = 0xFFFFD3E0, fnFill = 0xFFC2416B, fnInk = 0xFFFFFFFF,
        pattern = PadPattern.BLUETEN, patternColor = 0xB3F48FB1),
    KeyDesign("minze", "Minze", KeyShape.RUND, 0xFFE6F7F1, 0xFFFFFFFF, 0xFF0F4F3F, 0xFF3B7263, 0xFFA9DFCB,
        background2 = 0xFFBFE8D9, fnFill = 0xFF1F7A63, fnInk = 0xFFFFFFFF, depthDp = 2.5f),
    KeyDesign("mechanik", "Mechanisch", KeyShape.ECKIG, 0xFFD8D2C4, 0xFFF9F5EB, 0xFF2F2C26, 0xFF5E594E, 0xFFDDD5C2,
        fill2 = 0xFFEFE9DB, background2 = 0xFFC3BCAB, fnFill = 0xFFC8452C, fnInk = 0xFFFFFFFF, depthDp = 5f),
    KeyDesign("schreibmaschine", "Schreibmaschine", KeyShape.KREIS, 0xFF3A2F27, 0xFF171513, 0xFFF5EEDC, 0xFFD0C8B4, 0xFF4A4037,
        border = 0xFFC9C2B4, borderDp = 2f, digitScale = 1.2f, background2 = 0xFF1E1814, fnFill = 0xFF8C2A24, fnInk = 0xFFFFF6E5,
        depthDp = 4f, font = KeyFont.SERIF, letterScale = 0.72f),
    KeyDesign("terminal", "Terminal", KeyShape.ECKIG, 0xFF020A04, 0xFF06180C, 0xFF39FF6A, 0xFF27C957, 0xFF0F4D22,
        border = 0xFF1B7A36, borderDp = 1f, fnFill = 0xFF39FF6A, fnInk = 0xFF02140A, font = KeyFont.MONO),
    KeyDesign("schwarzgold", "Schwarzgold", KeyShape.RUND, 0xFF0C0B09, 0xFF262118, 0xFFF3D27A, 0xFFCDB26E, 0xFF4A3C17,
        border = 0xFF8C7436, borderDp = 1f, fill2 = 0xFF14110C, background2 = 0xFF211B10, fnFill = 0xFFD9B24C, fnInk = 0xFF1A1405,
        gloss = true),
    KeyDesign("regenbogen", "Regenbogen", KeyShape.RUND, 0xFF15161C, 0xFF2C2E3A, 0xFFFFFFFF, 0xFFE0E0E8, 0xFF50536A,
        background2 = 0xFF1F2130, fnFill = 0xFF3D4152, fnInk = 0xFFFFFFFF, depthDp = 3f, gloss = true, tintInk = 0xFF15161C,
        tints = listOf(0xFFFF6B6B, 0xFFFF9F45, 0xFFFFD93D, 0xFF9BE564, 0xFF4ADEB0, 0xFF45D4F5, 0xFF7FB2FF, 0xFFB79CFF, 0xFFFF8FCF)),
    KeyDesign("makronen", "Makronen", KeyShape.RUND, 0xFFFFFAF4, 0xFFFFFFFF, 0xFF4A3B47, 0xFF6B5A67, 0xFFF3DDE3,
        background2 = 0xFFFBEADF, fnFill = 0xFF7A5C82, fnInk = 0xFFFFFFFF, depthDp = 2.5f, tintInk = 0xFF4A3B47,
        tints = listOf(0xFFFFC9D6, 0xFFFFDDB8, 0xFFFFF2B3, 0xFFCDEFC6, 0xFFC2ECEF, 0xFFCFD6FF, 0xFFE6CCF7)),
)

/** Heller Grund? Fuer den Filter der Themen-Galerie. System richtet sich nach dem App-Thema, daher null. */
fun KeyDesign.isLight(): Boolean? = if (background == 0L) null else luminance(background) > 0.3

/**
 * Aussehen EINER Taste. [index] zaehlt die Tasten fuer bunte Vorlagen durch, [fn] = Funktionstaste (ABC/123, Loeschen).
 * Ohne eigene Farben fuer diese Taste ist es die Vorlage selbst.
 */
fun KeyDesign.forKey(index: Int, fn: Boolean): KeyDesign {
    val fill = if (fn) fnFill else if (tints.isEmpty()) 0L else tints[index.mod(tints.size)]
    if (fill == 0L) return this
    val ink = if (fn) fnInk else tintInk
    // gedrueckt: Beschriftungsfarbe leicht ueber die Taste gelegt, so bleibt der Farbton erkennbar
    return copy(fill = fill, fill2 = 0, digit = ink, letters = ink, pressed = over((ink and 0xFFFFFF) or 0x33000000, fill))
}

/** Sockel einer Tastenkappe: die Tastenfarbe, deutlich abgedunkelt. */
fun KeyDesign.edge(): Long = over(0x73000000, faces().last())

/** Unbekannte/leere Kennung -> System. */
fun designFor(id: String?): KeyDesign = KEY_DESIGNS.find { it.id == id } ?: KEY_DESIGNS[0]

/** "Eigene Farbe": wenige Felder statt Farbrad. 0 = keine. */
val ACCENTS = listOf(0L to "Keine", 0xFF4285F4 to "Blau", 0xFF34A853 to "Grün", 0xFFEA4335 to "Rot",
    0xFFFB8C00 to "Orange", 0xFF9C27B0 to "Lila", 0xFF00ACC1 to "Türkis")

/** Sichtbare Tastenfarbe (Fuellung ueber dem Grund) - dagegen wird der Kontrast gemessen. */
fun KeyDesign.face(): Long = over(fill, if (background == 0L) 0xFF000000 else background)

/**
 * Alle Farben, die unter der Beschriftung liegen koennen: beide Enden des Tastenverlaufs, bei durchscheinenden Tasten
 * ueber beiden Enden des Grunds und ueber dessen Zeichnung. Die Beschriftung muss auf allen lesbar sein.
 */
fun KeyDesign.faces(): List<Long> {
    val grounds = listOfNotNull(if (background == 0L) 0xFF000000 else background, background2.takeIf { it != 0L })
    val all = if (pattern == PadPattern.KEINE) grounds else grounds + grounds.map { over(patternColor, it) }
    return listOfNotNull(fill, fill2.takeIf { it != 0L }).flatMap { f -> all.map { over(f, it) } }.distinct()
}

/** Kontrast der Farbe [fg] gegen die ungünstigste Stelle der Taste. */
fun KeyDesign.minContrast(fg: Long): Double = faces().minOf { contrast(fg, it) }

/**
 * Akzentfarbe auf die Vorlage anwenden: Ziffern, Rahmen, Funktionstasten und Druck-Feedback in Akzentfarbe (Umriss:
 * auch Buchstaben; bunte Tasten behalten ihre Farben). Beschriftung wird per [readable] auf >= 4.5:1 gehalten, notfalls Weiss/Schwarz.
 */
fun KeyDesign.withAccent(accent: Long): KeyDesign {
    if (accent == 0L) return this
    val f = face()
    val outline = fill ushr 24 == 0L
    return copy(
        digit = readableOn(accent, faces()),
        letters = if (outline) readableOn(accent, faces()) else letters,
        border = if (border != 0L) accent else 0,
        pressed = over((accent and 0xFFFFFF) or 0x66000000, f),
        fnFill = if (fnFill != 0L) accent else 0,
        fnInk = if (fnFill != 0L) readable(fnInk, accent) else fnInk,
    )
}

/** Wie [readable], aber fuer mehrere Hintergruende (Verlauf): fg nur, wenn es ueberall 4.5:1 erreicht. */
fun readableOn(fg: Long, bgs: List<Long>): Long = when {
    bgs.all { contrast(fg, it) >= 4.5 } -> fg
    bgs.sumOf { contrast(0xFFFFFFFF, it) } >= bgs.sumOf { contrast(0xFF000000, it) } -> 0xFFFFFFFF
    else -> 0xFF000000
}

/** fg, wenn es auf bg mindestens 4.5:1 erreicht, sonst Weiss oder Schwarz (das kontrastreichere). */
fun readable(fg: Long, bg: Long): Long = when {
    contrast(fg, bg) >= 4.5 -> fg
    contrast(0xFFFFFFFF, bg) >= contrast(0xFF000000, bg) -> 0xFFFFFFFF
    else -> 0xFF000000
}

/** fg mit Alpha ueber opakem bg (Ergebnis opak). */
fun over(fg: Long, bg: Long): Long {
    val a = (fg ushr 24 and 0xFF) / 255.0
    fun ch(s: Int) = (((fg ushr s) and 0xFF) * a + ((bg ushr s) and 0xFF) * (1 - a)).roundToInt().toLong()
    return 0xFF000000 or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/** Relative Leuchtdichte nach WCAG 2.x. */
fun luminance(c: Long): Double {
    fun lin(s: Int): Double {
        val v = ((c ushr s) and 0xFF) / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
}

/** WCAG-Kontrastverhaeltnis 1..21. */
fun contrast(a: Long, b: Long): Double {
    val x = luminance(a); val y = luminance(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

// ---------------- Rahmen im Design des Tastenfelds (v0.15) ----------------

/** Deckkraft der Kacheln ueber dem Kartengrund (wie in der Oberflaeche: surfaceVariant mit 55 %). */
const val TILE_ALPHA = 0.55f

/**
 * Farben fuer Kopfzeile, Trefferbereich und Kartenrand passend zur Vorlage. [tile] ist die Kachelfarbe (deckend),
 * die Schrift ist auf dem Kartengrund UND auf der durchscheinenden Kachel lesbar (>= 4.5:1).
 */
data class Frame(val surface: Long, val tile: Long, val onSurface: Long, val onVariant: Long, val primary: Long)

/** null = die Vorlage hat keinen eigenen Grund (System/Material You) - dann bleibt das App-Farbthema. */
fun KeyDesign.frame(): Frame? {
    if (dynamic || background == 0L) return null
    val tile = face()
    val tileOnCard = over(((TILE_ALPHA * 255).roundToInt().toLong() shl 24) or (tile and 0xFFFFFF), background)
    val bgs = listOf(background, tileOnCard)
    val accent = (if (border != 0L) border else digit) or 0xFF000000   // Rahmenfarbe ohne Durchsicht (Glas)
    return Frame(background, tile, readableOn(digit, bgs), readableOn(letters, bgs), readableOn(accent, bgs))
}
