package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private val hits = listOf(
        SettingHit(0, "Unschärfe hinter dem Fenster", "Zeichnet den Bildschirm unscharf", "Fenster"),
        SettingHit(1, "Transparenz des Fensters", "Lässt den Bildschirm durchscheinen", "Fenster"),
        SettingHit(2, "Transparenz der Popups", "Wie durchsichtig Popups sind", "Popups & Effekte"),
        SettingHit(3, "Wischgesten", "Über das Tastenfeld wischen", "Tastatur"),
        SettingHit(4, "Transparentes Widget", "Ohne Hintergrund", "Widget"),
        SettingHit(5, "Symbolform", "Kacheln & Symbole", "Darstellung"),
    )
    private fun ids(q: String) = searchSettings(hits, q).map { it.id }

    @Test fun leer_keineTreffer() {
        assertEquals(emptyList<Int>(), ids(""))
        assertEquals(emptyList<Int>(), ids("   "))
    }

    @Test fun umlauteEgal_undWortanfang() {
        assertEquals(listOf(0), ids("unscharfe"))   // ä ohne Punkte getippt
        assertEquals(listOf(0), ids("Unschärfe"))
        assertEquals(3, ids("gesten").first())        // Wortteil "gesten" in "Wischgesten"
    }

    @Test fun titelVorBeschreibungVorKategorie() {
        // "transparenz": drei Titel; "widget": Titel vor Kategorie
        assertEquals(setOf(1, 2, 4), ids("transparen").toSet())
        assertEquals(4, ids("widget").first())
        // "bildschirm" steht nur in Beschreibungen
        assertEquals(setOf(0, 1), ids("bildschirm").toSet())
        // Kategorie "Fenster" findet auch Eintraege, deren Titel es nicht nennt - aber nach den Titel-Treffern
        assertEquals(listOf(1, 0), ids("fensters"))
    }

    @Test fun mehrereWoerter_alleMuessenPassen() {
        assertEquals(listOf(2), ids("transparenz popup"))
        assertEquals(listOf(1), ids("transparenz fenster"))
        assertEquals(emptyList<Int>(), ids("transparenz tastatur"))
    }

    @Test fun tippfehler_imTitelVerziehen() {
        assertEquals(listOf(3), ids("wischgsten"))
        assertEquals(listOf(5), ids("symbolfrom"))
    }

    @Test fun katalog_eindeutig_undJedeKategorieVertreten() {
        assertEquals(SETTINGS_CATALOG.size, SETTINGS_CATALOG.map { it.title }.toSet().size)
        assertEquals(SettingsPage.entries.toSet(), SETTINGS_CATALOG.map { it.page }.toSet())
        assertTrue(SETTINGS_CATALOG.size >= 40)
    }

    @Test fun katalogKeys_passenZuDenZeilenDerEinstellungen() {
        val keys = SETTINGS_CATALOG.map { it.key }.filter { it.isNotEmpty() }
        assertEquals(keys.size, keys.toSet().size)
        // jede Zeile ist durchsuchbar und jeder Treffer hat eine Zeile
        assertEquals(SETTING_ROW_KEYS, keys.toSet())
        // Quelltext-Pruefung: die Konstante ist genau die Menge der Glow-Zeilen in SettingsScreen.kt
        val dir = java.io.File("src/main/java/de/minipc/appdialer/nxt")
        val ui = java.io.File(dir, "SettingsScreen.kt").readText()
        val rows = Regex("item\\(key = \"(\\w+)\"\\) \\{ Glow\\(vm, \"\\1\"\\)").findAll(ui).map { it.groupValues[1] }.toSet()
        assertEquals(rows, SETTING_ROW_KEYS)
    }

    @Test fun suche_findetJedenKatalogTitel() {
        val hits = SETTINGS_CATALOG.mapIndexed { i, r -> SettingHit(i, "T${r.title}", "", "") }
        for (h in hits) assertTrue(h.title, searchSettings(hits, h.title).any { it.id == h.id })
    }

    @Test fun suche_findetDeaktivierteApps() {
        // echte Titel aus values/strings.xml, Ressourcen-ID -> Name ueber die R-Klasse
        val xml = java.io.File("src/main/res/values/strings.xml").readText()
        fun text(id: Int): String {
            val name = R.string::class.java.fields.first { it.getInt(null) == id }.name
            return Regex("<string name=\"$name\">(.*?)</string>").find(xml)!!.groupValues[1]
        }
        val hits = SETTINGS_CATALOG.mapIndexed { i, r -> SettingHit(i, text(r.title), "", "") }
        val id = SETTINGS_CATALOG.indexOfFirst { it.key == "show_disabled" }
        assertEquals(id, searchSettings(hits, text(R.string.show_disabled)).first().id)
    }
}
