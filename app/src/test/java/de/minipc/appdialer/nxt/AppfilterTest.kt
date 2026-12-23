package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppfilterTest {
    private val xml = javaClass.classLoader!!.getResource("appfilter.xml")!!.readText()
    private val map = parseAppfilter(xml)

    @Test fun gueltigesXml_liefertKomponenten() {
        assertEquals("chrome", map["com.android.chrome/com.google.android.apps.chrome.Main"])
        assertEquals("calculator", map["com.google.android.calculator/com.android.calculator2.Calculator"])
        assertEquals(4, map.componentCount())
    }

    @Test fun ersterEintragGewinnt() = assertEquals("chrome", map["com.android.chrome/com.google.android.apps.chrome.Main"])

    @Test fun relativeKlasseWirdErgaenzt() =
        assertEquals("telegram", map["org.telegram.messenger/org.telegram.messenger.DefaultIcon"])

    @Test fun paketFallback() = assertEquals("calendar", map["com.google.android.calendar"])

    @Test fun ungueltigeKomponentenUndLeereDrawablesIgnoriert() {
        assertNull(map["com.whatsapp/com.whatsapp.Main"])
        assertTrue(map.keys.none { it.contains("LAUNCHER_ACTION") })
    }

    @Test fun kaputtesXml_leeresErgebnis() {
        assertTrue(parseAppfilter("<resources><item component=\"ComponentInfo{a/b}\" drawable=\"x\"").isEmpty())
        assertTrue(parseAppfilter("kein xml").isEmpty())
        assertTrue(parseAppfilter("").isEmpty())
    }
}
