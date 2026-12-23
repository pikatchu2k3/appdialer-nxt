package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    @Test fun alleTypen_hinUndZurueck() {
        val m = mapOf<String, Any>(
            "t9" to true, "rows" to 3, "accent" to 0xFF4285F4, "width" to 0.85f, "d" to 1.5,
            "theme" to "DUNKEL", "leer" to "",
            // Mehrzeilig, mit Tabs und Backslashes (so sehen usage, gestures und icon_overrides aus)
            "usage" to "a:x/y\t3\t1700\t1\nc:1:+49\t1\t5\t0", "pfad" to "C:\\Ordner\\n",
            "favorites" to setOf("a:com.a/.Main", "c:7:+4930\t1"), "hidden" to emptySet<String>(),
        )
        val back = decodeBackup(encodeBackup(m))
        assertEquals(m, back)
    }

    @Test fun fremdeDatei_wirdAbgelehnt() {
        val r = runCatching { decodeBackup("hallo welt") }
        assertTrue(r.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun kaputteZeilen_fallenWeg() {
        val t = "$BACKUP_HEADER\nb\tok\ttrue\ni\tzahl\tabc\nzz\tunbekannt\tx\n\nb\tnur"
        assertEquals(mapOf<String, Any>("ok" to true), decodeBackup(t))
    }

    @Test fun windowsZeilenenden() {
        assertEquals(mapOf<String, Any>("a" to 1), decodeBackup("$BACKUP_HEADER\r\ni\ta\t1\r\n"))
    }

    @Test fun whitelist_deckt_alle_K_schluessel() {
        // K ist ein object: je Schluessel ein statisches Feld vom Typ Preferences.Key
        val n = K::class.java.declaredFields.count { androidx.datastore.preferences.core.Preferences.Key::class.java.isAssignableFrom(it.type) }
        assertEquals(n, KEY_TYPES.size)
    }

    @Test fun validate_bekannteSchluessel_ok() {
        val m = mapOf<String, Any>("t9" to true, "rows" to 2, "pos_y" to 0.5f, "theme" to "DUNKEL", "hidden" to setOf("a"))
        assertEquals(m, validateBackup(m))
    }

    @Test fun validate_unbekannterSchluessel_abgelehnt() {
        assertTrue(runCatching { validateBackup(mapOf("apps.cache.meta" to "x")) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun validate_falscherTyp_abgelehnt() {
        assertTrue(runCatching { validateBackup(mapOf("t9" to "ja")) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { validateBackup(mapOf("rows" to 2L)) }.exceptionOrNull() is IllegalArgumentException)
        // NaN/Unendlich ueberstehen coerceIn und kaemen als Tastengroesse bis ins Layout
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY))
            assertTrue(runCatching { validateBackup(mapOf("key_scale" to bad)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun readCapped_grenze() {
        assertEquals(10, readCapped(java.io.ByteArrayInputStream(ByteArray(10)), 10).size)
        assertTrue(runCatching { readCapped(java.io.ByteArrayInputStream(ByteArray(11)), 10) }.exceptionOrNull() is IllegalArgumentException)
    }
}
