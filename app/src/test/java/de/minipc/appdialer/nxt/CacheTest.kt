package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheTest {
    @Test fun meta_hinUndZurueck() {
        val m = parseCacheMeta(CacheMeta("de-DE", 12, 345).encode())!!
        assertEquals("de-DE", m.locale); assertEquals(12, m.boot); assertEquals(345, m.seq)
    }

    @Test fun meta_fehlend_oderAlt_wirdVerworfen() {
        assertNull(parseCacheMeta(null))
        assertNull(parseCacheMeta(""))
        assertNull(parseCacheMeta("v1|de|1:2"))
        assertNull(parseCacheMeta("v2|de|x:2"))
        assertNull(parseCacheMeta("v2|de"))
    }

    @Test fun iconSchluessel_trenntPixelgroessen() {
        assertNotEquals(iconKey("", "a:x/y", 96), iconKey("", "a:x/y", 144))
        assertNotEquals(iconKey("p", "a:x/y", 144), iconKey("", "a:x/y", 144))
        assertEquals("p|a:x/y|144", iconKey("p", "a:x/y", ICON_PX))
    }

    @Test fun signer_gleich_unabhaengigVonReihenfolge() {
        val a = byteArrayOf(1, 2); val b = byteArrayOf(3)
        assertTrue(sameSigners(listOf(a, b), listOf(byteArrayOf(3), byteArrayOf(1, 2))))
    }

    @Test fun signer_fremd_oderLeer_abgelehnt() {
        assertFalse(sameSigners(listOf(byteArrayOf(1)), listOf(byteArrayOf(2))))
        assertFalse(sameSigners(emptyList(), emptyList()))
        assertFalse(sameSigners(listOf(byteArrayOf(1)), emptyList()))
    }

    @Test fun appOps_releaseZertifikat_oderGleicherSignierer() {
        val cert = byteArrayOf(9, 9)
        assertTrue(trustedAppOps(listOf(cert), listOf(cert)))
        assertFalse(trustedAppOps(listOf(byteArrayOf(1)), listOf(cert)))
        assertFalse(trustedAppOps(listOf(byteArrayOf(1)), emptyList()))
    }

    @Test fun appOps_releaseZertifikat_perHash() {
        val der = java.util.Base64.getDecoder().decode(java.io.File("src/test/resources/appops-release-cert.b64").readText().trim())
        assertTrue(trustedAppOps(listOf(byteArrayOf(1)), listOf(der)))
        assertFalse(trustedAppOps(listOf(byteArrayOf(1)), listOf(der, byteArrayOf(2))))
    }

    @Test fun iconKeyPkg_nurAppsDesPakets() {
        assertEquals("com.a", iconKeyPkg(iconKey("", "a:com.a/com.a.Main", ICON_PX)))
        assertEquals("com.a", iconKeyPkg(iconKey("org.pack", "a:com.a/.X", 96)))
        assertNull(iconKeyPkg(iconKey("", "c:12:+4930", ICON_PX)))
    }
}
