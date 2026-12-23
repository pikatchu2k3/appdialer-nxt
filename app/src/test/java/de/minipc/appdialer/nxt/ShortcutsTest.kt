package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortcutsTest {
    private fun app(n: String) = Entry("a:$n/.M", Kind.APP, n, pkg = n, cls = ".M")
    private val apps = listOf("alpha", "beta", "gamma", "delta", "eps", "zeta", "eta").map(::app)
    private val contact = Entry("c:1:123", Kind.CONTACT, "Anna", number = "123")
    private fun use(vararg p: Pair<String, Int>) = p.associate { (n, c) -> "a:$n/.M" to Usage(c, c.toLong()) }

    // ---- Assistenten-/Verknuepfungs-Intents ----
    @Test fun assist_ohneExtras_oeffnetLeereSuche() = assertEquals(LaunchRequest(), launchRequest(null, null))

    @Test fun appAction_feature_befuelltDieSuche() = assertEquals("chrome", launchRequest(null, "  chrome ").query)

    @Test fun feature_ohneSteuerzeichen_undBegrenzt() {
        assertEquals("ab", launchRequest(null, "a\nb\u0000").query)
        assertEquals(64, launchRequest(null, "x".repeat(500)).query.length)
    }

    @Test fun kontakteVerknuepfung_filtertAufKontakte() {
        assertEquals(Kind.CONTACT, launchRequest(MODE_CONTACTS, null).only)
        assertNull(launchRequest("search", null).only)
        assertNull(launchRequest("unbekannt", null).only)
    }

    // ---- dynamische Verknuepfungen ----
    @Test fun slots_hoechstens5_undNieNegativ() {
        assertEquals(5, shortcutSlots(15))
        assertEquals(3, shortcutSlots(5))
        assertEquals(0, shortcutSlots(1))
    }

    @Test fun frequent_haeufigsteZuerst_nurGenutzteApps() {
        val u = use("beta" to 3, "eta" to 9, "gamma" to 1) + ("c:1:123" to Usage(50, 1))
        assertEquals(listOf("eta", "beta", "gamma"), frequentEntries(apps + contact, u, emptySet(), 5).map { it.name })
    }

    @Test fun frequent_begrenzt_undOhneAusgeblendete() {
        val u = use("alpha" to 7, "beta" to 6, "gamma" to 5, "delta" to 4, "eps" to 3, "zeta" to 2, "eta" to 1)
        assertEquals(listOf("alpha", "beta", "gamma", "delta", "eps"), frequentEntries(apps, u, emptySet(), 5).map { it.name })
        assertEquals(listOf("beta", "gamma", "delta"), frequentEntries(apps, u, setOf("a:alpha/.M"), 3).map { it.name })
        assertEquals(emptyList<Entry>(), frequentEntries(apps, u, emptySet(), 0))
    }

    @Test fun shortcutId_eigenerPraefix() = assertEquals("top:a:beta/.M", shortcutId(app("beta")))
}
