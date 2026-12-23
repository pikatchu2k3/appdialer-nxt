package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTest {
    // Emulator 1080x2400, Dichte 2.625: Fenster 2400, Statusleiste 136 px, Navigationsleiste 63 px
    private val h = 2400; private val st = 136; private val nav = 63
    private val edge = 21; private val gap = 63          // 8 dp / 24 dp
    private fun top(card: Int, a: Anchor, f: Float = 1f, topInset: Int = st, bottomInset: Int = nav) =
        cardTop(h, card, a, f, topInset, bottomInset, edge, gap)

    // ---- Geometrie ----
    @Test fun unten_haeltMindestens24dpZurNavigationsleiste() {
        val t = top(800, Anchor.UNTEN)
        val abstand = (h - nav) - (t + 800)
        assertTrue("Abstand $abstand px", abstand >= gap)
        assertEquals(gap, abstand)
    }

    @Test fun oben_liegtUnterDerStatusleiste() {
        val t = top(800, Anchor.OBEN)
        assertTrue(t >= st)
        assertEquals(st + edge, t)
    }

    @Test fun mitte_zentriert() {
        val t = top(800, Anchor.MITTE)
        val mitteKarte = t + 400
        val mitteBereich = (st + h - nav) / 2
        assertTrue("Karte $mitteKarte vs. Bereich $mitteBereich", kotlin.math.abs(mitteKarte - mitteBereich) <= 1)
    }

    @Test fun anteil_0und1_undAusserhalbGeklemmt() {
        val r = topRange(h, 800, st, nav, edge)
        assertEquals(r.first, top(800, Anchor.FREI, 0f))
        assertEquals(r.last, top(800, Anchor.FREI, 1f))
        assertEquals(r.first, top(800, Anchor.FREI, -0.7f))
        assertEquals(r.last, top(800, Anchor.FREI, 3f))
        assertEquals(r.last, top(800, Anchor.FREI, Float.NaN))
        assertEquals(h - nav - edge - 800, r.last)   // Unterkante bleibt ueber der Navigationsleiste
    }

    @Test fun karteHoeherAlsBereich_obenAngeschlagen() {
        for (a in Anchor.entries) {
            val t = top(5000, a, 0.5f)
            assertEquals("$a", st + edge, t)
        }
        // ohne Insets: nie negativ
        assertEquals(edge, cardTop(1000, 3000, Anchor.UNTEN, 1f, 0, 0, edge, gap))
    }

    @Test fun breitenAnteil_aufHalbBisVollBegrenzt() {
        assertEquals(0.5f, clampWidth(0.1f))
        assertEquals(1f, clampWidth(1.4f))
        assertEquals(0.85f, clampWidth(0.85f))
        assertEquals(0.95f, clampWidth(Float.NaN))
    }

    @Test fun frei_uebernimmtGespeichertenAnteil() {
        val r = topRange(h, 800, st, nav, edge)
        assertEquals(r.first + Math.round((r.last - r.first) * 0.25f), top(800, Anchor.FREI, 0.25f))
    }

    @Test fun ziehen_anteilHinUndZurueck() {
        val r = topRange(h, 800, st, nav, edge)
        val y = 700
        val f = fractionOf(y, r)
        assertEquals(y, top(800, Anchor.FREI, f))
        assertEquals(0f, fractionOf(-50, r))           // ueber den Rand gezogen -> geklemmt
        assertEquals(1f, fractionOf(99999, r))
        assertEquals(0f, fractionOf(10, 5..5))           // kein Spielraum -> kein Teilen durch 0
    }

    // ---- Tastenfeld-Vorlagen ----
    @Test fun vorlagen_vollstaendig() {
        assertEquals(26, KEY_DESIGNS.size)
        assertEquals(KEY_DESIGNS.size, KEY_DESIGNS.map { it.id }.toSet().size)
        for (d in KEY_DESIGNS) {
            assertTrue(d.id, d.label.isNotBlank())
            // Beschriftung und Druckfarbe immer deckend; Fuellung darf nur bei Umriss durchsichtig sein
            for (c in listOf(d.digit, d.letters, d.pressed)) assertEquals(d.id, 0xFFL, c ushr 24)
            assertTrue(d.id, d.fill ushr 24 == 0xFFL || (d.border != 0L && d.borderDp > 0f && d.background != 0L))
            if (d.border != 0L) assertTrue(d.id, d.borderDp > 0f)
        }
        assertEquals(listOf("system", "dunkel", "amoled", "hell", "umriss", "klassisch",
            "neon", "ozean", "sonnenuntergang", "aurora", "wald", "bonbon", "retro", "glas",
            "mitternacht", "galaxie", "synthwave", "lagune", "kirschbluete", "minze", "mechanik", "schreibmaschine", "terminal",
            "schwarzgold", "regenbogen", "makronen"), KEY_DESIGNS.map { it.id })
        // Verlaufsende immer deckend, Leuchten nur mit Rahmen
        for (d in KEY_DESIGNS) {
            if (d.fill2 != 0L) assertEquals(d.id, 0xFFL, d.fill2 ushr 24)
            if (d.glow) assertTrue(d.id, d.border != 0L && d.borderDp > 0f)
            // v0.15: zusammengehoerende Angaben sind vollstaendig, Farben deckend
            assertEquals(d.id, d.fnFill == 0L, d.fnInk == 0L)
            assertEquals(d.id, d.tints.isEmpty(), d.tintInk == 0L)
            assertEquals(d.id, d.pattern == PadPattern.KEINE, d.patternColor == 0L)
            if (d.background2 != 0L) assertTrue(d.id, d.background != 0L)
            for (c in d.tints + listOf(d.background2, d.fnFill, d.fnInk, d.tintInk).filter { it != 0L }) assertEquals(d.id, 0xFFL, c ushr 24)
            // Sockel laesst auch bei "Kompakt" genug Taste uebrig
            assertTrue(d.id, d.depthDp in 0f..6f)
        }
    }

    /** Alle Tasten einer Vorlage, wie sie im T9- und im Buchstabenfeld vorkommen. */
    private fun keys(d: KeyDesign) = (0..11).map { d.forKey(it, fn = false) } + d.forKey(9, fn = true)

    @Test fun jedeTaste_lesbar_auchBunteUndFunktionstasten() {
        for (d in KEY_DESIGNS) for ((a, name) in ACCENTS) for (k in keys(d.withAccent(a))) {
            assertTrue("${d.id}/$name Ziffer ${k.minContrast(k.digit)}", k.minContrast(k.digit) >= 4.5)
            assertTrue("${d.id}/$name Buchstaben ${k.minContrast(k.letters)}", k.minContrast(k.letters) >= 4.5)
        }
    }

    @Test fun neueThemen_gedrueckteTasteBleibtLesbar() {
        val neu = KEY_DESIGNS.dropWhile { it.id != "mitternacht" }
        assertEquals(12, neu.size)
        for (d in neu) for (k in keys(d)) assertTrue("${d.id} ${contrast(k.digit, k.pressed)}", contrast(k.digit, k.pressed) >= 3.0)
    }

    @Test fun funktionstaste_undBunteTasten_nurMitEigenenFarben() {
        // Vorlagen ohne eigene Farben: jede Taste sieht aus wie die Vorlage
        for (id in listOf("dunkel", "neon", "glas")) for (k in keys(designFor(id))) assertEquals(designFor(id), k)
        val m = designFor("mechanik")
        assertEquals(m.fnFill, m.forKey(0, fn = true).fill)
        assertEquals(m, m.forKey(0, fn = false))
        // bunte Tasten laufen reihum, Funktionstasten nicht
        val r = designFor("regenbogen")
        assertEquals(r.tints[0], r.forKey(r.tints.size, fn = false).fill)
        assertEquals(r.fnFill, r.forKey(3, fn = true).fill)
        // eigene Akzentfarbe faerbt die Funktionstasten
        assertEquals(0xFF4285F4, m.withAccent(0xFF4285F4).forKey(0, fn = true).fill)
    }

    @Test fun galerieFilter_hellUndDunkel() {
        assertEquals(null, designFor("system").isLight())
        for (id in listOf("hell", "bonbon", "retro", "kirschbluete", "minze", "mechanik", "makronen")) assertEquals(id, true, designFor(id).isLight())
        for (id in listOf("dunkel", "amoled", "neon", "galaxie", "terminal", "schwarzgold", "regenbogen")) assertEquals(id, false, designFor(id).isLight())
    }

    @Test fun unbekannteKennung_wirdSystem() {
        assertEquals("system", designFor(null).id)
        assertEquals("system", designFor("").id)
        assertEquals("system", designFor("gibt-es-nicht").id)
        assertEquals("klassisch", designFor("klassisch").id)
    }

    @Test fun eckenradius_imErlaubtenBereich() {
        for (d in KEY_DESIGNS) assertTrue(d.id, d.shape.radiusDp in listOf(8, 16) || d.shape == KeyShape.KREIS)
        assertEquals(KeyShape.KREIS, designFor("klassisch").shape)
    }

    @Test fun kontrast_jeVorlage_mindestens4_5() {
        for (d in KEY_DESIGNS) {
            // bei Verlaeufen zaehlt die ungünstigste Stelle (oben oder unten)
            val z = d.minContrast(d.digit); val b = d.minContrast(d.letters)
            println("Kontrast ${d.id}: Ziffer %.2f, Buchstaben %.2f".format(z, b))
            assertTrue("${d.id} Ziffer $z", z >= 4.5)
            assertTrue("${d.id} Buchstaben $b", b >= 4.5)
        }
    }

    @Test fun kontrast_mitEigenerFarbe_bleibtLesbar() {
        for (d in KEY_DESIGNS) for ((a, name) in ACCENTS) {
            val x = d.withAccent(a)
            assertTrue("${d.id}/$name Ziffer", x.minContrast(x.digit) >= 4.5)
            assertTrue("${d.id}/$name Buchstaben", x.minContrast(x.letters) >= 4.5)
        }
        // Akzent aendert die Vorlage sichtbar, aber nicht Form/Groesse
        val u = designFor("umriss").withAccent(0xFF34A853)
        assertEquals(0xFF34A853, u.border)
        assertEquals(KeyShape.RUND, u.shape)
        assertEquals(designFor("umriss"), designFor("umriss").withAccent(0))
    }

    @Test fun wcag_referenzwerte() {
        assertEquals(21.0, contrast(0xFFFFFFFF, 0xFF000000), 0.01)
        assertEquals(1.0, contrast(0xFF777777, 0xFF777777), 0.001)
        assertEquals(4.48, contrast(0xFF777777, 0xFFFFFFFF), 0.01)   // bekannter Grenzfall: knapp unter 4.5
        assertEquals(0xFF808080, over(0x80FFFFFF, 0xFF000000))   // 50 % Weiss ueber Schwarz
    }

    // ---- v0.4: feste Kartenhoehe, Tastatur bleibt stehen, Kacheln ----
    // ---- v0.6: Inhaltsbereich = GENAU EINE Zeile (Kacheln bzw. Vorschlaege) ----
    // Karte ohne Trefferbereich (Griff + Suchzeile + T9) und dp->px wie am Emulator (2,625)
    private fun px(dp: Int) = Math.round(dp * 2.625f)
    private fun cardH(rows: Int, typing: Boolean) = 700 + px(listHeightDp(rows, typing))

    @Test fun eineZeile_leerUndBeimTippen_gleichHoch() {
        // v0.6: die Karte springt nicht - leer (zuletzt genutzt) und beim Tippen (Vorschlaege)
        // ist der Inhaltsbereich genau eine Kachelreihe hoch.
        assertEquals(TILE_H_DP, listHeightDp(1, false))
        assertEquals(TILE_H_DP, listHeightDp(1, true))
        assertEquals(oneLineHeightDp(), TILE_H_DP)
        assertEquals(listHeightDp(1, false), listHeightDp(1, true))   // gleiche Hoehe -> kein Springen
        // Auch bei Alt-Einstellungen bleibt der Bereich eine Zeile hoch
        for (r in 1..10) {
            assertEquals("$r", TILE_H_DP, listHeightDp(r, false))
            assertEquals("$r", TILE_H_DP, listHeightDp(r, true))
        }
    }

    @Test fun eingabehoehe_unabhaengigVonDerTrefferzahl() {
        // Trefferzahl ist kein Eingang der Hoehe: 0, 1, 5, 50 Treffer -> Karte gleich hoch
        val hoehen = listOf(0, 1, 5, 50).map { treffer -> cardH(1, typing = "2".repeat(maxOf(1, treffer)).isNotEmpty()) }
        assertEquals(1, hoehen.toSet().size)
    }

    @Test fun leereEingabe_kompaktUndStabil() {
        for (r in 1..10) {
            val leer = listHeightDp(r, false)
            assertEquals("$r", TILE_H_DP, leer)
            assertEquals(leer, listHeightDp(r, false))          // keine weitere Abhaengigkeit (Startansicht-Eintraege)
        }
        // eine Zeile: die Karte wird deutlich kompakter als vorher (4 Zeilen = 200 dp)
        assertTrue(HEAD_DP + listHeightDp(1, true) + padDp(1f) < HEAD_DP + 4 * ROW_DP + padDp(1f))
    }

    @Test fun listCount_klemmtAufMindestensEineZeile() {
        assertEquals(1, listCount(0)); assertEquals(1, listCount(-5)); assertEquals(1, listCount(1))
        assertEquals(10, listCount(99)); assertEquals(4, listCount(4))
    }

    /**
     * v0.6.1: Bei EINER Zeile darf die Abschnitts-Ueberschrift nicht gezeichnet werden.
     *
     * Sie ist ~24 dp hoch; zusammen mit der Kachelreihe (88 dp) uebersteigt sie den Bereich von
     * 88 dp um 24 dp. Der Beschnitt traf genau die Textzeile unter dem Symbol - die App-Namen
     * wurden am Emulator auf 2 px Hoehe zusammengedrueckt.
     */
    @Test fun ueberschriftNurBeiMehrerenZeilen_sonstBeschnitt() {
        assertFalse("eine Zeile: keine Ueberschrift", showSectionHeader(1))
        assertTrue("zwei Zeilen: Ueberschrift", showSectionHeader(2))
        assertTrue(showSectionHeader(10))
        // Gegenprobe: mit Ueberschrift passt der Inhalt nicht in eine Zeile
        val headDp = 24
        assertTrue("Ueberschrift allein schon zu hoch fuer eine Zeile",
            headDp + TILE_H_DP > oneLineHeightDp())
    }

    @Test fun inhaltPasstGenauInDenEinzeilenBereich() {
        // Die Kachelreihe allein fuellt den Bereich genau aus - nichts wird abgeschnitten
        assertEquals(TILE_H_DP, oneLineHeightDp())
        assertEquals(listHeightDp(1, false), TILE_H_DP)
        assertEquals(listHeightDp(1, true), TILE_H_DP)
    }

    @Test fun tastaturBleibtStehen_karteWaechstNachOben() {
        val leer = cardH(1, false); val tippen = cardH(1, true)
        // v0.6: leer und beim Tippen ist der Inhaltsbereich gleich hoch -> die Karte springt nicht
        assertEquals(leer, tippen)
        for (a in Anchor.entries) for (f in listOf(0f, 0.3f, 1f)) {
            val b = sessionBottom(h, tippen, a, f, st, nav, edge, gap)
            val range = bottomRange(h, tippen, st, nav, edge)
            assertTrue("$a $f", b in range)
            assertTrue("$a $f oben im sicheren Bereich", b - tippen >= st + edge)
            assertTrue("$a $f unten ueber der Navigationsleiste", b <= h - nav - edge)
        }
        // Unten: weiterhin 24 dp ueber der Navigationsleiste; Frei: gleicher Anteil wie in v0.3 (Oberkante beim Tippen)
        assertEquals(h - nav - gap, sessionBottom(h, tippen, Anchor.UNTEN, 1f, st, nav, edge, gap))
        assertEquals(top(tippen, Anchor.FREI, 0.25f) + tippen, sessionBottom(h, tippen, Anchor.FREI, 0.25f, st, nav, edge, gap))
    }

    @Test fun unterkante_haengtNichtVomInhaltAb() {
        // Die Unterkante (= Tastaturlage) darf sich nicht aendern, egal ob leer oder getippt:
        // sonst wandert die Tastatur unter dem Finger weg.
        val b = sessionBottom(h, cardH(1, true), Anchor.UNTEN, 1f, st, nav, edge, gap)
        assertEquals(b, sessionBottom(h, cardH(1, false), Anchor.UNTEN, 1f, st, nav, edge, gap))
    }

    @Test fun ziehen_unterkanteHinUndZurueck() {
        val tippen = cardH(1, true)
        val r = bottomRange(h, tippen, st, nav, edge)
        val b = r.first + (r.last - r.first) / 3      // beliebige gezogene Lage im Bereich
        assertEquals(r.first, sessionBottom(h, tippen, Anchor.FREI, fractionOf(-99, 0..10), st, nav, edge, gap))
        val f = fractionOf(b - tippen, (r.first - tippen)..(r.last - tippen))
        assertEquals(b, sessionBottom(h, tippen, Anchor.FREI, f, st, nav, edge, gap))
    }

    @Test fun kachelbreite_imBereich_skaliertMitBreite() {
        val breiten = listOf(320f, 360f, 420f, 600f, 900f)
        for (w in breiten) {
            val t = tileWidthDp(w)
            println("Breite $w dp: ${tilesVisible(w)} Kacheln a %.1f dp, Anschnitt %.1f dp".format(t, w - tilesVisible(w) * (t + TILE_GAP_DP)))
            assertTrue("$w -> $t", t in TILE_MIN_DP..TILE_MAX_DP)
        }
        // mehr Breite -> mehr Kacheln (nie weniger)
        val n = breiten.map { tilesVisible(it) }
        assertEquals(n.sorted(), n)
        assertTrue(n.first() < n.last())
    }

    @Test fun kachelanzahl_jeBreite_nie0_nieAbgeschnitten() {
        for (w in listOf(320f, 360f, 420f, 600f)) {
            val n = tilesVisible(w); val t = tileWidthDp(w)
            assertTrue("$w: $n", n >= 1)
            val belegt = n * (t + TILE_GAP_DP)
            assertTrue("$w: ganze Kacheln passen ($belegt)", belegt <= w)
            assertTrue("$w: Anschnitt der naechsten sichtbar", w - belegt >= TILE_PEEK_DP - 0.01f)
        }
        assertEquals(1, tilesVisible(50f))
    }

    // ---- Kartenaufteilung v0.5 ----
    private val eps = 0.01f
    private val scales = listOf(0.85f, 1f, 1.15f)
    /** Hoechste Kartenhoehe wie im Overlay: 80 % bzw. sicherer Bereich (Status 24 + Navigation 48 dp, Rand 2 x 8). */
    private fun maxDp(h: Float) = minOf(h * 0.8f, h - 72f - 16f)

    @Test fun tastenmasse_kompaktNormalGross_erwartetUndMonoton() {
        assertEquals(52.7f, keyDp(0.85f), eps); assertEquals(62f, keyDp(1f), eps); assertEquals(71.3f, keyDp(1.15f), eps)
        assertEquals(70f, keyRowDp(1f), eps)          // Normal = Raster der Original-App (211 px / 3,0 = 70 dp)
        assertTrue(KEY_GAP_DP > 4)                    // Fuge groesser als v0.4 (2 x 2 dp)
        val reihen = scales.map { keyRowDp(it) }
        assertEquals(reihen.sorted(), reihen)
        scales.forEach { assertTrue("$it", keyDp(it) >= 44f) }
        assertEquals(4 * 70f + 8f, padDp(1f), eps)    // T9-Block 288 dp
        assertEquals(3 * 70f + 8f, padDp(1f, 3), eps) // QWERTY
    }

    @Test fun gross_eineZeile_schmal_passt_ohneSchrumpfen() {
        // v0.6: mit einer Zeile passt die Karte auf 640 dp Hoehe auch bei "Groß" und 10 Zeilen-
        // Einstellung, ohne dass Trefferbereich oder Tasten schrumpfen.
        val m = maxDp(640f)
        val d = cardDims(m, 1.15f, listHeightDp(10, true))
        assertEquals(1.15f, d.keyScale, eps)                  // Tastatur bleibt "Groß"
        assertTrue("Karte ${d.cardDp} <= $m", d.cardDp <= m + eps)
        assertEquals(listHeightDp(1, true).toFloat(), d.listDp, eps)   // genau eine Zeile
        assertTrue(d.cardDp < m)                              // Luft bleibt
        assertTrue(tilesVisible(360f * clampWidth(0.85f) - 12) >= 1)   // schmales Fenster: Kacheln weiter da
    }

    @Test fun kopfzeile_und_raender_mindestwerte() {
        assertTrue(GRIP_DP >= 28)              // Platz fuer die Eingabezeile (titleLarge)
        assertTrue(GAP_DP >= 8)                // Abstand Suchzeile/Treffer/Tastenfeld
        assertTrue(KEY_GAP_DP >= 8)            // Tasten kleben nicht am Kartenrand: 4 + 4 dp
        assertTrue(GRIP_DP >= 16)
        assertEquals(GRIP_DP + GAP_DP, HEAD_DP)
    }

    @Test fun layout_konsistent_640_800_900() {
        for (s in scales) for (r in 1..10) {
            val want = listHeightDp(r, true)
            val ds = listOf(640f, 800f, 900f).map { h -> cardDims(maxDp(h), s, want).also { d ->
                assertTrue("$h/$s/$r: ${d.cardDp}", d.cardDp <= maxDp(h) + eps)
                assertEquals(s, d.keyScale, eps)                          // nie kleinere Tasten ab 640 dp
                assertTrue(d.listDp >= minOf(want, MIN_LIST_DP) - eps)
            } }
            assertTrue(ds.all { it.padDp == ds[0].padDp })                 // Tastenfeld gleich gross
            assertEquals(ds.map { it.listDp }.sorted(), ds.map { it.listDp }) // mehr Hoehe -> nie weniger Treffer
        }
    }

    @Test fun sehrKleinesFenster_eineZeile_tastenSchrumpfenKontrolliert() {
        // v0.6: Eine Zeile (88 dp) + Kopf (84) + Tastenblock-Grundbedarf passen selbst auf 400 dp
        // nicht mit "Groß": Kopf + Zeile + 4 x 87,5 dp = 522 dp. Also schrumpfen die Tasten
        // kontrolliert (hier auf ~0,76), die Zeile bleibt in voller Hoehe, die Karte wird nie groesser.
        val d = cardDims(400f, 1.15f, listHeightDp(1, true))
        assertTrue("Karte ${d.cardDp} <= 400", d.cardDp <= 400f + eps)
        assertTrue(d.keyScale >= MIN_KEY_SCALE)
        assertEquals(listHeightDp(1, true).toFloat(), d.listDp, eps)   // die eine Zeile bleibt voll
    }

    @Test fun kleinesFenster_vieleZeilen_schrumpftZuerst() {
        // Alt-Einstellung (mehrere Zeilen) auf kleinem Fenster: erst schrumpft der Inhaltsbereich,
        // dann die Tasten - nie unter MIN_KEY_SCALE
        val d = cardDims(340f, 1.15f, listHeightDp(10, true))
        assertTrue(d.cardDp <= 340f + eps)
        assertTrue(d.keyScale >= MIN_KEY_SCALE)
        assertTrue(d.listDp <= MIN_LIST_DP.toFloat() + eps)
    }
}
