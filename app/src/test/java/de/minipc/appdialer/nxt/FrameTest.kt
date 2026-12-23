package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class FrameTest {
    private fun tileOnCard(f: Frame) =
        over(((TILE_ALPHA * 255).roundToInt().toLong() shl 24) or (f.tile and 0xFFFFFF), f.surface)

    @Test fun system_behaeltAppFarben() {
        assertNull(designFor("system").frame())
    }

    @Test fun rahmen_nimmtGrundDesDesigns() {
        assertEquals(0xFF041C2C, designFor("ozean").frame()!!.surface)   // Screenshot: blaues Tastenfeld
        for (d in KEY_DESIGNS.filter { !it.dynamic }) assertEquals(d.id, d.background, d.frame()!!.surface)
    }

    @Test fun schrift_lesbarAufKarteUndKachel_auchMitAkzent() {
        for (d in KEY_DESIGNS.filter { !it.dynamic }) for ((a, name) in ACCENTS) {
            val f = d.withAccent(a).frame()!!
            for (bg in listOf(f.surface, tileOnCard(f))) {
                for ((what, c) in listOf("Text" to f.onSurface, "Zusatz" to f.onVariant, "Akzent" to f.primary)) {
                    assertEquals("${d.id}/$name $what deckend", 0xFFL, c ushr 24)
                    assertTrue("${d.id}/$name $what ${contrast(c, bg)}", contrast(c, bg) >= 4.5)
                }
            }
        }
    }
}
