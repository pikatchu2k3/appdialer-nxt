package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {
    private val w = 300f; private val h = 400f   // T9-Feld: 3 Spalten, 4 Reihen

    @Test fun richtung_erstAbSchwelle_undNurEindeutig() {
        assertNull(swipeDir(30f, 0f, 40f))                  // zu kurz = Tastendruck
        assertEquals(SwipeDir.LINKS, swipeDir(-60f, 5f, 40f))
        assertEquals(SwipeDir.RECHTS, swipeDir(60f, -10f, 40f))
        assertEquals(SwipeDir.OBEN, swipeDir(3f, -80f, 40f))
        assertEquals(SwipeDir.UNTEN, swipeDir(-20f, 80f, 40f))
        assertNull("schraeg ist keine Geste", swipeDir(60f, 55f, 40f))
    }

    @Test fun startbereiche_t9() {
        assertTrue(inZone(SwipeZone.LINKS, 10f, 200f, w, h, 4))
        assertFalse(inZone(SwipeZone.LINKS, 150f, 200f, w, h, 4))
        assertTrue(inZone(SwipeZone.MITTE, 150f, 200f, w, h, 4))
        assertTrue(inZone(SwipeZone.RECHTS, 290f, 200f, w, h, 4))
        assertTrue(inZone(SwipeZone.OBERE_REIHE, 150f, 50f, w, h, 4))
        assertFalse(inZone(SwipeZone.OBERE_REIHE, 150f, 150f, w, h, 4))
        assertTrue(inZone(SwipeZone.UNTERE_REIHE, 150f, 350f, w, h, 4))   // ABC / 0 / Loeschen
        assertTrue(inZone(SwipeZone.RAND, 5f, 200f, w, h, 4))
        assertFalse(inZone(SwipeZone.RAND, 150f, 200f, w, h, 4))
        assertTrue(inZone(SwipeZone.UEBERALL, 150f, 200f, w, h, 4))
        assertFalse("leeres Feld", inZone(SwipeZone.UEBERALL, 0f, 0f, 0f, 0f, 4))
    }

    @Test fun startbereiche_qwerty_dreiReihen() {
        assertTrue(inZone(SwipeZone.UNTERE_REIHE, 10f, 210f, 360f, 300f, 3))
        assertFalse(inZone(SwipeZone.UNTERE_REIHE, 10f, 190f, 360f, 300f, 3))
    }

    @Test fun engerBereich_gewinnt_tastenfeldWirdBeachtet() {
        val list = listOf(
            Gesture(PadKind.BEIDE, SwipeDir.OBEN, SwipeZone.UEBERALL, SwipeAction.EINSTELLUNGEN),
            Gesture(PadKind.T9, SwipeDir.OBEN, SwipeZone.LINKS, SwipeAction.APP, "a:x/y"),
            Gesture(PadKind.QWERTY, SwipeDir.LINKS, SwipeZone.UEBERALL, SwipeAction.LOESCHEN),
        )
        assertEquals(SwipeAction.APP, matchGesture(list, true, SwipeDir.OBEN, 20f, 200f, w, h, 4)?.action)
        assertEquals(SwipeAction.EINSTELLUNGEN, matchGesture(list, true, SwipeDir.OBEN, 200f, 200f, w, h, 4)?.action)
        assertEquals("links-Spalte gilt nur fuer T9", SwipeAction.EINSTELLUNGEN, matchGesture(list, false, SwipeDir.OBEN, 20f, 200f, w, h, 3)?.action)
        assertNull("Loeschen nur auf QWERTY", matchGesture(list, true, SwipeDir.LINKS, 150f, 200f, w, h, 4))
        assertEquals(SwipeAction.LOESCHEN, matchGesture(list, false, SwipeDir.LINKS, 150f, 200f, w, h, 3)?.action)
        assertTrue(hasGestures(list, true)); assertFalse(hasGestures(emptyList(), true))
        assertFalse(hasGestures(list.filter { it.pad == PadKind.QWERTY }, true))
    }

    @Test fun speichern_undLaden() {
        val list = GESTURE_PRESETS + Gesture(PadKind.T9, SwipeDir.RECHTS, SwipeZone.RAND, SwipeAction.APP, "s:com.x/neu")
        assertEquals(list, decodeGestures(encodeGestures(list)))
        assertEquals(emptyList<Gesture>(), decodeGestures(null))
        // unbekannte Werte (andere Version) fallen still weg, der Rest bleibt
        assertEquals(1, decodeGestures("BEIDE\tOBEN\tUEBERALL\tGIBTSNICHT\nBEIDE\tOBEN\tUEBERALL\tSCHLIESSEN").size)
    }

    @Test fun vorschlaege_eindeutig() {
        assertEquals(4, GESTURE_PRESETS.map { it.dir }.toSet().size)
        assertTrue(GESTURE_PRESETS.none { it.action == SwipeAction.APP })
    }

    @Test fun schnellzugriff_schluessel() {
        assertEquals("t9:5", quickKey(true, '5'))
        assertEquals("qw:a", quickKey(false, 'A'))
        assertFalse("0 bleibt fuer +", '0' in QUICK_T9)
        assertEquals(9, QUICK_T9.size); assertEquals(26, QUICK_QWERTY.size)
    }

    @Test fun kachelgroessen() {
        assertEquals(TILE_H_DP, tileHDp(TileSize.NORMAL.scale))
        assertTrue(tileHDp(TileSize.KLEIN.scale) < TILE_H_DP && tileHDp(TileSize.GROSS.scale) > TILE_H_DP)
        assertEquals(52, tileIconDp())
        assertEquals(oneLineHeightDp(), oneLineHeightDp(1f))
        assertTrue("grosse Kacheln: weniger je Reihe", tilesVisible(400f, 1.15f) <= tilesVisible(400f))
        assertTrue(tileWidthDp(400f, 1.15f) in TILE_MIN_DP * 1.15f..TILE_MAX_DP * 1.15f)
    }
}
