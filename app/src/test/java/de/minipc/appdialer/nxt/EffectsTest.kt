package de.minipc.appdialer.nxt

import de.minipc.appdialer.nxt.ui.theme.Palette
import de.minipc.appdialer.nxt.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EffectsTest {
    private val rnd get() = Random(42)

    @Test fun jederEffekt_erzeugtTeilchen_keinerNicht() {
        assertTrue(spawn(PressEffect.KEINE, 0f, 0f, 0f, 2f, rnd).isEmpty())
        for (e in PressEffect.entries.filter { it != PressEffect.KEINE }) {
            val ps = spawn(e, 100f, 200f, 30f, 2f, rnd)
            assertTrue(e.name, ps.isNotEmpty())
            assertTrue(e.name, ps.all { it.life > 0 && it.size > 0f && it.color ushr 24 == 0xFFL })
        }
        assertEquals(28, spawn(PressEffect.FEUERWERK, 0f, 0f, 0f, 1f, rnd).size)
        assertEquals(2, spawn(PressEffect.WELLE, 0f, 0f, 0f, 1f, rnd).size)
    }

    @Test fun zufall_wirdZuEchtemEffekt() {
        val r = Random(1)
        val seen = (1..200).map { resolve(PressEffect.ZUFALL, r) }.toSet()
        assertFalse(PressEffect.ZUFALL in seen)
        assertFalse(PressEffect.KEINE in seen)
        assertTrue("mehrere Effekte", seen.size >= 5)
        assertEquals(PressEffect.HERZEN, resolve(PressEffect.HERZEN, r))
    }

    @Test fun teilchen_verschwindenNachIhrerLebensdauer() {
        val ps = spawn(PressEffect.KONFETTI, 0f, 0f, 0f, 1f, rnd).toMutableList()
        val longest = ps.maxOf { it.life }
        var t = 0L
        while (ps.isNotEmpty() && t < 5000) { ps.stepAll(16f); t += 16 }
        assertTrue(ps.isEmpty())
        assertTrue("lebt ungefaehr so lange wie angegeben", t in longest..longest + 32)
    }

    @Test fun konfetti_faelltNachUnten_herzenSteigen() {
        val c = spawn(PressEffect.KONFETTI, 0f, 0f, 0f, 1f, rnd).toMutableList()
        val h = spawn(PressEffect.HERZEN, 0f, 0f, 0f, 1f, rnd).toMutableList()
        repeat(50) { c.stepAll(16f); h.stepAll(16f) }   // 800 ms
        assertTrue("Konfetti unten", c.map { it.y }.average() > 0)
        assertTrue("Herzen oben", h.map { it.y }.average() < 0)
    }

    @Test fun welle_zweiterRingStartetSpaeter() {
        val w = spawn(PressEffect.WELLE, 0f, 0f, 0f, 1f, rnd).toMutableList()
        assertTrue(w[0].started); assertFalse(w[1].started)
        w.stepAll(130f.coerceAtMost(50f)); w.stepAll(50f); w.stepAll(50f)
        assertTrue(w[1].started)
    }

    @Test fun grosseZeitspruenge_werdenBegrenzt() {
        val ps = spawn(PressEffect.FEUERWERK, 0f, 0f, 0f, 1f, rnd).toMutableList()
        ps.stepAll(10_000f)   // App kam aus dem Hintergrund zurueck
        assertEquals("nur 50 ms weiter, nicht alles auf einmal weg", 28, ps.size)
    }

    @Test fun obergrenze_aeltesteFallenWeg() {
        val ps = mutableListOf<Particle>()
        repeat(40) { ps.addCapped(spawn(PressEffect.FEUERWERK, it.toFloat(), 0f, 0f, 1f, rnd)) }
        assertEquals(MAX_PARTICLES, ps.size)
        assertEquals("die neuesten bleiben", 39f, ps.last().x)
    }

    @Test fun transparenz_wirdGeklemmt() {
        assertEquals(1f, opacityOf(0, MAX_POPUP_TRANSPARENCY), 0.0001f)
        assertEquals(0.5f, opacityOf(50, MAX_POPUP_TRANSPARENCY), 0.0001f)
        assertEquals(0.1f, opacityOf(100, MAX_POPUP_TRANSPARENCY), 0.0001f)   // nie ganz unsichtbar
        assertEquals(0.2f, opacityOf(95, MAX_CARD_TRANSPARENCY), 0.0001f)
        assertEquals(1f, opacityOf(-5, MAX_CARD_TRANSPARENCY), 0.0001f)
    }

    @Test fun hsv_referenzwerte() {
        assertEquals(0xFFFF0000, hsv(0f, 1f, 1f))
        assertEquals(0xFF00FF00, hsv(120f, 1f, 1f))
        assertEquals(0xFF0000FF, hsv(240f, 1f, 1f))
        assertEquals(0xFFFF0000, hsv(360f, 1f, 1f))
        assertEquals(0xFFFF0000, hsv(-360f, 1f, 1f))
        assertEquals(0xFFFFFFFF, hsv(77f, 0f, 1f))
        assertEquals(0xFF000000, hsv(200f, 1f, 0f))
    }

    @Test fun farbton_wandertImGoldenenWinkel() {
        var h = 10f
        val hues = (1..20).map { h = nextHue(h); h }
        assertTrue(hues.all { it in 0f..360f })
        assertEquals(20, hues.map { (it / 5).toInt() }.toSet().size)   // keine zwei Farben nahe beieinander
    }

    @Test fun symbolPopup_endetInRuhelage() {
        for (st in IconPop.entries) {
            val end = popPose(st, 1f)
            assertEquals(st.name, 1f, end.scale, 0.001f)
            assertEquals(st.name, 0f, end.rotation, 0.001f)
            assertTrue(st.name, end.lift in 0f..0.2f)
        }
        assertEquals(PopPose(1f, 0f, 0f), popPose(IconPop.AUS, 0.5f))
        assertTrue("Zoom startet klein", popPose(IconPop.ZOOM, 0f).scale < 0.5f)
        assertNotEquals("Drehen dreht", 0f, popPose(IconPop.DREHEN, 0.3f).rotation)
    }

    @Test fun farbthema_unbekannt_wirdStandard() {
        assertEquals(Palette.STANDARD, paletteFor(null))
        assertEquals(Palette.STANDARD, paletteFor("gibt-es-nicht"))
        assertEquals(Palette.OZEAN, paletteFor("OZEAN"))
        // Text auf den Flaechen jedes Themas lesbar (Werte wie im Theme)
        for (p in Palette.entries.filter { it != Palette.STANDARD }) {
            assertTrue(p.name, contrast(0xFFE8E8EC, p.surfaceDark) >= 4.5)
            assertTrue(p.name, contrast(0xFF1B1B1F, p.surfaceLight) >= 4.5)
            assertTrue(p.name, contrast(0xFFC4C6CC, p.variantDark) >= 4.5)
            assertTrue(p.name, contrast(0xFF44474E, p.variantLight) >= 4.5)
        }
    }
}
